package me.xxastaspastaxx.dimensions.customportal;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFileAttributeView;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

/** Keeps a loaded definition associated with its actual .yml or .yaml file. */
public final class PortalConfiguration extends YamlConfiguration {
  private final Path source;

  PortalConfiguration(Path file) throws IOException, InvalidConfigurationException {
    source = file.toRealPath();
    load(source.toFile());
  }

  /** Resolve ID conflicts before loading either definition or registering its add-ons. */
  static Map<String, File> selectFiles(File[] files, BiConsumer<File, String> skipped) {
    Map<String, File> definitions = new LinkedHashMap<>();
    for (File file : files) {
      String name = file.getName();
      boolean legacy = name.endsWith(".yaml");
      if (!file.isFile() || name.startsWith(".") || (!legacy && !name.endsWith(".yml"))) continue;
      if (name.contains(" ")) {
        skipped.accept(file, "portal IDs cannot contain spaces");
        continue;
      }
      // gate.yaml has always used its full name as the ID. Keep the original
      // definition if a server export also created gate.yaml.yml.
      String id = legacy ? name : name.substring(0, name.length() - 4);
      File duplicate = legacy ? definitions.put(id, file) : definitions.putIfAbsent(id, file);
      if (duplicate != null)
        skipped.accept(legacy ? duplicate : file, "duplicate portal ID " + id + ", keeping " + id);
    }
    return definitions;
  }

  /** Edit the latest file, preserving other commands' changes and edits made since reload. */
  public static void update(YamlConfiguration config, Consumer<YamlConfiguration> edit)
      throws IOException, InvalidConfigurationException {
    if (!(config instanceof PortalConfiguration loaded))
      throw new IOException("Portal has no source file");
    synchronized (loaded) {
      var next = new PortalConfiguration(loaded.source);
      edit.accept(next);
      String yaml = next.saveToString();
      next.write(yaml);
      loaded.loadFromString(yaml);
    }
  }

  /** A scalar or a malformed list must not turn into Bukkit's empty list (all worlds). */
  List<String> allowedWorlds() {
    String path = "Options.AllowedWorlds";
    Object raw = get(path);
    if (raw == null) return new ArrayList<>(List.of("all"));
    List<?> rules = raw instanceof List<?> list ? list : List.of(raw);
    List<String> worlds = new ArrayList<>();
    for (Object rule : rules) {
      if (!(rule instanceof String value) || !validWorldRule(value))
        throw new IllegalArgumentException(
            path + " entry " + (worlds.size() + 1) + " must be a world name, !name or all");
      worlds.add(value);
    }
    if (worlds.isEmpty()) worlds.add("all");
    return worlds;
  }

  private static boolean validWorldRule(String value) {
    String name = value.startsWith("!") ? value.substring(1) : value;
    return !name.isBlank()
        && name.equals(name.strip())
        && !name.contains("\n")
        && !name.contains("\r");
  }

  boolean flag(String path, boolean fallback) {
    return flag(this, path, fallback);
  }

  /** Read a portal or add-on switch without treating an explicit quoted value as absent. */
  public static boolean flag(YamlConfiguration config, String path, boolean fallback) {
    Object raw = config.get(path);
    if (raw == null) return fallback;
    if (raw instanceof Boolean value) return value;
    if (raw instanceof String text) {
      String value = text.trim();
      if (value.equalsIgnoreCase("true")) return true;
      if (value.equalsIgnoreCase("false")) return false;
    }
    throw new IllegalArgumentException(path + " must be true or false");
  }

  /** Use legacy values only when their replacements have not already been configured. */
  boolean migrate() {
    boolean upgrade = !CustomPortalLoader.CONFIG_VERSION.equals(getString("configVersion"));
    boolean oldExit = contains("Options.BuildExitPortal");
    boolean oldLight = contains("Addon.LightAPI.Level");
    // Validate the legacy number before changing any part of the loaded definition.
    Integer light =
        oldLight && !contains("Options.LightLevel") ? integer("Addon.LightAPI.Level", 0) : null;
    if ((upgrade || oldExit) && !contains("Options.ExitPortal.Enable"))
      set("Options.ExitPortal.Enable", flag("Options.BuildExitPortal", true));
    if (oldExit) set("Options.BuildExitPortal", null);
    if (upgrade) {
      if (!contains("Options.ExitPortal.FixedWidth")) set("Options.ExitPortal.FixedWidth", -1);
      if (!contains("Options.ExitPortal.FixedHeight")) set("Options.ExitPortal.FixedHeight", -1);
      set("configVersion", CustomPortalLoader.CONFIG_VERSION);
    }

    if (oldLight) {
      if (light != null) set("Options.LightLevel", light);
      set("Addon.LightAPI.Level", null);
      if (getConfigurationSection("Addon.LightAPI").getKeys(false).isEmpty())
        set("Addon.LightAPI", null);
    }
    return upgrade || oldExit || oldLight;
  }

  /** Keep notes written by the server owner, including the headers on the bundled examples. */
  boolean addMissingComments(Map<String, List<String>> defaults) {
    boolean modified = false;
    if (options().getHeader().isEmpty()) {
      options()
          .setHeader(
              List.of(
                  "Custom Portal Configuration File",
                  "Configure frame materials, inside materials, particle effects, and more."));
      modified = true;
    }
    for (var entry : defaults.entrySet()) {
      String path = entry.getKey();
      if (contains(path) && getComments(path).isEmpty()) {
        setComments(path, entry.getValue());
        modified = true;
      }
    }
    return modified;
  }

  int integer(String path, int fallback) {
    return integer(this, path, fallback);
  }

  /** Bukkit narrows large numbers and ignores quoted integers. Check before converting. */
  public static int integer(YamlConfiguration config, String path, int fallback) {
    return integer((ConfigurationSection) config, path, fallback);
  }

  /** Apply the same checks to sections of the server configuration. */
  public static int integer(ConfigurationSection config, String path, int fallback) {
    Object raw = config.get(path);
    if (raw == null) return fallback;
    if (raw instanceof Number n && n.doubleValue() == n.intValue()) return n.intValue();
    if (raw instanceof String text) {
      try {
        return Integer.parseInt(text.trim());
      } catch (NumberFormatException ignored) {
        // Report the setting name for malformed and out-of-range values alike.
      }
    }
    throw new IllegalArgumentException(
        path + " must be a whole number in the 32-bit integer range");
  }

  int fixedExitOffset(String path) {
    int offset = integer(path, -1);
    if (offset == -1 || (offset >= 2 && offset <= Byte.MAX_VALUE)) return offset;
    throw new IllegalArgumentException(path + " must be -1 or a whole number from 2 to 127");
  }

  void saveMigration() throws IOException {
    write(saveToString());
  }

  private void write(String yaml) throws IOException {
    Path temp = Files.createTempFile(source.getParent(), ".portal-", ".tmp");
    try {
      Files.writeString(temp, yaml);
      if (Files.getFileAttributeView(source, PosixFileAttributeView.class) != null)
        Files.setPosixFilePermissions(temp, Files.getPosixFilePermissions(source));
      Files.move(temp, source, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    } finally {
      Files.deleteIfExists(temp);
    }
  }
}

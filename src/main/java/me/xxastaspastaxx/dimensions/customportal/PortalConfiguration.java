package me.xxastaspastaxx.dimensions.customportal;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFileAttributeView;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

/** Keeps a loaded definition associated with its actual .yml or .yaml file. */
public final class PortalConfiguration extends YamlConfiguration {
  private final Path source;

  PortalConfiguration(Path file) throws IOException, InvalidConfigurationException {
    source = file.toRealPath();
    load(source.toFile());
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

  /** Use legacy values only when their replacements have not already been configured. */
  boolean migrate() {
    boolean upgrade = !CustomPortalLoader.CONFIG_VERSION.equals(getString("configVersion"));
    boolean oldExit = contains("Options.BuildExitPortal");
    boolean oldLight = contains("Addon.LightAPI.Level");
    if ((upgrade || oldExit) && !contains("Options.ExitPortal.Enable"))
      set("Options.ExitPortal.Enable", getBoolean("Options.BuildExitPortal", true));
    if (oldExit) set("Options.BuildExitPortal", null);
    if (upgrade) {
      if (!contains("Options.ExitPortal.FixedWidth")) set("Options.ExitPortal.FixedWidth", -1);
      if (!contains("Options.ExitPortal.FixedHeight")) set("Options.ExitPortal.FixedHeight", -1);
      set("configVersion", CustomPortalLoader.CONFIG_VERSION);
    }

    if (oldLight) {
      if (!contains("Options.LightLevel"))
        set("Options.LightLevel", getInt("Addon.LightAPI.Level"));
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

package me.xxastaspastaxx.dimensions.settings;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsDebbuger;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalDestroyCause;
import me.xxastaspastaxx.dimensions.customportal.PortalConfiguration;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

/**
 * The class creates the config file with the defined variables inside the class for easier access
 * to the config
 */
public class DimensionsSettings {

  /** Config version for version control */
  @Comment("Config version for version control")
  private static final double configVersion = 3.3;

  /** Enable portal lighting using native Light blocks */
  @Comment("Enable portal lighting using native Light blocks")
  public static boolean enablePortalLighting = true;

  /** Enable to show players the available portals */
  @Comment("Enable to show players the available portals")
  public static boolean showPortalsToPlayers = true;

  /** Search radius for nearby portals */
  @Comment("Search radius for nearby portals")
  public static int searchRadius = 128;

  /** Only search for portals that are facing the same axis as the one used */
  @Comment("Only search for portals that are facing the same axis as the one used")
  public static boolean searchSameAxis = false;

  /** Only search for portals that are the same size as the one used */
  @Comment("Only search for portals that are the same size as the one used")
  public static boolean searchSameSize = false;

  /**
   * Search first for a portal facing the same axis and has the same size as the one used and then
   * search for any portal
   */
  @Comment({
    "Search first for a portal facing the same axis and has the same size as the one used and then"
        + " search for any portal"
  })
  public static boolean searchFirstClonePortal = true;

  /** Ignore portals that are already linked to another portal */
  @Comment("Ignore portals that are already linked to another portal")
  public static boolean ignoreLinkedPortals = false;

  /** Radius to search for a safe place to build a portal */
  @Comment("Radius to search for a safe place to build a portal")
  public static int safeSpotSearchRadius = 16;

  /**
   * Allow in order to not serach for safeSpotSearchRadius blocks in height but for the whole world
   * height
   */
  @Comment({
    "Allow in order to not search for safeSpotSearchRadius blocks in height but for the whole"
        + " world",
    "height"
  })
  public static boolean safeSpotSearchAllY = true;

  /** The world that portals will teleport to when they dont know where to lead */
  @Comment("The world that portals will teleport to when they dont know where to lead")
  public static volatile World fallbackWorld = null;

  /** The level of the debug messages in the console */
  @Comment("The level of the debug messages in the console")
  public static int debugLevel = 2;

  /** Enable detailed diagnostic logging in the console for portal events */
  @Comment("Enable detailed diagnostic logging in the console for portal events")
  public static boolean enableDebugLogging = false;

  /**
   * Enable if a fake block is being placed at the feet of the player to play the nether portal
   * effect
   */
  @Comment({
    "Enable if a fake block is being placed at the feet of the player to play the nether portal",
    "effect"
  })
  public static boolean enableNetherPortalEffect = true;

  /** Allow item consumption on portal ignite */
  @Comment("Allow item consumption on portal ignite")
  public static boolean consumeItems = true;

  /** Enable entities teleporting using portals */
  @Comment("Enable entities teleporting using portals")
  public static boolean enableEntitiesTeleport = false;

  /** Check for entities inside the portal every set ticks */
  @Comment("Check for entities inside the portal every set ticks")
  public static long updateEveryTick = 7;

  /** List of allowed event checks so admins can control cpu usage */
  @Comment("List of allowed event checks so admins can control cpu usage")
  public static List<String> listenToEvents =
      Arrays.asList(CustomPortalDestroyCause.values()).stream()
          .map(s -> s.name())
          .collect(Collectors.toList());

  /** Check for entities inside the portal every set ticks */
  @Comment("Check for entities inside the portal every set ticks")
  public static long portalInsideDelay = 1;

  @Comment("The prefix used in plugin messages")
  public static String prefix = "<gray>[<red>Dimensions<gray>] <reset>";

  /** List of configuration per world for easier access + override */
  private static volatile Map<String, WorldConfiguration> worldConfigurations = Map.of();

  private static FileConfiguration config;
  private static Dimensions main;
  private static final Map<Field, Object> defaults = captureDefaults();

  private static Map<Field, Object> captureDefaults() {
    var result = new LinkedHashMap<Field, Object>();
    try {
      for (Field field : DimensionsSettings.class.getFields()) {
        if (!field.isAnnotationPresent(Comment.class) || field.getType() == World.class) continue;
        Object value = field.get(null);
        result.put(field, value instanceof List<?> list ? List.copyOf(list) : value);
      }
    } catch (IllegalAccessException impossible) {
      throw new ExceptionInInitializerError(impossible);
    }
    return result;
  }

  public DimensionsSettings(Dimensions main) {
    DimensionsSettings.main = main;
    main.reloadConfig();
    config = main.getConfig();
    config
        .options()
        .setHeader(
            Arrays.asList(
                "Dimensions Configuration", "For support and updates, visit the plugin page."));
    config.set("configVersion", configVersion);
    comment("configVersion");

    defaults.forEach(
        (field, fallback) -> {
          String key = field.getName();
          config.addDefault(key, fallback);
          config.setComments(key, Arrays.asList(field.getAnnotation(Comment.class).value()));
          Object value = config.get(key, fallback);
          if (!isValid(key, value, fallback)) {
            main.getLogger()
                .warning("Invalid Dimensions setting " + key + ". Using the default value.");
            value = fallback;
          }
          try {
            field.set(null, value instanceof List<?> list ? new ArrayList<>(list) : value);
          } catch (IllegalAccessException impossible) {
            throw new IllegalStateException("Cannot apply Dimensions setting " + key, impossible);
          }
        });
    config.options().copyDefaults(true);
    main.saveConfig();
  }

  private static boolean isValid(String key, Object value, Object fallback) {
    // YAML reads small whole numbers as Integer, including settings backed by long fields.
    if (fallback instanceof Long) {
      if (!(value instanceof Integer || value instanceof Long)) return false;
      return !key.equals("updateEveryTick") || ((Number) value).longValue() > 0;
    }
    if (fallback instanceof List<?>)
      return value instanceof List<?> list && list.stream().allMatch(String.class::isInstance);
    return fallback.getClass().isInstance(value);
  }

  private static void comment(String key) {
    try {
      var field = DimensionsSettings.class.getDeclaredField(key);
      config.setComments(key, Arrays.asList(field.getAnnotation(Comment.class).value()));
    } catch (NoSuchFieldException impossible) {
      throw new IllegalStateException(impossible);
    }
  }

  public static WorldConfiguration getWorldConfiguration(World world) {
    if (world == null) {
      DimensionsDebbuger.MEDIUM.print(
          "A world defined in the config doesnt exist or isnt loaded! Please double check your"
              + " config for any typos in the world names.");
      return null;
    }

    var configured = worldConfigurations.get(world.getName());
    return configured != null
        ? configured
        : new WorldConfiguration(
            world.getMinHeight(), world.getMaxHeight(), world.getWorldBorder().getSize());
  }

  /** Resolve world names after startup and publish a complete snapshot for region threads. */
  public static synchronized void setDefaultWorld() {
    List<World> worlds = Bukkit.getWorlds();
    if (worlds.isEmpty()) {
      fallbackWorld = null;
      worldConfigurations = Map.of();
      return;
    }
    World first = worlds.getFirst();
    config.addDefault("fallbackWorld", first.getName());
    comment("fallbackWorld");
    config.options().copyDefaults(true);
    main.saveConfig();
    var fallback = Bukkit.getWorld(config.getString("fallbackWorld", first.getName()));
    if (fallback == null)
      main.getLogger()
          .warning(
              "The configured fallbackWorld is unavailable. Using "
                  + first.getName()
                  + " until it loads.");
    var next = new HashMap<String, WorldConfiguration>();
    var section = config.getConfigurationSection("Worlds");
    if (section != null) {
      for (String name : section.getKeys(false)) {
        World world = Bukkit.getWorld(name);
        if (world == null) {
          main.getLogger()
              .warning("Waiting for world " + name + " to load before applying its settings.");
          continue;
        }
        next.put(world.getName(), readWorldConfiguration(section, name, world));
      }
    }
    worldConfigurations = Map.copyOf(next);
    fallbackWorld = fallback == null ? first : fallback;
  }

  /** Refresh just this world's defaults and overrides without saving or reloading config.yml. */
  public static synchronized void worldLoaded(World world) {
    String name = world.getName();
    if (config == null || Bukkit.getWorld(name) != world) return;
    var section = config.getConfigurationSection("Worlds");
    if (section != null) {
      for (String key : section.getKeys(false)) {
        if (!name.equalsIgnoreCase(key)) continue;
        var next = new HashMap<>(worldConfigurations);
        next.put(name, readWorldConfiguration(section, key, world));
        worldConfigurations = Map.copyOf(next);
      }
    }
    World fallback = fallbackWorld;
    if (fallback == null
        || name.equalsIgnoreCase(fallback.getName())
        || name.equalsIgnoreCase(config.getString("fallbackWorld"))) fallbackWorld = world;
  }

  /** Match startup fallback selection while the configured world is unavailable. */
  public static synchronized void worldUnloaded(World world) {
    if (fallbackWorld != world) return;
    World replacement = Bukkit.getWorld(world.getName());
    fallbackWorld =
        replacement != null
            ? replacement
            : Bukkit.getWorlds().stream()
                .filter(candidate -> candidate != world)
                .findFirst()
                .orElse(null);
  }

  private static WorldConfiguration readWorldConfiguration(
      ConfigurationSection section, String name, World world) {
    double size = worldSize(section.get(name + ".Size", world.getWorldBorder().getSize()));
    if (!Double.isFinite(size) || size <= 0) {
      main.getLogger().warning("Invalid world size for " + name + ". Using the world border.");
      size = world.getWorldBorder().getSize();
    }
    try {
      int min = PortalConfiguration.integer(section, name + ".MinHeight", world.getMinHeight());
      int max = PortalConfiguration.integer(section, name + ".MaxHeight", world.getMaxHeight());
      if (min < max
          && (long) max - min <= Integer.MAX_VALUE
          && min < world.getMaxHeight()
          && max > world.getMinHeight()) return new WorldConfiguration(min, max, size);
    } catch (IllegalArgumentException invalid) {
      // An invalid endpoint invalidates the pair, just like a reversed or disjoint range.
    }
    main.getLogger().warning("Invalid height range for " + name + ". Using world bounds.");
    return new WorldConfiguration(world.getMinHeight(), world.getMaxHeight(), size);
  }

  private static double worldSize(Object value) {
    if (value instanceof Number number) return number.doubleValue();
    if (value instanceof String text) {
      try {
        return Double.parseDouble(text.trim());
      } catch (NumberFormatException invalid) {
        // Report all invalid sizes with the world name in readWorldConfiguration.
      }
    }
    return Double.NaN;
  }

  public static Component getPrefix() {
    return MiniMessage.miniMessage().deserialize(prefix);
  }

  /** Get the ./plugins/Dimensions/config.yml instance of FileConfiguration */
  public static FileConfiguration getConfig() {
    return config;
  }
}

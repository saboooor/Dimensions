package me.xxastaspastaxx.dimensions.addons.customworlds;

import java.util.Locale;
import java.util.logging.Level;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddonPriority;
import me.xxastaspastaxx.dimensions.addons.customworlds.generators.VoidWorldGenerator;
import me.xxastaspastaxx.dimensions.addons.customworlds.generators.WorldGenerator;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.customportal.PortalConfiguration;
import org.bukkit.Bukkit;
import org.bukkit.World.Environment;
import org.bukkit.WorldCreator;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.Listener;

public class DimensionsCustomWorlds extends DimensionsAddon implements Listener {

  public DimensionsCustomWorlds() {
    super(
        "DimensionsCustomWorldsAddon",
        "4.0.0",
        "Custom world generator",
        DimensionsAddonPriority.HIGHEST);
  }

  @Override
  public void registerPortal(YamlConfiguration portalConfig, CustomPortal portal) {
    String name = portalConfig.getString("Addon.WorldGenerator.Name", "none").trim();
    if (name.isEmpty() || name.equalsIgnoreCase("none") || !portal.isEnabled()) return;
    String world = portal.getWorldName();
    // Avoid creating a new folder from a YAML list, coerced scalar or invisible padding.
    if ((portalConfig.contains("World.Name") && !portalConfig.isString("World.Name"))
        || world == null
        || world.isBlank()
        || !world.equals(world.strip())
        || world.chars().anyMatch(Character::isISOControl))
      throw new IllegalArgumentException(
          "World.Name must be a world name without leading or trailing whitespace or control"
              + " characters. Quote numeric names.");
    if (Bukkit.getWorld(world) != null) return;

    WorldGenerator generator = WorldGenerator.valueOf(name);
    if (generator == null) {
      Bukkit.getLogger().warning("[Dimensions] Unknown generator " + name + " for world " + world);
      return;
    }
    try {
      String environment = portalConfig.getString("Addon.WorldGenerator.Environment", "NORMAL");
      var creator =
          new WorldCreator(world)
              .generator(generator)
              .environment(Environment.valueOf(environment.trim().toUpperCase(Locale.ROOT)));
      if (generator == WorldGenerator.VOID) {
        creator.generateStructures(false);
        if (PortalConfiguration.flag(portalConfig, "Addon.WorldGenerator.SpawnPlatform", false))
          creator.generator(new VoidWorldGenerator(true));
      }
      // getLong silently turns quoted seeds into zero and narrows out-of-range values.
      String seed = portalConfig.getString("Addon.WorldGenerator.Seed");
      if (seed != null) creator.seed(Long.parseLong(seed.trim()));
      if (Bukkit.createWorld(creator) == null)
        Bukkit.getLogger().warning("[Dimensions] Could not load custom world " + world);
    } catch (RuntimeException error) {
      Bukkit.getLogger()
          .log(Level.WARNING, "[Dimensions] Could not create custom world " + world, error);
    }
  }
}

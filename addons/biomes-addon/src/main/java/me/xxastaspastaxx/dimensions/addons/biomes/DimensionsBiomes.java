package me.xxastaspastaxx.dimensions.addons.biomes;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddonPriority;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.events.CustomPortalIgniteEvent;
import me.xxastaspastaxx.dimensions.events.CustomPortalUseEvent;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.block.Biome;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

public class DimensionsBiomes extends DimensionsAddon implements Listener {

  private final Function<NamespacedKey, Biome> resolveBiome;

  public DimensionsBiomes() {
    this(key -> Registry.BIOME.get(key));
  }

  DimensionsBiomes(Function<NamespacedKey, Biome> resolveBiome) {
    super(
        "DimensionsBiomesAddon",
        "4.0.0",
        "Disable portals in certain biomes",
        DimensionsAddonPriority.NORMAL);
    this.resolveBiome = resolveBiome;
  }

  @Override
  public void onEnable(Dimensions pl) {
    Bukkit.getPluginManager().registerEvents(this, pl);
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.NORMAL)
  public void onPortalIgnite(CustomPortalIgniteEvent e) {
    checkBiome(e.getCompletePortal(), e.getEntity(), e);
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.NORMAL)
  public void onPortalUse(CustomPortalUseEvent e) {
    checkBiome(e.getCompletePortal(), e.getEntity(), e);
  }

  private void checkBiome(CompletePortal portal, Entity entity, Cancellable event) {
    if (!(getOption(portal, "biomesEnabled") instanceof Collection<?> enabled)) return;
    Biome biome = portal.getCenter().getBlock().getBiome();
    if ((!enabled.isEmpty() && !enabled.contains(biome))
        || (getOption(portal, "biomesDisabled") instanceof Collection<?> disabled
            && disabled.contains(biome))) {
      event.setCancelled(true);
      if (entity instanceof Player
          && getOption(portal, "biomesDenyMessage") instanceof String message)
        entity.sendMessage(message);
    }
  }

  @Override
  public void registerPortal(YamlConfiguration portalConfig, CustomPortal portal) {
    Object spec = portalConfig.get("Addon.Biomes.Allowed", "all");
    List<?> entries = spec instanceof List<?> list ? list : List.of(spec);
    ArrayList<Biome> disabled = new ArrayList<>();
    ArrayList<Biome> enabled = new ArrayList<>();
    boolean all = false;
    for (Object entry : entries) {
      if (!(entry instanceof String names))
        throw new IllegalArgumentException("Addon.Biomes.Allowed requires biome names");
      for (String token : names.split(",", -1)) {
        String name = token.trim().toLowerCase(Locale.ROOT);
        if (name.equals("all")) {
          all = true;
          continue;
        }
        boolean excluded = name.startsWith("!");
        if (excluded) name = name.substring(1).trim();
        NamespacedKey key = NamespacedKey.fromString(name);
        Biome biome = key == null ? null : resolveBiome.apply(key);
        if (biome == null)
          throw new IllegalArgumentException("Unknown biome in Addon.Biomes.Allowed: " + token);
        (excluded ? disabled : enabled).add(biome);
      }
    }

    if (all) enabled.clear();
    boolean restricted = !enabled.isEmpty() || !disabled.isEmpty();
    setOption(portal, "biomesEnabled", restricted ? enabled : null);
    setOption(portal, "biomesDisabled", restricted ? disabled : null);
    setOption(
        portal,
        "biomesDenyMessage",
        restricted
            ? portalConfig
                .getString("Addon.Biomes.DenyMessage", "This portal cannot be used in this biome.")
                .replace("&", "§")
            : null);
  }
}

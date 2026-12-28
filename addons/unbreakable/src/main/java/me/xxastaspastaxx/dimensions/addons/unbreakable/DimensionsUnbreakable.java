package me.xxastaspastaxx.dimensions.addons.unbreakable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddonPriority;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalDestroyCause;
import me.xxastaspastaxx.dimensions.events.CustomPortalBreakEvent;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

public class DimensionsUnbreakable extends DimensionsAddon implements Listener {

  public DimensionsUnbreakable() {
    super(
        "DimensionsUnbreakableAddon",
        "4.0.0",
        "Unbreakable portals",
        DimensionsAddonPriority.NORMAL);
  }

  @Override
  public void onEnable(Dimensions pl) {
    Bukkit.getPluginManager().registerEvents(this, pl);
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.NORMAL)
  public void destroyPortal(CustomPortalBreakEvent e) {
    Object option = getOption(e.getCompletePortal(), "unbreakableList");
    if (option instanceof Collection<?> reasons && reasons.contains(e.getCause())) {
      e.setCancelled(true);
    }
  }

  @Override
  public void registerPortal(YamlConfiguration portalConfig, CustomPortal portal) {
    Object raw = portalConfig.get("Addon.Unbreakable", List.of());
    var entries = raw instanceof List<?> list ? list : List.of(raw);
    var reasons = EnumSet.noneOf(CustomPortalDestroyCause.class);
    for (var entry : entries) {
      if (!(entry instanceof String name)) {
        throw new IllegalArgumentException("Addon.Unbreakable requires destruction cause names");
      }
      String cause = name.trim().toUpperCase(Locale.ROOT);
      if (cause.equals("EXPLOSION")) {
        // The original README used one name for the two blast sources.
        reasons.add(CustomPortalDestroyCause.ENTITY);
        reasons.add(CustomPortalDestroyCause.BLOCK_PHYSICS);
      } else {
        try {
          reasons.add(CustomPortalDestroyCause.valueOf(cause));
        } catch (IllegalArgumentException ex) {
          throw new IllegalArgumentException("Unknown Addon.Unbreakable cause " + name, ex);
        }
      }
    }
    // Keep the list representation used by existing add-ons.
    setOption(portal, "unbreakableList", reasons.isEmpty() ? null : new ArrayList<>(reasons));
  }
}

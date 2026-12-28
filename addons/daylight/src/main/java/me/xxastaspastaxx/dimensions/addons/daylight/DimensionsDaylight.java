package me.xxastaspastaxx.dimensions.addons.daylight;

import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddonPriority;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalIgniteCause;
import me.xxastaspastaxx.dimensions.events.CustomPortalIgniteEvent;
import me.xxastaspastaxx.dimensions.events.CustomPortalUseEvent;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

public class DimensionsDaylight extends DimensionsAddon implements Listener {

  public DimensionsDaylight() {
    super(
        "DimensionsDayLightAddon",
        "4.0.0",
        "Limit portal ignition and use to a window of world time",
        DimensionsAddonPriority.NORMAL);
  }

  @Override
  public void onEnable(Dimensions pl) {
    Bukkit.getPluginManager().registerEvents(this, pl);
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.NORMAL)
  public void onPortalIgnite(CustomPortalIgniteEvent e) {
    // Entrances restored at night must still be available when the window opens.
    if (e.getCause() == CustomPortalIgniteCause.LOAD_PORTAL
        || e.getCause() == CustomPortalIgniteCause.EXIT_PORTAL) return;
    checkWindow(e.getCompletePortal(), e.getEntity(), e);
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.NORMAL)
  public void onPortalUse(CustomPortalUseEvent e) {
    checkWindow(e.getCompletePortal(), e.getEntity(), e);
  }

  private void checkWindow(CompletePortal complete, Entity entity, Cancellable event) {
    if (getOption(complete, "dayLightMin") == null || isOk(complete, complete.getWorld().getTime()))
      return;
    event.setCancelled(true);
    if (entity instanceof Player
        && getOption(complete, "dayLightDenyMessage") instanceof String message)
      entity.sendMessage(message);
  }

  public boolean isOk(CompletePortal complete, long time) {
    if (!(getOption(complete, "dayLightMin") instanceof Number start)
        || !(getOption(complete, "dayLightMax") instanceof Number stop)) return true;
    int min = start.intValue();
    int max = stop.intValue();
    return min < max ? time >= min && time <= max : time >= min || time <= max;
  }

  private static int tick(YamlConfiguration config, String key) {
    String path = "Addon.DayLightSensor." + key;
    Object raw = config.get(path, 0);
    // Older examples put quotes around the tick numbers.
    if (raw instanceof String text) {
      try {
        raw = Integer.valueOf(text.trim());
      } catch (NumberFormatException ignored) {
        // Report the affected config path below.
      }
    }
    if (raw instanceof Number number
        && number.doubleValue() == number.intValue()
        && number.intValue() >= 0
        && number.intValue() <= 24000) return number.intValue();
    throw new IllegalArgumentException(path + " must be a whole number from 0 to 24000");
  }

  @Override
  public void registerPortal(YamlConfiguration portalConfig, CustomPortal portal) {
    int min = tick(portalConfig, "StartAllow");
    int max = tick(portalConfig, "StopAllow");
    setOption(portal, "dayLightMin", min == max ? null : min);
    setOption(portal, "dayLightMax", min == max ? null : max);
    setOption(
        portal,
        "dayLightDenyMessage",
        min == max
            ? null
            : portalConfig
                .getString(
                    "Addon.DayLightSensor.DenyMessage",
                    "You cannot use this portal at this time of day.")
                .replace("&", "§"));
  }
}

package me.xxastaspastaxx.dimensions.addons.timedportals;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsScheduler;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddonPriority;
import me.xxastaspastaxx.dimensions.addons.particles.ParticlePack;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.completePortal.PortalGeometry;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalDestroyCause;
import me.xxastaspastaxx.dimensions.events.CustomPortalBreakEvent;
import me.xxastaspastaxx.dimensions.events.CustomPortalIgniteEvent;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;

public class DimensionsTimedPortals extends DimensionsAddon implements Listener {

  private Plugin pl;

  private final HashMap<CompletePortal, List<ScheduledTask>> threads = new HashMap<>();

  public DimensionsTimedPortals() {
    super(
        "DimensionsTimedPortalsAddon",
        "4.0.0",
        "Portals unlit after some time",
        DimensionsAddonPriority.NORMAL);
  }

  @Override
  public void onEnable(Dimensions pl) {
    this.pl = pl;

    Bukkit.getPluginManager().registerEvents(this, pl);
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
  public synchronized void postPortalIgnite(CustomPortalIgniteEvent e) {
    CompletePortal complete = e.getCompletePortal();
    stop(complete);
    if (!(getOption(complete, "timedPortalsDestroyAfter") instanceof Number delay)
        || delay.longValue() <= 0) return;

    List<ScheduledTask> countdown = new ArrayList<>();
    threads.put(complete, countdown);
    try {
      if (getOption(complete, "timedPortalsEffects") instanceof List<?> effects) {
        for (Object value : effects) {
          if (!(value instanceof String effect)) continue;
          String[] parts = effect.split("->", 2);
          if (parts.length != 2 || parts[1].isBlank()) continue;
          long millis;
          try {
            millis = Long.parseLong(parts[0].trim());
          } catch (NumberFormatException ignored) {
            continue;
          }
          if (millis < 0 || millis > delay.longValue()) continue;
          String pack = parts[1].trim();
          countdown.add(
              DimensionsScheduler.runDelayed(
                  pl,
                  complete.getCenter(),
                  () -> {
                    if (isCurrent(complete, countdown)) ParticlePack.get(pack).begin(complete);
                  },
                  ticks(millis)));
        }
      }
      countdown.add(
          DimensionsScheduler.runDelayed(
              pl,
              complete.getCenter(),
              () -> {
                if (isCurrent(complete, countdown))
                  destroy(complete, (String) getOption(complete, "timedPortalsAction"));
              },
              ticks(delay.longValue())));
    } catch (RuntimeException error) {
      stop(complete);
      throw error;
    }
  }

  private static long ticks(long millis) {
    return Math.max(1, millis / 50);
  }

  private synchronized boolean isCurrent(CompletePortal portal, List<ScheduledTask> countdown) {
    return threads.get(portal) == countdown;
  }

  private synchronized void stop(CompletePortal portal) {
    var tasks = threads.remove(portal);
    if (tasks != null) tasks.forEach(ScheduledTask::cancel);
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
  public void postPortalDestroy(CustomPortalBreakEvent e) {
    stop(e.getCompletePortal());
  }

  @Override
  public synchronized void onDisable() {
    threads.values().forEach(tasks -> tasks.forEach(ScheduledTask::cancel));
    threads.clear();
  }

  public void destroy(CompletePortal completePortal, String action) {
    stop(completePortal);

    if (action.startsWith("Close")) {
      Dimensions.getCompletePortalManager()
          .removePortal(completePortal, CustomPortalDestroyCause.PLUGIN, null);
    } else if (action.startsWith("Destroy")) {
      Dimensions.getCompletePortalManager()
          .removePortal(completePortal, CustomPortalDestroyCause.PLUGIN, null);

      PortalGeometry geom = completePortal.getPortalGeometry();
      Vector min = geom.getMin();
      Vector max = geom.getMax();
      boolean zAxis = geom.iszAxis();

      for (double y = min.getY(); y <= max.getY(); y++) {
        for (double side = zAxis ? min.getZ() : min.getX();
            side <= (zAxis ? max.getZ() : max.getX());
            side++) {
          (new Location(
                  completePortal.getWorld(),
                  zAxis ? min.getX() : side,
                  y,
                  !zAxis ? min.getZ() : side))
              .getBlock()
              .setType(Material.AIR);
        }
      }
    }

    if (action.contains("{explode%")
        && Math.random() <= Integer.parseInt(action.split("%")[1].replace("}", "")) / 100) {
      completePortal.getWorld().createExplosion(completePortal.getCenter(), 5);
    }
  }

  @Override
  public void registerPortal(YamlConfiguration portalConfig, CustomPortal portal) {

    int millis =
        portalConfig.contains("Addon.TimedPortals.DestroyAfterMillis")
            ? portalConfig.getInt("Addon.TimedPortals.DestroyAfterMillis")
            : Math.clamp(
                portalConfig.getInt("Addon.TimedPortals.DestroyAfter", 0) * 50L,
                0,
                Integer.MAX_VALUE);
    if (millis <= 0) return;

    setOption(portal, "timedPortalsDestroyAfter", millis);
    setOption(
        portal, "timedPortalsAction", portalConfig.getString("Addon.TimedPortals.Action", "Close"));
    setOption(
        portal, "timedPortalsEffects", portalConfig.getStringList("Addon.TimedPortals.Effects"));

    return;
  }
}

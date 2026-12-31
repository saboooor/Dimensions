package me.xxastaspastaxx.dimensions.addons.timedportals;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsScheduler;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddonPriority;
import me.xxastaspastaxx.dimensions.addons.PortalExpiry;
import me.xxastaspastaxx.dimensions.addons.particles.ParticlePack;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.customportal.PortalConfiguration;
import me.xxastaspastaxx.dimensions.events.CustomPortalBreakEvent;
import me.xxastaspastaxx.dimensions.events.CustomPortalIgniteEvent;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.plugin.Plugin;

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
      // A portable countdown can carry effects onto a server without the optional Particles JAR.
      if (getOption(complete, "timedPortalsEffects") instanceof List<?> effects
          && !effects.isEmpty()
          && Dimensions.getAddonManager().getAddonByName("DimensionsParticlesAddon") != null) {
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
                    if (isCurrent(complete, countdown))
                      ParticlePack.get(pack)
                          .playOnce(complete, () -> isCurrent(complete, countdown));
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
    return Math.max(1, Math.ceilDiv(millis, 50L));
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
  public void onPortalUnload(CompletePortal portal, CompletePortal survivingPartner) {
    stop(portal);
  }

  @Override
  public synchronized void onDisable() {
    threads.values().forEach(tasks -> tasks.forEach(ScheduledTask::cancel));
    threads.clear();
  }

  public void destroy(CompletePortal completePortal, String action) {
    stop(completePortal);

    PortalExpiry.expire(
        completePortal,
        null,
        action,
        () -> completePortal.getWorld().createExplosion(completePortal.getCenter(), 5));
  }

  @Override
  public void registerPortal(YamlConfiguration portalConfig, CustomPortal portal) {

    long millis =
        portalConfig.contains("Addon.TimedPortals.DestroyAfterMillis")
            ? PortalConfiguration.integer(portalConfig, "Addon.TimedPortals.DestroyAfterMillis", 0)
            : PortalConfiguration.integer(portalConfig, "Addon.TimedPortals.DestroyAfter", 0) * 50L;
    if (millis <= 0) return;

    String action = PortalExpiry.configuredAction(portalConfig, "Addon.TimedPortals.Action");
    // Keep the existing Integer option for ordinary delays without truncating long tick counts.
    if (millis <= Integer.MAX_VALUE) setOption(portal, "timedPortalsDestroyAfter", (int) millis);
    else setOption(portal, "timedPortalsDestroyAfter", millis);
    setOption(portal, "timedPortalsAction", action);
    setOption(
        portal, "timedPortalsEffects", portalConfig.getStringList("Addon.TimedPortals.Effects"));

    return;
  }
}

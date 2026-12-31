package me.xxastaspastaxx.dimensions.addons.limiteduses;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsScheduler;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddonPriority;
import me.xxastaspastaxx.dimensions.addons.PortalExpiry;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.customportal.PortalConfiguration;
import me.xxastaspastaxx.dimensions.events.CustomPortalUseEvent;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.plugin.Plugin;

public class DimensionsLimitedUses extends DimensionsAddon implements Listener {

  private Plugin pl;
  private final ConcurrentMap<CompletePortal, Integer> pending = new ConcurrentHashMap<>();

  public DimensionsLimitedUses() {
    super(
        "DimensionsLimitedUsesAddon",
        "4.0.0",
        "Portals can now only be used specific amount of times",
        DimensionsAddonPriority.NORMAL);
  }

  @Override
  public void onEnable(Dimensions pl) {
    this.pl = pl;

    Bukkit.getPluginManager().registerEvents(this, pl);
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
  public void postPortalUse(CustomPortalUseEvent e) {

    CompletePortal complete = e.getCompletePortal();
    Object maxUsesOBJ = getOption(complete, "limitedUses");
    if (maxUsesOBJ == null) return;

    Object hubWorldName = getOption(complete, "hubWorld");
    if (hubWorldName != null) {
      if (complete.getWorld().getName().contentEquals((String) hubWorldName)) return;
    }
    int maxUses = ((Number) maxUsesOBJ).intValue();
    // Reserve the last slot while the exit loads. The count is persisted only on success.
    pending.compute(
        complete,
        (portal, inFlight) -> {
          int reserved = inFlight == null ? 0 : inFlight;
          if ((long) reserved + used(portal) >= maxUses) {
            e.setCancelled(true);
            return inFlight;
          }
          return reserved + 1;
        });
    if (e.isCancelled()) return;
    // Commands and proxy transfers can complete a use without a local teleport.
    e.onUseResult(
        success -> {
          try {
            if (success && !complete.isBroken()) recordUse(e, maxUses);
          } finally {
            pending.computeIfPresent(complete, (portal, count) -> count == 1 ? null : count - 1);
          }
        });
  }

  private static int used(CompletePortal complete) {
    return complete.getTag("portalUses") instanceof Number count ? count.intValue() : 0;
  }

  private void recordUse(CustomPortalUseEvent e, int maxUses) {
    CompletePortal complete = e.getCompletePortal();
    String action = (String) getOption(complete, "limitedUsesAction");
    int uses = used(complete);
    complete.setTag("portalUses", ++uses);
    if (uses >= maxUses) {
      PortalExpiry.expire(
          complete,
          e.getEntity(),
          action,
          () ->
              DimensionsScheduler.runDelayed(
                  pl,
                  complete.getCenter(),
                  () -> complete.getWorld().createExplosion(complete.getCenter(), 5),
                  1));
    }
  }

  @Override
  public void registerPortal(YamlConfiguration portalConfig, CustomPortal portal) {

    int uses = PortalConfiguration.integer(portalConfig, "Addon.LimitedUses.MaxUses", 0);
    if (uses == 0) return;

    String action = PortalExpiry.configuredAction(portalConfig, "Addon.LimitedUses.Action");
    setOption(portal, "limitedUses", uses);
    setOption(portal, "limitedUsesAction", action);
  }
}

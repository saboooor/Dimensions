package me.xxastaspastaxx.dimensions.addons.particles;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsScheduler;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddonPriority;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.events.CustomPortalBreakEvent;
import me.xxastaspastaxx.dimensions.events.CustomPortalIgniteEvent;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.plugin.Plugin;

public class DimensionsParticles extends DimensionsAddon implements Listener {

  private Plugin pl;

  private final ConcurrentHashMap<CompletePortal, Playback> playbacks = new ConcurrentHashMap<>();
  private boolean disabled;

  private static final class Playback {
    final List<ParticlePack> packs;
    final List<ScheduledTask> tasks = new ArrayList<>();

    Playback(List<ParticlePack> packs) {
      this.packs = packs;
    }
  }

  public DimensionsParticles() {
    super("DimensionsParticlesAddon", "4.0.0", "Particles!!!", DimensionsAddonPriority.NORMAL);
  }

  @Override
  public synchronized void onEnable(Dimensions pl) {
    disabled = false;
    this.pl = pl;

    Bukkit.getPluginManager().registerEvents(this, pl);
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
  public synchronized void postIgnitePortal(CustomPortalIgniteEvent e) {
    if (disabled) return;
    CompletePortal portal = e.getCompletePortal();
    stop(portal, playbacks.get(portal));
    if (!(getOption(portal, "particlePacks") instanceof List<?> configured)) return;
    var packs =
        configured.stream()
            .filter(ParticlePack.class::isInstance)
            .map(ParticlePack.class::cast)
            .filter(ParticlePack::hasEffects)
            .toList();
    if (packs.isEmpty()) return;

    var playback = new Playback(packs);
    playbacks.put(portal, playback);
    try {
      for (ParticlePack pack : packs) {
        playback.tasks.add(
            DimensionsScheduler.runAtFixedRate(
                pl, portal.getCenter(), () -> tick(portal, playback, pack), 1, pack.frequency()));
      }
      portal.setCustomParticlesActive(true);
    } catch (RuntimeException error) {
      stop(portal, playback);
      throw error;
    }
  }

  private void tick(CompletePortal portal, Playback playback, ParticlePack pack) {
    if (playbacks.get(portal) != playback) return;
    // A monitor can observe ignition before registration or the first fill fails.
    var manager = Dimensions.getCompletePortalManager();
    if (manager == null || !manager.isRegistered(portal)) {
      stop(portal, playback);
      return;
    }
    synchronized (playback) {
      if (playbacks.get(portal) == playback) pack.begin(portal);
    }
  }

  private synchronized void stop(CompletePortal portal, Playback playback) {
    if (playback == null || !playbacks.remove(portal, playback)) return;
    synchronized (playback) {
      portal.setCustomParticlesActive(false);
      playback.packs.forEach(pack -> pack.remove(portal));
      playback.tasks.forEach(ScheduledTask::cancel);
    }
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
  public void postDestroyPortal(CustomPortalBreakEvent e) {
    var portal = e.getCompletePortal();
    stop(portal, playbacks.get(portal));
  }

  @Override
  public void onPortalUnload(CompletePortal portal, CompletePortal survivingPartner) {
    stop(portal, playbacks.get(portal));
  }

  @Override
  public void registerPortal(YamlConfiguration portalConfig, CustomPortal portal) {
    var packs = ParticlePack.load(portalConfig.getStringList("Addon.Particles"));
    packs.removeIf(pack -> !pack.hasEffects());
    setOption(portal, "particlePacks", packs.isEmpty() ? null : packs);
  }

  @Override
  public synchronized void onDisable() {
    disabled = true;
    playbacks.forEach(this::stop);
    ParticlePack.unloadAll();
  }
}

package me.xxastaspastaxx.dimensions.addons.betterportals;

import com.lauriethefish.betterportals.api.BetterPortal;
import com.lauriethefish.betterportals.api.BetterPortalsAPI;
import com.lauriethefish.betterportals.api.PortalDirection;
import com.lauriethefish.betterportals.api.PortalPosition;
import com.lauriethefish.betterportals.api.PortalPredicate;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsScheduler;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddonPriority;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.completePortal.PortalEntity;
import me.xxastaspastaxx.dimensions.completePortal.PortalGeometry;
import me.xxastaspastaxx.dimensions.completePortal.PortalLinks;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalDestroyCause;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalIgniteCause;
import me.xxastaspastaxx.dimensions.customportal.PortalConfiguration;
import me.xxastaspastaxx.dimensions.events.CustomPortalBreakEvent;
import me.xxastaspastaxx.dimensions.events.CustomPortalIgniteEvent;
import me.xxastaspastaxx.dimensions.events.CustomPortalUseEvent;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;

public class DimensionsBetterPortals extends DimensionsAddon implements Listener {

  private Plugin pl;

  private BetterPortalsAPI bpAPI;

  private static final class PendingExit {
    volatile ScheduledTask task;
    volatile boolean running;
  }

  private final Map<CompletePortal, PendingExit> tasks = new ConcurrentHashMap<>();

  private final Map<CompletePortal, UUID> views = new ConcurrentHashMap<>();
  private TravelPredicate predicate;

  public DimensionsBetterPortals() {
    super(
        "DimensionsBetterPortalsAddon",
        "4.0.0",
        "Hook for the better portals plugin",
        DimensionsAddonPriority.NORMAL);
  }

  @Override
  public boolean onLoad(Dimensions main) {
    this.pl = main;

    return main.getServer().getPluginManager().getPlugin("BetterPortals") != null;
  }

  @Override
  public void onEnable(Dimensions pl) {
    Dimensions.getCommandManager()
        .registerCommand(
            new MirrorPortalCommand(
                "mirror", "", new String[0], "Make the portal look the other way", "", true, this));
    this.pl = pl;
    bpAPI = BetterPortalsAPI.get();
    predicate = new TravelPredicate();
    bpAPI.addPortalTeleportPredicate(predicate);
    Bukkit.getPluginManager().registerEvents(this, pl);
  }

  // BetterPortals 0.8 exposes no predicate removal. An old predicate must be inert after reload
  // and must not keep the add-on or its active portals alive.
  static final class TravelPredicate implements PortalPredicate {
    private volatile boolean active = true;

    @Override
    public boolean test(@NotNull BetterPortal portal, @NotNull Player player) {
      if (!active || !"dimensions".equals(portal.getName())) return true;
      var manager = Dimensions.getCompletePortalManager();
      CompletePortal origin =
          manager.getCompletePortal(portal.getOriginPos().getLocation(), false, false);
      CompletePortal destination =
          manager.getCompletePortal(portal.getDestPos().getLocation(), false, false);
      if (origin == null || destination == null) return false;
      CustomPortalUseEvent event = new CustomPortalUseEvent(origin, player, destination);
      Bukkit.getPluginManager().callEvent(event);
      return !event.isTeleportDisabled() && !event.isCancelled();
    }
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
  public void onPortalUse(CustomPortalUseEvent e) {
    CompletePortal complete = e.getCompletePortal();
    Object temp = getOption(complete, "betterPortal");
    if (temp == null) return;

    PendingExit pending = tasks.get(complete);
    if ((pending != null && pending.running)
        || (e.isManagedTeleport() && views.containsKey(complete))) e.setCancelled(true);
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
  public void postIgnitePortal(CustomPortalIgniteEvent e) {
    if (e.getCause() == CustomPortalIgniteCause.EXIT_PORTAL) return;
    CompletePortal complete = e.getCompletePortal();
    Object temp = getOption(complete, "betterPortal");
    if (temp == null) return;

    if (views.containsKey(complete)) return;

    boolean mirrored = Boolean.TRUE.equals(complete.getTag("mirrored"));
    if (e.getCause() == CustomPortalIgniteCause.LOAD_PORTAL
        && Boolean.TRUE.equals(complete.getTag("betterPortal"))) {
      // The saved peer may no longer exist, or may load later.
      clearViewTags(complete);
    }
    CompletePortal linked = complete.getLinkedPortal();
    if (linked != null) {
      link(complete, linked, mirrored);
      return;
    }

    if (e.getCause() == CustomPortalIgniteCause.LOAD_PORTAL) return;

    if (!complete.getCustomPortal().canBuildExitPortal()) return;
    var target = complete.getDestinationLocation(null, null);
    var owner = Dimensions.getCompletePortalManager();
    var pending = new PendingExit();
    if (tasks.putIfAbsent(complete, pending) != null) return;
    try {
      if (e.getEntity() instanceof Player player && Bukkit.isOwnedByCurrentRegion(player))
        player.sendActionBar(Component.text("Creating exit portal..."));
      pending.task =
          DimensionsScheduler.run(
              pl,
              target,
              () -> {
                pending.running = true;
                try {
                  // Ignition can have no entity. A later listener can also cancel or replace the
                  // portal.
                  if (tasks.get(complete) != pending
                      || owner != Dimensions.getCompletePortalManager()
                      || owner.getCompletePortal(complete.getCenter(), false, false) != complete
                      || !Bukkit.isOwnedByCurrentRegion(
                          complete.getDestinationLocation(null, null))) return;
                  CompletePortal exit = complete.getDestinationPortal(true, null, null);
                  if (exit != null
                      && tasks.get(complete) == pending
                      && !views.containsKey(complete)) {
                    link(complete, exit, false);
                  }
                } finally {
                  tasks.remove(complete, pending);
                }
              });
      if (pending.task == null) tasks.remove(complete, pending);
      else if (tasks.get(complete) != pending && !pending.running)
        DimensionsScheduler.cancel(pending.task);
    } catch (RuntimeException failure) {
      tasks.remove(complete, pending);
      throw failure;
    }
  }

  private void cancelExit(CompletePortal portal) {
    PendingExit pending = tasks.remove(portal);
    if (pending != null) DimensionsScheduler.cancel(pending.task);
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
  public void postUsePortal(CustomPortalUseEvent e) {
    CompletePortal complete = e.getCompletePortal();
    Object temp = getOption(complete, "betterPortal");
    if (temp == null) return;

    if (views.containsKey(complete)) return;

    CompletePortal linked = complete.getLinkedPortal();
    if (linked == null) return;
    link(complete, linked, false);
  }

  public void link(CompletePortal completePortal, CompletePortal linked, boolean mirrored) {
    installViews(completePortal, linked, mirrored);
  }

  boolean installViews(CompletePortal origin, CompletePortal linked, boolean mirrored) {
    if (origin == null
        || linked == null
        || origin == linked
        || getOption(origin, "betterPortal") == null
        || getOption(linked, "betterPortal") == null) return false;
    if ((origin.getLinkedPortal() != null && origin.getLinkedPortal() != linked)
        || (linked.getLinkedPortal() != null && linked.getLinkedPortal() != origin)) return false;
    PortalPosition from = position(origin, false);
    PortalPosition to = position(linked, mirrored);
    Vector size = size(origin.getPortalGeometry(), from);
    if (!size.equals(size(linked.getPortalGeometry(), to))) return false;
    BetterPortal outbound =
        bpAPI.createPortal(from, to, size.clone(), UUID.randomUUID(), "dimensions");
    if (outbound == null) return false;
    BetterPortal inbound;
    try {
      inbound = bpAPI.createPortal(to, from, size, UUID.randomUUID(), "dimensions");
    } catch (RuntimeException failure) {
      outbound.remove(false);
      throw failure;
    }
    if (inbound == null) {
      outbound.remove(false);
      return false;
    }
    // Creating either renderer can run other plugin code. The peer may have changed meanwhile.
    if (!PortalLinks.connect(origin, linked)) {
      try {
        outbound.remove(false);
      } finally {
        inbound.remove(false);
      }
      return false;
    }
    showView(origin, outbound, mirrored);
    showView(linked, inbound, mirrored);
    return true;
  }

  private static PortalPosition position(CompletePortal portal, boolean mirrored) {
    PortalGeometry geometry = portal.getPortalGeometry();
    PortalDirection direction =
        geometry.getMin().getBlockY() == geometry.getMax().getBlockY()
            ? PortalDirection.UP
            : geometry.iszAxis() ? PortalDirection.EAST : PortalDirection.NORTH;
    return new PortalPosition(portal.getCenter(), mirrored ? direction.getOpposite() : direction);
  }

  private static Vector size(PortalGeometry geometry, PortalPosition position) {
    Vector span = geometry.getMax().clone().subtract(geometry.getMin());
    return position.getDirection().swapVector(span).subtract(new Vector(1, 1, 1));
  }

  private void showView(CompletePortal portal, BetterPortal view, boolean mirrored) {
    UUID previous = views.put(portal, view.getId());
    if (previous != null) removeRenderer(previous);
    portal.setTag("betterPortal", true);
    portal.setTag("hidePortalInside", true);
    portal.setTag("hidePortalParticles", true);
    portal.setTag("mirrored", mirrored ? true : null);
    // Only clear the visual blocks. destroy(null) also breaks travel and cancels all timers.
    Runnable hide =
        () -> {
          if (views.containsKey(portal)) PortalEntity.destroyAll(portal.getPortalEntities());
        };
    if (Bukkit.isOwnedByCurrentRegion(portal.getCenter())) hide.run();
    else DimensionsScheduler.run(pl, portal.getCenter(), hide);
  }

  private void removeRenderer(UUID id) {
    try {
      BetterPortal renderer = bpAPI.getPortalById(id);
      if (renderer != null) renderer.remove(false);
    } catch (RuntimeException failure) {
      pl.getLogger().log(Level.WARNING, "Could not remove BetterPortals view " + id, failure);
    }
  }

  private void clearView(CompletePortal portal, boolean redraw) {
    UUID id = views.remove(portal);
    if (id == null) return;
    removeRenderer(id);
    clearViewTags(portal);
    if (redraw) portal.fill(null);
  }

  private static void clearViewTags(CompletePortal portal) {
    portal.setTag("betterPortal", null);
    portal.setTag("hidePortalInside", null);
    portal.setTag("hidePortalParticles", null);
    portal.setTag("mirrored", null);
    portal.setTag("cheatPredicate", null);
  }

  public void unlink(CompletePortal complete) {
    removeViews(complete, true);
  }

  private void removeViews(CompletePortal origin, boolean redrawOrigin) {
    if (!views.containsKey(origin)) return;
    clearView(origin, redrawOrigin);
    CompletePortal peer = origin.getLinkedPortal();
    if (peer != null && peer.getLinkedPortal() == origin) clearView(peer, true);
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.NORMAL)
  public void onPortalDestroy(CustomPortalBreakEvent e) {
    CompletePortal complete = e.getCompletePortal();
    Object temp = getOption(complete, "betterPortal");
    if (temp == null) return;

    PendingExit pending = tasks.get(complete);
    if (pending != null && pending.running) {
      e.setCancelled(true);
      return;
    }

    if (e.getCause() == CustomPortalDestroyCause.PLAYER_INSIDE && views.containsKey(complete))
      e.setCancelled(true);
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
  public void postDestroyPortal(CustomPortalBreakEvent e) {
    cancelExit(e.getCompletePortal());
    removeViews(e.getCompletePortal(), false);
  }

  @Override
  public void onPortalUnload(CompletePortal portal, CompletePortal survivingPartner) {
    cancelExit(portal);
    if (!views.containsKey(portal)) return;
    clearView(portal, false);
    if (survivingPartner != null
        && !survivingPartner.isBroken()
        && survivingPartner.getLinkedPortal() == null) clearView(survivingPartner, true);
  }

  @Override
  public void onDisable() {
    if (predicate != null) predicate.active = false;
    tasks.keySet().forEach(this::cancelExit);
    for (CompletePortal portal : views.keySet()) clearView(portal, false);
  }

  @Override
  public void registerPortal(YamlConfiguration portalConfig, CustomPortal portal) {

    if (!PortalConfiguration.flag(portalConfig, "Addon.EnableBetterPortals", true)) return;

    setOption(portal, "betterPortal", views);
  }
}

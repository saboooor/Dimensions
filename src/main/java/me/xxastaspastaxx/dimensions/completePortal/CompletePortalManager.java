package me.xxastaspastaxx.dimensions.completePortal;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Predicate;
import java.util.logging.Level;
import java.util.stream.Collectors;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsDebbuger;
import me.xxastaspastaxx.dimensions.DimensionsScheduler;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalDestroyCause;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalIgniteCause;
import me.xxastaspastaxx.dimensions.events.CustomPortalBreakEvent;
import me.xxastaspastaxx.dimensions.events.CustomPortalIgniteEvent;
import me.xxastaspastaxx.dimensions.settings.DimensionsSettings;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.NumberConversions;

/** Manages all the complete portals */
public class CompletePortalManager {

  private final Dimensions plugin;
  private final CompletePortalLoader loader;
  private final AtomicLong portalRevision = new AtomicLong();
  private final Set<CompletePortal> registering = ConcurrentHashMap.newKeySet();
  private final Set<CompletePortal> removing = ConcurrentHashMap.newKeySet();

  private final CopyOnWriteArrayList<CompletePortal> completePortals = new CopyOnWriteArrayList<>();
  private final PortalChunkIndex index = new PortalChunkIndex(completePortals);

  /**
   * Constructor of the manager
   *
   * @param pl
   */
  public CompletePortalManager(Dimensions pl) {
    this(pl, new CompletePortalLoader());
  }

  CompletePortalManager(Dimensions plugin, CompletePortalLoader loader) {
    this.plugin = plugin;
    this.loader = loader;
  }

  /**
   * Get all the complete portals that have been built
   *
   * @return all the complete portals that have been built
   */
  public ArrayList<CompletePortal> getCompletePortals() {
    return new ArrayList<CompletePortal>(completePortals);
  }

  /** Check membership in this manager without allocating a snapshot of every portal. */
  public boolean isRegistered(CompletePortal portal) {
    return index.contains(portal);
  }

  /**
   * Get the complete portal that matches the location given
   *
   * @param location the location to check at
   * @param outside true to check if the location is at the frame of the portal
   * @param corner true to check if the location is at the corners of the portal
   */
  public CompletePortal getCompletePortal(Location location, boolean outside, boolean corner) {
    for (CompletePortal complete : index.at(location)) {
      if (complete.isInsidePortal(location, outside, corner)) return complete;
    }
    return null;
  }

  /**
   * Get the complete portals that match the location given
   *
   * @param location the location to check at
   * @param outside true to check if the location is at the frame of the portals
   * @param corner true to check if the location is at the corners of the portals
   */
  public List<CompletePortal> getCompletePortals(
      Location location, boolean outside, boolean corner) {
    List<CompletePortal> res = new ArrayList<CompletePortal>();

    for (CompletePortal complete : index.at(location)) {
      if (complete.isInsidePortal(location, outside, corner)) res.add(complete);
    }

    return res;
  }

  /**
   * Get the complete portals in the given world
   *
   * @param world the world the check in
   */
  public ArrayList<CompletePortal> getCompletePortals(World world) {
    return completePortals.stream()
        .filter(complete -> complete.getWorld().equals(world))
        .collect(Collectors.toCollection(ArrayList::new));
  }

  /**
   * Create a single-search overlap test for exit candidates within the given horizontal reach. Keep
   * the vertical range unrestricted for searches that span the entire world height.
   */
  public Predicate<BoundingBox> createExitOverlapTest(World world, Location center, double reach) {
    double x = center.getX();
    double z = center.getZ();
    return new Predicate<>() {
      private long revision = -1;
      private BoundingBox[] nearby;

      @Override
      public boolean test(BoundingBox candidate) {
        long current = portalRevision.get();
        if (revision != current) {
          nearby =
              getCompletePortals(world).stream()
                  .map(portal -> portal.getPortalGeometry().getBoundingBox())
                  .filter(
                      box ->
                          box.getMinX() <= x + reach
                              && box.getMaxX() >= x - reach
                              && box.getMinZ() <= z + reach
                              && box.getMaxZ() >= z - reach)
                  .toArray(BoundingBox[]::new);
          revision = current;
        }
        for (BoundingBox box : nearby) {
          if (box.overlaps(candidate)) return true;
        }
        return false;
      }
    };
  }

  /**
   * Get the complete portals in the given world in the specific chunk
   *
   * @param world the world the check in
   * @param x chunk X
   * @param z chunk Z
   */
  public ArrayList<CompletePortal> getCompletePortals(World world, int x, int z) {
    return index.inChunk(world, x, z).stream()
        .filter(complete -> complete.isInChunk(world, x, z))
        .collect(Collectors.toCollection(ArrayList::new));
  }

  /**
   * Get the complete portals in the given world that are specific CustomPortal
   *
   * @param customPortal the type of the portal
   * @param world the world the check in
   */
  public ArrayList<CompletePortal> getCompletePortals(CustomPortal customPortal, World world) {
    return completePortals.stream()
        .filter(
            complete ->
                complete.getCustomPortal().equals(customPortal)
                    && complete.getWorld().equals(world))
        .collect(Collectors.toCollection(ArrayList::new));
  }

  /**
   * Get the complete portals that are specific CustomPortal
   *
   * @param customPortal the type of the portal
   */
  public ArrayList<CompletePortal> getCompletePortals(CustomPortal customPortal) {
    return completePortals.stream()
        .filter(complete -> complete.getCustomPortal().equals(customPortal))
        .collect(Collectors.toCollection(ArrayList::new));
  }

  /**
   * Get the nearest portals inside a radius
   *
   * @param loc the center of the search
   * @param searchRadius the radius
   */
  public ArrayList<CompletePortal> getNearestPortals(Location loc, int searchRadius) {

    final double searchRadiusSquared = NumberConversions.square(searchRadius);

    return completePortals.stream()
        .filter(
            complete ->
                complete.getWorld().equals(loc.getWorld())
                    && complete.getCenter().distanceSquared(loc) <= searchRadiusSquared)
        .collect(Collectors.toCollection(ArrayList::new));
  }

  /**
   * Get the nearest portals inside a radius that are specific CustomPortal
   *
   * @param loc the center of the search
   * @param searchRadius the radius
   * @param customPortal the CustomPortal
   */
  public ArrayList<CompletePortal> getNearestPortals(
      Location loc, int searchRadius, CustomPortal customPortal) {

    final double searchRadiusSquared = NumberConversions.square(searchRadius);

    return completePortals.stream()
        .filter(
            complete ->
                complete.getWorld().equals(loc.getWorld())
                    && complete.getCustomPortal().equals(customPortal)
                    && complete.getCenter().distanceSquared(loc) <= searchRadiusSquared)
        .collect(Collectors.toCollection(ArrayList::new));
  }

  /**
   * Get the nearest live portal inside the destination world border.
   *
   * @param teleportLocation the center of the search
   * @param sample the portal to check for similarities
   * @param ratio the world ratio
   * @param sameAxis true to allow only portals with the same axis
   * @param sameSize true to allow only portals with the same size
   * @param predicate if it tests true, then the portal will be included in the search
   */
  public CompletePortal getNearestPortal(
      Location teleportLocation,
      CompletePortal sample,
      double ratio,
      boolean sameAxis,
      boolean sameSize,
      Predicate<CompletePortal> predicate) {
    if (sameAxis || sameSize) {
      PortalGeometry frame = sample.getPortalGeometry();
      return findNearestPortal(
          teleportLocation,
          sample.getCustomPortal(),
          ratio,
          candidate ->
              frame.matchesFrame(candidate.getPortalGeometry(), sameAxis, sameSize)
                  && predicate.test(candidate));
    }
    return findNearestPortal(teleportLocation, sample.getCustomPortal(), ratio, predicate);
  }

  /** Find the nearest live entrance of a type inside the world border. */
  public CompletePortal getNearestPortal(Location location, CustomPortal type) {
    return findNearestPortal(location, type, 1, candidate -> true);
  }

  private CompletePortal findNearestPortal(
      Location teleportLocation,
      CustomPortal type,
      double ratio,
      Predicate<CompletePortal> predicate) {
    double closestDistance = NumberConversions.square(DimensionsSettings.searchRadius * ratio);
    World world = teleportLocation.getWorld();
    if (world == null) return null;
    var border = world.getWorldBorder();
    CompletePortal closestPortal = null;
    for (CompletePortal complete : completePortals) {
      if (!complete.getCustomPortal().equals(type)
          || complete.getWorld() != world
          || complete.isBroken()) continue;
      if (DimensionsSettings.ignoreLinkedPortals && complete.getLinkedPortal() != null) continue;
      // Keep user predicates in registration order, including candidates outside the radius.
      if (!predicate.test(complete)) continue;
      Location temp = complete.getCenter();
      double dist =
          NumberConversions.square(temp.getX() - teleportLocation.getX())
              + NumberConversions.square(temp.getZ() - teleportLocation.getZ());

      // An excluded entrance must not narrow the search and hide an accessible one.
      if (closestDistance > dist && border.isInside(temp)) {
        closestDistance = dist;
        closestPortal = complete;
      }
    }

    return closestPortal;
  }

  /**
   * Get the nearest live portal inside the destination world border.
   *
   * @param teleportLocation the center of the search
   * @param sample the portal to check for similarities
   * @param ratio the world ratio
   * @param sameAxis true to allow only portals with the same axis
   * @param sameSize true to allow only portals with the same size
   */
  public CompletePortal getNearestPortal(
      Location teleportLocation,
      CompletePortal sample,
      double ratio,
      boolean sameAxis,
      boolean sameSize) {
    return getNearestPortal(teleportLocation, sample, ratio, sameAxis, sameSize, (portal) -> true);
  }

  /**
   * Register a new CompletePortal
   *
   * @param completePortal the portal to register
   * @param igniter the entity causing the ignite
   * @param cause the cause of the ignite
   * @param item the item used to ignite
   * @return the complete portal <b>THE COMPLETE PORTAL MIGHT DIFFERENT THAN THE PORTAL SUPPLIED</b>
   * @see CustomPortalIgniteEvent#replaceCompletePortal(CompletePortal)
   */
  public CompletePortal createNew(
      CompletePortal completePortal,
      Entity igniter,
      CustomPortalIgniteCause cause,
      ItemStack item) {

    if (!canRegister(completePortal) || !registering.add(completePortal)) return null;
    try {
      if (isRegistered(completePortal)) return null;
      CustomPortalIgniteEvent igniteEvent =
          new CustomPortalIgniteEvent(completePortal, cause, igniter, item);
      Bukkit.getPluginManager().callEvent(igniteEvent);
      if (igniteEvent.isCancelled()) return null;
      CompletePortal selected = igniteEvent.getCompletePortal();
      if (!canRegister(selected) || !index.add(selected)) return null;
      portalRevision.incrementAndGet();
      try {
        selected.fill(null);
      } catch (RuntimeException failure) {
        // A failed restore still has a pending save row. Do not also persist a partial portal.
        if (index.remove(selected)) {
          portalRevision.incrementAndGet();
          try {
            discard(selected);
          } catch (RuntimeException cleanup) {
            if (cleanup != failure) failure.addSuppressed(cleanup);
          }
        }
        throw failure;
      }
      if (cause != CustomPortalIgniteCause.LOAD_PORTAL) playIgnitionSound(selected);
      return selected;
    } finally {
      registering.remove(completePortal);
    }
  }

  private static boolean canRegister(CompletePortal portal) {
    return portal != null
        && !portal.brokenPortal
        && portal.getPortalGeometry() != null
        && portal.getCustomPortal() != null
        && portal.getCustomPortal().isEnabled();
  }

  private static void playIgnitionSound(CompletePortal completePortal) {
    Object soundOpt =
        me.xxastaspastaxx.dimensions.addons.DimensionsAddon.getOption(
            completePortal, "igniteSound");
    me.xxastaspastaxx.dimensions.DimensionsUtils.playPortalSound(
        completePortal.getCenter(), soundOpt, org.bukkit.Sound.BLOCK_PORTAL_TRIGGER, 1.0f, 1.0f);
  }

  /**
   * Unregister the complete portal
   *
   * @param completePortal the portal to remove
   * @param cause the cause of the removal
   * @param destroyer the entity causing the removel
   * @return true if the portal was removed
   */
  public boolean removePortal(
      CompletePortal completePortal, CustomPortalDestroyCause cause, Entity destroyer) {

    // Timers and break listeners can both try to retire the same portal. Do not hold a lock
    // across event dispatch, which can itself call removePortal.
    if (!removing.add(completePortal)) return false;
    try {
      if (!isRegistered(completePortal)) return false;
      CustomPortalBreakEvent breakEvent =
          new CustomPortalBreakEvent(completePortal, cause, destroyer);
      Bukkit.getPluginManager().callEvent(breakEvent);
      if (breakEvent.isCancelled() || !index.remove(completePortal)) return false;
      portalRevision.incrementAndGet();
      DimensionsDebbuger.DEBUG.print("DESTROYED BY " + cause + " " + destroyer);
      discard(completePortal);
      return true;
    } finally {
      removing.remove(completePortal);
    }
  }

  private static void discard(CompletePortal completePortal) {
    PortalLinks.retire(completePortal);
    completePortal.destroy(null);
  }

  /** Apply the world's travel settings before retrying saved entrances. */
  public void worldLoaded(World world) {
    if (!plugin.isEnabled()
        || this != Dimensions.getCompletePortalManager()
        || Bukkit.getWorld(world.getName()) != world) return;
    // A world can be recreated before the deferred unload check has run.
    for (CompletePortal portal : completePortals) {
      World previous = portal.getWorld();
      if (previous != world && world.getName().equalsIgnoreCase(previous.getName())) {
        suspendWorld(previous);
        break;
      }
    }
    DimensionsSettings.worldLoaded(world);
    loader.worldLoaded(this, world);
  }

  /** Check the outcome after the cancellable world event has finished. */
  public void worldUnloading(World world) {
    DimensionsScheduler.run(
        plugin,
        () -> {
          if (plugin.isEnabled()
              && this == Dimensions.getCompletePortalManager()
              && Bukkit.getWorld(world.getName()) != world) suspendWorld(world);
        });
  }

  private void suspendWorld(World world) {
    DimensionsSettings.worldUnloaded(world);
    var retired = loader.worldUnloaded(this, world);
    if (retired.isEmpty()) return;
    retired.keySet().forEach(CompletePortal::stopTasks);
    requestSave();
    // Never invoke add-ons inside the loader lock or send a destructive break event.
    var addons = Dimensions.getAddonManager();
    if (addons == null) return;
    for (var addon : addons.getActiveAddons()) {
      retired.forEach(
          (portal, peer) -> {
            try {
              addon.onPortalUnload(portal, peer);
            } catch (RuntimeException | LinkageError error) {
              plugin
                  .getLogger()
                  .log(
                      Level.WARNING,
                      "Could not release portal for " + addon.getClass().getName(),
                      error);
            }
          });
    }
  }

  boolean detach(CompletePortal portal) {
    if (!index.remove(portal)) return false;
    portalRevision.incrementAndGet();
    PortalLinks.retire(portal);
    return true;
  }

  /** Collect world saves from the same tick before taking a snapshot. */
  public void requestSave() {
    loader.requestSave(plugin, completePortals);
  }

  /** Save the portals */
  public void save() {
    save(true);
  }

  public void save(boolean destroy) {
    synchronized (loader) {
      loader.save(completePortals, destroy);
      if (destroy) loader.cancelPendingRestores();
    }
  }

  /** Load the portals */
  public void loadAll() {
    synchronized (loader) {
      loader.loadAll();
    }
  }
}

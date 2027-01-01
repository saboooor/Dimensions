package me.xxastaspastaxx.dimensions.completePortal;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsDebbuger;
import me.xxastaspastaxx.dimensions.DimensionsScheduler;
import me.xxastaspastaxx.dimensions.DimensionsUtils;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalIgniteCause;
import me.xxastaspastaxx.dimensions.events.CustomPortalUseEvent;
import me.xxastaspastaxx.dimensions.settings.DimensionsSettings;
import me.xxastaspastaxx.dimensions.settings.WorldConfiguration;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

/**
 * Utility class holding teleportation and location-finding logic for CompletePortal. This keeps
 * CompletePortal.java clean and focused on portal state representation.
 */
class CompletePortalTeleporter {

  // The same world name (and even the same UUID) can refer to a replacement after a reload.
  private static boolean currentWorld(World world) {
    return world != null && Bukkit.getWorld(world.getName()) == world;
  }

  private static boolean availableLanding(Location location) {
    World world = location.getWorld();
    return currentWorld(world) && world.getWorldBorder().isInside(location);
  }

  private static World returnWorld(CompletePortal portal) {
    String last = portal.lastLinkedWorldName;
    if (last != null) return Bukkit.getWorld(last);
    World fallback = DimensionsSettings.fallbackWorld;
    return fallback != null ? fallback : portal.world;
  }

  /** Only a return trip may use the fallback. A missing destination must not redirect travel. */
  private static Location travelTarget(
      CompletePortal portal, Location overrideLocation, World overrideWorld) {
    World target = overrideWorld;
    if (target == null) {
      String name = portal.destinationWorldName;
      target = name == null ? portal.customPortal.getWorld() : Bukkit.getWorld(name);
      if (target == null) return null;
      if (name == null && portal.world.equals(target)) target = returnWorld(portal);
    }
    return currentWorld(target) ? portal.getDestinationLocation(overrideLocation, target) : null;
  }

  private static void reportMissingWorld(Entity en) {
    if (en instanceof Player) {
      en.sendMessage(
          DimensionsSettings.getPrefix()
              .append(
                  net.kyori.adventure.text.Component.text(
                      "§cThe destination world is not loaded or does not exist.")));
    }
  }

  public static void handleEntity(CompletePortal portal, Entity en) {
    handleEntity(portal, en, false);
  }

  static void handleEntity(CompletePortal portal, Entity en, boolean immediate) {
    if (portal.destinationWorldName != null
        ? Bukkit.getWorld(portal.destinationWorldName) == null
        : portal.getLinkedPortal() == null && portal.customPortal.getWorld() == null) {
      if (DimensionsSettings.enableDebugLogging) {
        List<World> worlds = Bukkit.getWorlds();
        ArrayList<String> worldNames = new ArrayList<>();
        for (World w : worlds) {
          worldNames.add(w.getName());
        }
        Bukkit.getLogger()
            .info(
                "[Dimensions-Debug] Destination world \""
                    + (portal.destinationWorldName != null
                        ? portal.destinationWorldName
                        : portal.customPortal.getWorldName())
                    + "\" for portal at "
                    + portal.getCenter()
                    + " is missing or not loaded. Loaded worlds: ["
                    + String.join(", ", worldNames)
                    + "]");
      }
      reportMissingWorld(en);
      return;
    }

    if (portal.hasInHold(en) || portal.brokenPortal) {
      if (DimensionsSettings.enableDebugLogging && en instanceof Player) {
        Bukkit.getLogger()
            .info(
                "[Dimensions-Debug] handleEntity early return: hasInHold="
                    + portal.hasInHold(en)
                    + ", broken="
                    + portal.brokenPortal
                    + " for player "
                    + en.getName());
      }
      return;
    }

    if (DimensionsSettings.enableDebugLogging && en instanceof Player) {
      Bukkit.getLogger()
          .info(
              "[Dimensions-Debug] handleEntity scheduling teleport for player "
                  + en.getName()
                  + " from portal at "
                  + portal.getCenter());
    }

    boolean skipDelay =
        immediate
            || (en instanceof Player player
                && (player.getGameMode() == GameMode.CREATIVE
                    || player.getGameMode() == GameMode.SPECTATOR));
    long delayTicks = skipDelay ? 0 : 20L * portal.customPortal.getTeleportDelay();

    // Folia can retire an entity before scheduling. A null task must not reserve a queue slot.
    portal.queue.computeIfAbsent(
        en,
        entity -> {
          var attempt = new Attempt(portal, entity);
          attempt.countdown =
              DimensionsScheduler.runEntityDelayed(
                  entity,
                  Dimensions.getInstance(),
                  () -> beginTeleport(attempt),
                  () -> {
                    if (attempt.countdown != null) portal.queue.remove(entity, attempt);
                  },
                  delayTicks);
          return attempt.countdown == null ? null : attempt;
        });
  }

  static final class Attempt {
    private enum Phase {
      PREPARING,
      WAITING,
      TRANSFERRING,
      FINISHED
    }

    final CompletePortal portal;
    final Entity entity;
    private volatile ScheduledTask countdown;
    final List<Consumer<Boolean>> results = new ArrayList<>();
    private final AtomicReference<Phase> phase = new AtomicReference<>(Phase.PREPARING);
    CompletePortal pendingLink;

    Attempt(CompletePortal portal, Entity entity) {
      this.portal = portal;
      this.entity = entity;
    }

    boolean active() {
      return !portal.brokenPortal && portal.queue.get(entity) == this;
    }

    boolean startWaiting() {
      return phase.compareAndSet(Phase.PREPARING, Phase.WAITING) && active();
    }

    // Called after removal from the queue. During event dispatch listeners can still register
    // results. Once teleportAsync starts, the move itself can release the entrance before success.
    void cancel() {
      if (phase.compareAndSet(Phase.WAITING, Phase.FINISHED)) complete(false);
      DimensionsScheduler.cancel(countdown);
    }

    boolean startTransfer() {
      return phase.compareAndSet(Phase.WAITING, Phase.TRANSFERRING) && active();
    }

    void finish(boolean success) {
      if (phase.getAndSet(Phase.FINISHED) != Phase.FINISHED) complete(success);
    }

    private void complete(boolean success) {
      portal.queue.remove(entity, this);
      // A rejected or obsolete trip must not claim an exit. Publish the pair before listeners run.
      if (success
          && pendingLink != null
          && currentWorld(portal.world)
          && currentWorld(pendingLink.getWorld())) PortalLinks.connect(portal, pendingLink);
      if (results.isEmpty()) return;
      Runnable notifyListeners =
          () -> {
            for (var listener : results) {
              try {
                listener.accept(success);
              } catch (RuntimeException failure) {
                Dimensions.getInstance()
                    .getLogger()
                    .log(java.util.logging.Level.WARNING, "Portal use listener failed", failure);
              }
            }
          };
      // The old region can no longer accept tasks after a world unload. Listeners
      // still need the result to release charges and reserved portal uses.
      if (!currentWorld(portal.world))
        DimensionsScheduler.run(Dimensions.getInstance(), notifyListeners);
      else if (Bukkit.isOwnedByCurrentRegion(portal.getCenter())) notifyListeners.run();
      else DimensionsScheduler.run(Dimensions.getInstance(), portal.getCenter(), notifyListeners);
    }
  }

  private static void beginTeleport(Attempt attempt) {
    CompletePortal portal = attempt.portal;
    Entity en = attempt.entity;
    if (attempt.countdown == null || portal.queue.get(en) != attempt) return;
    if (portal.brokenPortal || !en.isValid()) {
      portal.queue.remove(en, attempt);
      return;
    }

    try {
      // A preview must not permanently pair the entrance before listeners can redirect the trip.
      CompletePortal preview = portal.getLinkedPortal();
      Location searchPoint = null;
      if (preview == null) {
        searchPoint = travelTarget(portal, null, null);
        if (searchPoint == null) {
          reportMissingWorld(en);
          attempt.finish(false);
          return;
        }
        preview = resolveDestination(portal, false, searchPoint, false);
      }
      if (preview != null && !currentWorld(preview.getWorld())) {
        reportMissingWorld(en);
        attempt.finish(false);
        return;
      }
      CustomPortalUseEvent event = new CustomPortalUseEvent(portal, en, preview, attempt.results);
      Bukkit.getPluginManager().callEvent(event);
      // Keep accepting the one-shot tag from older add-ons.
      if (portal.takeTag("disableTP") != null) event.disableTeleport();
      if (event.isCancelled() || event.isTeleportDisabled()) {
        if (DimensionsSettings.enableDebugLogging) {
          Bukkit.getLogger()
              .info("[Dimensions-Debug] Portal teleport cancelled for " + en.getName());
        }
        // Do not fire the event on every update while the entity remains inside.
        portal.queue.computeIfPresent(
            en,
            (entity, current) -> {
              if (current != attempt) return current;
              portal.pushToHold(entity);
              return null;
            });
        attempt.finish(false);
        return;
      }

      CompletePortal destination = event.getDestinationPortal();
      Location override = event.getDestinationOverride();
      // Keep the searched world instance through dispatch unless a listener redirects the trip.
      if (destination == null && override == null)
        override = searchPoint != null ? searchPoint : travelTarget(portal, null, null);
      Location target = destination != null ? destination.getCenter() : override;
      // Leaving now must release fees and limited uses even if a chunk or region task never runs.
      // Listeners can move the player, unload a world or select a different destination.
      if (!attempt.startWaiting()
          || !en.isValid()
          || target == null
          || !currentWorld(target.getWorld())
          || (destination != null
              && (destination.isBroken()
                  || !target.getWorld().getWorldBorder().isInside(target)))) {
        attempt.finish(false);
        return;
      }
      boolean link = event.shouldLinkDestination(preview);
      target
          .getWorld()
          .getChunkAtAsync(target)
          .thenAccept(
              chunk -> {
                if (chunk == null || !attempt.active() || !currentWorld(target.getWorld())) {
                  attempt.finish(false);
                  return;
                }
                DimensionsScheduler.run(
                    Dimensions.getInstance(),
                    target,
                    () -> finishLoading(attempt, destination, target, link, event));
              })
          .exceptionally(
              error -> {
                attempt.finish(false);
                logFailure(error);
                return null;
              });
    } catch (RuntimeException error) {
      attempt.finish(false);
      throw error;
    }
  }

  private static void finishLoading(
      Attempt attempt,
      CompletePortal destination,
      Location target,
      boolean link,
      CustomPortalUseEvent event) {
    CompletePortal portal = attempt.portal;
    Entity en = attempt.entity;
    // A player may have left and re-entered while the destination chunk was loading.
    try {
      if (!attempt.active()
          || !currentWorld(target.getWorld())
          || (Bukkit.isOwnedByCurrentRegion(en) && !en.isValid())) {
        attempt.finish(false);
        return;
      }
      EntityType transformation = portal.customPortal.getEntityTransformation(en.getType());
      // Cloning reads and removes the original entity on the exit region. Never spawn a
      // replacement when the source has retired or belongs to another Folia region.
      if (transformation != null
          && (en instanceof Player || !Bukkit.isOwnedByCurrentRegion(en) || !en.isValid())) {
        attempt.finish(false);
        DimensionsDebbuger.DEBUG.print(
            "Skipping transformation without an owned, valid non-player source");
        return;
      }
      CompletePortal exit;
      Location arrival;
      if (destination == null && !portal.customPortal.canBuildExitPortal()) {
        arrival = prepareLanding(portal, target);
        if (arrival == null) {
          attempt.finish(false);
          return;
        }
        // A point override can land in an unrelated entrance. Suppress immediate re-entry there
        // without turning that entrance into the trip's destination or linking it to the source.
        var interior =
            Dimensions.getCompletePortalManager().getCompletePortal(arrival, false, false);
        exit =
            interior != null
                    && (en instanceof Player
                        || interior.getCustomPortal().isEnableEntitiesTeleport())
                ? interior
                : null;
      } else {
        exit = destination != null ? destination : resolveDestination(portal, true, target, false);
        if (exit == null || exit.brokenPortal) {
          attempt.finish(false);
          return;
        }
        arrival = exit.getCenter();
        arrival.setY(exit.getPortalGeometry().getInsideMin().getY());
        // The border may have moved during chunk loading or the search may have found a
        // different portal. Check the actual landing before linking or transforming.
        if (!availableLanding(arrival)) {
          attempt.finish(false);
          return;
        }
        if (link && (portal.getLinkedPortal() != exit || exit.getLinkedPortal() != portal))
          attempt.pendingLink = exit;
        // Result listeners must see the final portal even when it was built after dispatch.
        if (destination == null) event.setDestinationPortal(exit);
      }
      if (transformation != null) {
        boolean transformed = transform(attempt, exit, arrival, transformation);
        attempt.finish(transformed);
        if (transformed) playTravelSound(portal, arrival);
        return;
      }

      Runnable teleport = () -> teleport(attempt, exit, arrival);
      if (Bukkit.isOwnedByCurrentRegion(en)) {
        teleport.run();
      } else {
        Runnable retired = () -> attempt.finish(false);
        if (DimensionsScheduler.runEntityDelayed(en, Dimensions.getInstance(), teleport, retired, 1)
            == null) retired.run();
      }
    } catch (RuntimeException error) {
      attempt.finish(false);
      throw error;
    }
  }

  private static boolean transform(
      Attempt attempt, CompletePortal exit, Location arrival, EntityType type) {
    Entity source = attempt.entity;
    Location current = source.getLocation();
    arrival.setYaw(current.getYaw());
    arrival.setPitch(current.getPitch());
    World world = arrival.getWorld();
    Entity replacement = world.spawnEntity(arrival, type);
    if (replacement == null) return false;

    boolean committed = false;
    try {
      // Both spawning and copying can dispatch events. A listener may veto the spawn,
      // retire a portal or start a new trip while this attempt is suspended.
      if (!canTransform(attempt, exit, replacement, arrival)) return false;
      DimensionsUtils.cloneEntity(source, replacement);
      if (!canTransform(attempt, exit, replacement, arrival) || !attempt.startTransfer())
        return false;
      if (exit != null) exit.pushToHold(replacement);
      source.remove();
      committed = true;
      return true;
    } finally {
      if (!committed) {
        if (exit != null) exit.removeFromHold(replacement);
        DimensionsScheduler.runOnEntity(
            replacement,
            Dimensions.getInstance(),
            () -> {
              if (replacement.isValid()) replacement.remove();
            });
      }
    }
  }

  private static boolean canTransform(
      Attempt attempt, CompletePortal exit, Entity replacement, Location arrival) {
    return attempt.active()
        && availableLanding(arrival)
        && (exit == null || !exit.brokenPortal)
        && Bukkit.isOwnedByCurrentRegion(attempt.entity)
        && attempt.entity.isValid()
        && Bukkit.isOwnedByCurrentRegion(replacement)
        && replacement.isValid();
  }

  /** Find standing space in the target block, or on top of it if it is already solid. */
  static Location prepareLanding(CompletePortal portal, Location target) {
    World world = target.getWorld();
    Location arrival = target.toBlockLocation().add(0.5, 0, 0.5);
    if (arrival.getY() <= world.getMinHeight()
        || arrival.getY() + 1 >= world.getMaxHeight()
        || !world.getWorldBorder().isInside(arrival)) return null;
    Block feet = arrival.getBlock();
    if (isSolid(feet)) {
      if (arrival.getY() + 2 >= world.getMaxHeight()) return null;
      arrival.add(0, 1, 0);
      feet = feet.getRelative(BlockFace.UP);
    }
    if (!DimensionsUtils.isAir(feet) || !DimensionsUtils.isAir(feet.getRelative(BlockFace.UP)))
      return null;
    Block floor = feet.getRelative(BlockFace.DOWN);
    if (!isSolid(floor)) {
      // Lit portal interiors count as air, but cannot be replaced by a landing platform.
      if (!DimensionsUtils.isAir(floor)
          || !portal.customPortal.getOutsideMaterial().isSolid()
          || Dimensions.getCompletePortalManager()
                  .getCompletePortal(floor.getLocation(), true, true)
              != null) return null;
      floor.setType(portal.customPortal.getOutsideMaterial());
    }
    return arrival;
  }

  private static void teleport(Attempt attempt, CompletePortal exit, Location arrival) {
    CompletePortal portal = attempt.portal;
    Entity en = attempt.entity;
    var reservation = new CompletePortal.ArrivalReservation();
    try {
      // The entity's own scheduler may run a tick after the region checked the landing.
      if (!attempt.active()
          || !availableLanding(arrival)
          || (exit != null && exit.brokenPortal)
          || !en.isValid()) {
        attempt.finish(false);
        return;
      }
      Location current = en.getLocation();
      arrival.setYaw(current.getYaw());
      arrival.setPitch(current.getPitch());

      // Reserve the arrival before teleportAsync fires movement events. Only undo our own hold.
      if (!attempt.startTransfer()) {
        attempt.finish(false);
        return;
      }
      if (exit != null) exit.hold.putIfAbsent(en, reservation);
      en.teleportAsync(arrival)
          .whenComplete(
              (success, error) -> {
                if (error != null || !Boolean.TRUE.equals(success)) {
                  if (exit != null) exit.hold.remove(en, reservation);
                  attempt.finish(false);
                  if (error != null) logFailure(error);
                  return;
                }
                if (exit != null) {
                  if (currentWorld(exit.getWorld()))
                    exit.hold.replace(en, reservation, new Object());
                  else exit.hold.remove(en, reservation);
                }
                attempt.finish(true);
                if (DimensionsSettings.enableDebugLogging) {
                  Bukkit.getLogger().info("[Dimensions-Debug] Teleport completed to " + arrival);
                }
                playTravelSound(portal, arrival);
              });
    } catch (RuntimeException error) {
      if (exit != null) exit.hold.remove(en, reservation);
      attempt.finish(false);
      throw error;
    }
  }

  private static void playTravelSound(CompletePortal portal, Location arrival) {
    if (!currentWorld(arrival.getWorld())) return;
    Object sound = DimensionsAddon.getOption(portal, "travelSound");
    DimensionsUtils.playPortalSound(
        arrival, sound, org.bukkit.Sound.BLOCK_PORTAL_TRAVEL, 1.0f, 1.0f);
  }

  private static void logFailure(Throwable error) {
    Dimensions.getInstance()
        .getLogger()
        .log(java.util.logging.Level.WARNING, "Portal teleport failed", error);
  }

  public static Location getDestinationLocation(
      CompletePortal portal, Location overrideLocation, World overrideWorld) {
    Location newLocation = overrideLocation == null ? portal.getCenter() : overrideLocation.clone();

    World destinationWorld = overrideWorld;
    if (destinationWorld == null && portal.destinationWorldName != null) {
      destinationWorld = Bukkit.getWorld(portal.destinationWorldName);
    }
    if (destinationWorld == null) {
      destinationWorld = portal.customPortal.getWorld();
      if (destinationWorld == null || portal.world.equals(destinationWorld))
        destinationWorld = returnWorld(portal);
      // The public coordinate calculator also serves previews. Managed travel
      // rejects unavailable return worlds in travelTarget before reaching here.
      if (destinationWorld == null) destinationWorld = portal.world;
    }
    newLocation.setWorld(destinationWorld);

    // Fixed exit coordinates are already in destination units. Still respect its border.
    boolean fixed = overrideLocation == null && portal.destinationPosition != null;
    newLocation =
        fixed
            ? portal.destinationPosition.toLocation(destinationWorld)
            : newLocation.multiply(getWorldRatio(portal, destinationWorld));
    WorldBorder border = destinationWorld.getWorldBorder();
    if (!border.isInside(newLocation)) {
      Location center = border.getCenter();
      double margin =
          2.0 * Math.max(1, portal.getPortalGeometry().getPortalWidth(portal.customPortal));
      // A small world may have no room for the usual margin. Start the search at its center
      // and let the existing footprint check reject frames that cannot fit.
      double radius = Math.max(0.0, border.getSize() / 2 - margin);
      newLocation.setX(
          Math.clamp(newLocation.getX(), center.getX() - radius, center.getX() + radius));
      newLocation.setZ(
          Math.clamp(newLocation.getZ(), center.getZ() - radius, center.getZ() + radius));
    }

    if (fixed) return newLocation;
    WorldConfiguration currWorldConfig = DimensionsSettings.getWorldConfiguration(portal.world);
    WorldConfiguration destWorldConfig = DimensionsSettings.getWorldConfiguration(destinationWorld);

    // FIX the world height ratio
    int currMinWorldHeight = currWorldConfig.getMinHeight();
    int currMaxWorldHeight = currWorldConfig.getMaxHeight();
    int currWorldHeight = currMaxWorldHeight - currMinWorldHeight;

    int minWorldHeight = destWorldConfig.getMinHeight();
    int maxWorldHeight = destWorldConfig.getMaxHeight();
    int worldHeight = maxWorldHeight - minWorldHeight;

    double currPercent = (portal.getCenter().getY() - currMinWorldHeight) / currWorldHeight;

    newLocation.setY(worldHeight * currPercent + minWorldHeight);

    return newLocation;
  }

  public static CompletePortal getDestinationPortal(
      CompletePortal portal,
      boolean buildNewPortal,
      Location overrideLocation,
      World overrideWorld) {

    CompletePortal linked = portal.getLinkedPortal();
    if (linked != null) {
      if (overrideWorld == null
          && portal.destinationWorldName != null
          && Bukkit.getWorld(portal.destinationWorldName) == null) return null;
      return !linked.isBroken() && availableLanding(linked.getCenter()) ? linked : null;
    }

    // Add-ons can request an exit before the first trip. Apply the same world selection here.
    Location target = travelTarget(portal, overrideLocation, overrideWorld);
    return target == null ? null : resolveDestination(portal, buildNewPortal, target, true);
  }

  private static CompletePortal resolveDestination(
      CompletePortal portal, boolean buildNewPortal, Location newLocation, boolean link) {
    DimensionsDebbuger.DEBUG.print("New Location: " + newLocation);
    World destinationWorld = newLocation.getWorld();
    DimensionsDebbuger.DEBUG.print("Destination World: " + destinationWorld);
    double ratio = getWorldRatio(portal, destinationWorld);
    DimensionsDebbuger.DEBUG.print("Ratio: " + ratio);

    // Same-world searches can include the entrance itself.
    CompletePortal destination = null;
    if (DimensionsSettings.searchFirstClonePortal)
      destination =
          Dimensions.getCompletePortalManager()
              .getNearestPortal(
                  newLocation, portal, ratio, true, true, candidate -> candidate != portal);

    if (destination == null)
      destination =
          Dimensions.getCompletePortalManager()
              .getNearestPortal(
                  newLocation,
                  portal,
                  ratio,
                  DimensionsSettings.searchSameAxis,
                  DimensionsSettings.searchSameSize,
                  candidate -> candidate != portal);

    DimensionsDebbuger.DEBUG.print(
        "First try for destination (check for already existing portal): " + destination);
    if (destination != null) {
      DimensionsDebbuger.DEBUG.print(
          "Destination not null. DestLocation: " + destination.getCenter());
    }

    if (destination == null) {
      DimensionsDebbuger.DEBUG.print("Destination not found, attempting to create a portal: ");
      if (!buildNewPortal) {
        DimensionsDebbuger.DEBUG.print("buildExitPortal var is false, skipping this time");
        return null;
      }
      Vector span = portal.portalGeometry.getExitSpan(portal.customPortal);
      try (var placement = findExitPlacement(portal, newLocation, span)) {
        if (placement == null) return null;
        DimensionsDebbuger.DEBUG.print("Attempting to build portal at: " + placement.base);
        portal.portalGeometry.buildPortal(placement.base, destinationWorld, portal.customPortal);
        placement.recordPlacement();

        PortalGeometry geom =
            PortalGeometry.getPortalGeometry(portal.customPortal)
                .getPortal(portal.customPortal, placement.interior);
        DimensionsDebbuger.DEBUG.print(
            "Identify built structure: " + (geom == null ? "NOPE" : "Yep"));
        if (geom == null) return null;
        destination =
            Dimensions.getCompletePortalManager()
                .createNew(
                    new CompletePortal(portal.customPortal, destinationWorld, geom),
                    null,
                    CustomPortalIgniteCause.EXIT_PORTAL,
                    null);
        DimensionsDebbuger.DEBUG.print(
            "Created portal instance: " + (destination == null ? "NOPE" : "Yep"));
        if (destination == null) return null;
        placement.commit();
      }
    }

    if (link) {
      if (destination.getWorld() != destinationWorld
          || destination.isBroken()
          || !availableLanding(destination.getCenter())) return null;
      PortalLinks.connect(portal, destination);
    }
    return destination;
  }

  public static double getWorldRatio(CompletePortal portal, World destinationWorld) {
    double currWorldSize = DimensionsSettings.getWorldConfiguration(portal.world).getSize();
    double worldSize = DimensionsSettings.getWorldConfiguration(destinationWorld).getSize();
    double ratio = worldSize / currWorldSize;

    return ratio;
  }

  private static ExitPlacement findExitPlacement(
      CompletePortal portal, Location newLocation, Vector span) {
    World destinationWorld = newLocation.getWorld();
    // Do not let an invalid external override saturate getBlockY() before offset arithmetic.
    double targetY = newLocation.getY();
    if (!Double.isFinite(targetY) || targetY < Integer.MIN_VALUE || targetY > Integer.MAX_VALUE) {
      return null;
    }
    int sizeX = span.getBlockX();
    int sizeZ = span.getBlockZ();
    int height = span.getBlockY();
    boolean horizontal = height == 0;
    boolean zAxis = sizeX == 0;
    int width = zAxis ? sizeZ : sizeX;
    if (!PortalFrame.fits(portal.customPortal, span)) return null;
    ExitPlacement supported = null;
    ExitPlacement floating = null;
    var footprint = new ArrayList<Block>();
    Location checkLocation;

    WorldConfiguration destWorldConfig = DimensionsSettings.getWorldConfiguration(destinationWorld);
    int minWorldHeight =
        Math.max(destinationWorld.getMinHeight() + 1, destWorldConfig.getMinHeight());
    int maxWorldHeight =
        Math.min(destinationWorld.getMaxHeight(), destWorldConfig.getMaxHeight())
            - 1
            - Math.max(1, height);
    if (minWorldHeight > maxWorldHeight) return null;

    var border = destinationWorld.getWorldBorder();
    int radius = Math.max(1, DimensionsSettings.safeSpotSearchRadius);
    var overlaps =
        Dimensions.getCompletePortalManager()
            .createExitOverlapTest(
                destinationWorld, newLocation, radius + Math.max(sizeX, sizeZ) + 1.0);
    BoundingBox candidateBox = new BoundingBox();
    Location corner = newLocation.clone();

    long lowest = (long) minWorldHeight - newLocation.getBlockY();
    long highest = (long) maxWorldHeight - newLocation.getBlockY();
    for (int m = 0; m < radius; m++) {
      checkLocation = newLocation.clone();

      boolean allHeights =
          !horizontal
              && DimensionsSettings.safeSpotSearchRadius > 0
              && DimensionsSettings.safeSpotSearchAllY
              && m == radius - 1;
      // The last pass can start far above or below the legal band. Start at its nearest
      // height, then alternate up and down. Keep offsets relative to the original target
      // so a clamped position never inherits permission to build a floating platform.
      long start = allHeights ? Math.clamp(0L, lowest, highest) : 0;
      long reach = allHeights ? Math.max(start - lowest, highest - start) : m;
      for (long step = 0; step <= 2 * reach; step++) {
        long y = start + (step % 2 == 0 ? -step / 2 : (step + 1) / 2);
        if (y >= lowest && y <= highest) {
          checkLocation.setY(targetY + y);
          int dir = 0;

          int x = 0;
          int z = 0;
          float travel = 1;
          if (!(y >= m || y <= -m)) {
            travel = m * 2 - 0.5f;
            x = -m + 1;
            z = m;
            dir = 1;
          }
          int travelCurr = (int) travel;
          while (x != -m || z != m + 1) {

            checkLocation.setZ(newLocation.getZ() + z);
            checkLocation.setX(newLocation.getX() + x);

            int bx = checkLocation.getBlockX();
            int by = checkLocation.getBlockY();
            int bz = checkLocation.getBlockZ();
            // The builder always uses the entrance axis. Include its two platform strips and
            // use whole block extents, even when the scaled destination is fractional.
            int minX = sizeX == 0 ? bx - 1 : bx;
            int minZ = sizeZ == 0 ? bz - 1 : bz;
            int maxX = bx + Math.max(1, sizeX);
            int maxZ = bz + Math.max(1, sizeZ);
            corner.setX(minX + 0.5);
            corner.setZ(minZ + 0.5);
            boolean inside = border.isInside(corner);
            corner.setX(maxX + 0.5);
            corner.setZ(maxZ + 0.5);
            if (inside && border.isInside(corner)) {
              candidateBox.resize(
                  bx,
                  horizontal ? by - 1 : by,
                  bz,
                  bx + sizeX + 1,
                  by + height + 1,
                  bz + sizeZ + 1);
              if (!overlaps.test(candidateBox)) {
                boolean original = m == 0 && y == 0;
                footprint.clear();
                var fit =
                    horizontal
                        ? checkHorizontalExit(portal, checkLocation, sizeX, sizeZ, footprint)
                        : checkExit(
                            portal, checkLocation, zAxis, height, width, original, footprint);
                if (fit != Fit.BLOCKED && (fit != Fit.SUPPORTED || supported == null)) {
                  var placement = ExitPlacement.capture(checkLocation, span, footprint);
                  if (fit == Fit.LEVEL && placement != null) return placement;
                  if (fit == Fit.SUPPORTED) supported = placement;
                  if (fit == Fit.FLOATING) floating = placement;
                }
              }
            }

            switch (dir) {
              case 0:
                z++;
                break;
              case 1:
                x++;
                break;
              case 2:
                z--;
                break;
              case 3:
                x--;
                break;
              default:
                break;
            }
            if (--travelCurr <= 0) {
              travel += 0.5f;
              travelCurr = (int) travel;
              if (++dir == 4) dir = 0;
            }
          }
        }
      }
    }

    return supported != null ? supported : floating;
  }

  private enum Fit {
    BLOCKED,
    FLOATING,
    SUPPORTED,
    LEVEL
  }

  private static Fit checkHorizontalExit(
      CompletePortal portal, Location base, int width, int depth, List<Block> footprint) {
    Fit fit = Fit.LEVEL;
    for (int dx = 0; dx <= width; dx++) {
      for (int dz = 0; dz <= depth; dz++) {
        Block block =
            base.getWorld()
                .getBlockAt(base.getBlockX() + dx, base.getBlockY(), base.getBlockZ() + dz);
        boolean frame = dx == 0 || dx == width || dz == 0 || dz == depth;
        if (!DimensionsUtils.isAir(block) && (!frame || !portal.customPortal.isPortalBlock(block)))
          return Fit.BLOCKED;
        if (!frame && !DimensionsUtils.isAir(block.getRelative(BlockFace.UP))) return Fit.BLOCKED;
        footprint.add(block);
        Block floor = block.getRelative(BlockFace.DOWN);
        if (!isSolid(floor)) {
          if (!frame && !DimensionsUtils.isAir(floor)) return Fit.BLOCKED;
          if (!frame) footprint.add(floor);
          fit = Fit.SUPPORTED;
        }
      }
    }
    return fit;
  }

  private static Fit checkExit(
      CompletePortal portal,
      Location base,
      boolean zAxis,
      int height,
      int width,
      boolean allowFloating,
      List<Block> footprint) {
    Fit fit = Fit.LEVEL;
    var world = base.getWorld();
    var left = zAxis ? BlockFace.WEST : BlockFace.NORTH;
    var right = left.getOppositeFace();
    for (int side = 0; side <= width; side++) {
      int x = base.getBlockX() + (zAxis ? 0 : side);
      int z = base.getBlockZ() + (zAxis ? side : 0);
      Block bottom = world.getBlockAt(x, base.getBlockY(), z);
      Block below = bottom.getRelative(BlockFace.DOWN);
      boolean supported = isSolid(below);
      if (!supported) {
        // A clear target in a void world may still use the builder's floating platform.
        if (!allowFloating) return Fit.BLOCKED;
        fit = Fit.FLOATING;
      } else if (fit == Fit.LEVEL
          && (!isSolid(below.getRelative(left)) || !isSolid(below.getRelative(right)))) {
        fit = Fit.SUPPORTED;
      }

      if ((side > 0 && side < width) || !supported) {
        if (!safePlatform(bottom.getRelative(left), supported, footprint)
            || !safePlatform(bottom.getRelative(right), supported, footprint)) return Fit.BLOCKED;
      }
      for (int dy = 0; dy <= height; dy++) {
        Block block = dy == 0 ? bottom : world.getBlockAt(x, base.getBlockY() + dy, z);
        footprint.add(block);
        if (DimensionsUtils.isAir(block)) continue;
        boolean frame = dy == 0 || dy == height || side == 0 || side == width;
        if (!frame || !portal.customPortal.isPortalBlock(block)) return Fit.BLOCKED;
      }
    }
    return fit;
  }

  private static boolean safePlatform(Block block, boolean supported, List<Block> footprint) {
    if (!DimensionsUtils.isAir(block)) return supported && block.getType().isSolid();
    footprint.add(block);
    return true;
  }

  private static boolean isSolid(Block block) {
    return !DimensionsUtils.isAir(block) && block.getType().isSolid();
  }
}

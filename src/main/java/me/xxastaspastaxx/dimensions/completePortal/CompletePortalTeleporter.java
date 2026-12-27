package me.xxastaspastaxx.dimensions.completePortal;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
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

/**
 * Utility class holding teleportation and location-finding logic for CompletePortal. This keeps
 * CompletePortal.java clean and focused on portal state representation.
 */
class CompletePortalTeleporter {

  public static void handleEntity(CompletePortal portal, Entity en) {
    if (portal.destinationWorldName != null
        ? Bukkit.getWorld(portal.destinationWorldName) == null
        : portal.linkedPortal == null && portal.customPortal.getWorld() == null) {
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
      if (en instanceof Player) {
        en.sendMessage(
            DimensionsSettings.getPrefix()
                .append(
                    net.kyori.adventure.text.Component.text(
                        "§cThe destination world is not loaded or does not exist.")));
      }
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

    int delay = portal.customPortal.getTeleportDelay() * 20;
    if ((en instanceof Player)
        && (((Player) en).getGameMode() == GameMode.CREATIVE
            || ((Player) en).getGameMode() == GameMode.SPECTATOR)) delay = 0;

    // Folia can retire an entity before scheduling. A null task must not reserve a queue slot.
    final int delayTicks = delay;
    portal.queue.computeIfAbsent(
        en,
        entity -> {
          // A late callback must only act on the countdown it was scheduled for.
          var countdown = new AtomicReference<ScheduledTask>();
          countdown.set(
              DimensionsScheduler.runEntityDelayed(
                  entity,
                  Dimensions.getInstance(),
                  () -> beginTeleport(portal, entity, countdown.get()),
                  () -> {
                    ScheduledTask retired = countdown.get();
                    if (retired != null) portal.queue.remove(entity, retired);
                  },
                  delayTicks));
          return countdown.get();
        });
  }

  private static final class Attempt {
    final CompletePortal portal;
    final Entity entity;
    final ScheduledTask task;
    final List<Consumer<Boolean>> results = new ArrayList<>();
    private final AtomicBoolean finished = new AtomicBoolean();

    Attempt(CompletePortal portal, Entity entity, ScheduledTask task) {
      this.portal = portal;
      this.entity = entity;
      this.task = task;
    }

    void finish(boolean success) {
      if (!finished.compareAndSet(false, true)) return;
      portal.queue.remove(entity, task);
      if (results.isEmpty()) return;
      Runnable notifyListeners =
          () -> {
            for (var listener : results) {
              try {
                // An earlier listener can close the origin after its last use.
                listener.accept(success && !portal.brokenPortal);
              } catch (RuntimeException failure) {
                Dimensions.getInstance()
                    .getLogger()
                    .log(java.util.logging.Level.WARNING, "Portal use listener failed", failure);
              }
            }
          };
      if (Bukkit.isOwnedByCurrentRegion(portal.getCenter())) notifyListeners.run();
      else DimensionsScheduler.run(Dimensions.getInstance(), portal.getCenter(), notifyListeners);
    }
  }

  private static void beginTeleport(CompletePortal portal, Entity en, ScheduledTask task) {
    if (task == null || portal.queue.get(en) != task) return;
    if (portal.brokenPortal) {
      portal.queue.remove(en, task);
      return;
    }

    Attempt attempt = new Attempt(portal, en, task);
    try {
      CustomPortalUseEvent event =
          new CustomPortalUseEvent(
              portal, en, portal.getDestinationPortal(false, null, null), attempt.results);
      Bukkit.getPluginManager().callEvent(event);
      boolean disabled = portal.tags.remove("disableTP") != null;
      if (event.isCancelled() || disabled) {
        if (DimensionsSettings.enableDebugLogging) {
          Bukkit.getLogger()
              .info("[Dimensions-Debug] Portal teleport cancelled for " + en.getName());
        }
        // Do not fire the event on every update while the entity remains inside.
        portal.queue.computeIfPresent(
            en,
            (entity, current) -> {
              if (current != task) return current;
              portal.pushToHold(entity);
              return null;
            });
        attempt.finish(false);
        return;
      }

      CompletePortal destination = event.getDestinationPortal();
      Location target =
          destination == null ? portal.getDestinationLocation(null, null) : destination.getCenter();
      target
          .getWorld()
          .getChunkAtAsync(target)
          .thenAccept(
              chunk -> {
                if (chunk == null) {
                  attempt.finish(false);
                  return;
                }
                DimensionsScheduler.run(
                    Dimensions.getInstance(),
                    target,
                    () -> finishLoading(attempt, destination, target));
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

  private static void finishLoading(Attempt attempt, CompletePortal destination, Location target) {
    CompletePortal portal = attempt.portal;
    Entity en = attempt.entity;
    // A player may have left and re-entered while the destination chunk was loading.
    try {
      if (portal.queue.get(en) != attempt.task || portal.brokenPortal) {
        attempt.finish(false);
        return;
      }
      EntityType transformation = portal.customPortal.getEntityTransformation(en.getType());
      // Cloning reads and removes the original entity on the exit region. Never spawn a
      // replacement when the source has retired or belongs to another Folia region.
      if (transformation != null && (!Bukkit.isOwnedByCurrentRegion(en) || !en.isValid())) {
        attempt.finish(false);
        DimensionsDebbuger.DEBUG.print("Skipping transformation without an owned, valid source");
        return;
      }
      CompletePortal exit = destination != null ? destination : createExit(portal, target);
      if (exit == null || exit.brokenPortal) {
        attempt.finish(false);
        return;
      }

      Location arrival = exit.getCenter();
      arrival.setY(exit.getPortalGeometry().getInsideMin().getY());
      if (transformation != null) {
        Location current = en.getLocation();
        arrival.setYaw(current.getYaw());
        arrival.setPitch(current.getPitch());
        Entity replacement = arrival.getWorld().spawnEntity(arrival, transformation);
        try {
          DimensionsUtils.cloneEntity(en, replacement);
        } catch (RuntimeException error) {
          replacement.remove();
          throw error;
        }
        exit.pushToHold(replacement);
        en.remove();
        attempt.finish(true);
        playTravelSound(portal, arrival);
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

  private static CompletePortal createExit(CompletePortal portal, Location target) {
    if (portal.customPortal.canBuildExitPortal()) {
      return portal.getDestinationPortal(true, null, null);
    }
    CompletePortal exit =
        new CompletePortal(
            portal.customPortal,
            target.getWorld(),
            portal.portalGeometry.createGeometry(target.toVector(), target.toVector()));
    Block floor = exit.getCenter().getBlock().getRelative(BlockFace.DOWN);
    if (!floor.getType().isSolid()) floor.setType(portal.customPortal.getOutsideMaterial());
    return exit;
  }

  private static void teleport(Attempt attempt, CompletePortal exit, Location arrival) {
    CompletePortal portal = attempt.portal;
    Entity en = attempt.entity;
    var reservation = new CompletePortal.ArrivalReservation();
    try {
      if (portal.queue.get(en) != attempt.task
          || portal.brokenPortal
          || exit.brokenPortal
          || !en.isValid()) {
        attempt.finish(false);
        return;
      }
      Location current = en.getLocation();
      arrival.setYaw(current.getYaw());
      arrival.setPitch(current.getPitch());

      // Reserve the arrival before teleportAsync fires movement events. Only undo our own hold.
      exit.hold.putIfAbsent(en, reservation);
      en.teleportAsync(arrival)
          .whenComplete(
              (success, error) -> {
                if (error != null || !Boolean.TRUE.equals(success)) {
                  exit.hold.remove(en, reservation);
                  attempt.finish(false);
                  if (error != null) logFailure(error);
                  return;
                }
                exit.hold.replace(en, reservation, new Object());
                attempt.finish(true);
                if (DimensionsSettings.enableDebugLogging) {
                  Bukkit.getLogger().info("[Dimensions-Debug] Teleport completed to " + arrival);
                }
                playTravelSound(portal, arrival);
              });
    } catch (RuntimeException error) {
      exit.hold.remove(en, reservation);
      attempt.finish(false);
      throw error;
    }
  }

  private static void playTravelSound(CompletePortal portal, Location arrival) {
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
    Location newLocation = overrideLocation == null ? portal.getCenter() : overrideLocation;

    World destinationWorld = overrideWorld;
    if (destinationWorld == null && portal.destinationWorldName != null) {
      destinationWorld = Bukkit.getWorld(portal.destinationWorldName);
    }
    if (destinationWorld == null) {
      destinationWorld = portal.customPortal.getWorld();
      if (destinationWorld == null || portal.world.equals(destinationWorld))
        destinationWorld =
            portal.lastLinkedWorld == null
                ? DimensionsSettings.fallbackWorld
                : portal.lastLinkedWorld;
    }
    if (destinationWorld == null) {
      destinationWorld = portal.world;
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

      double borderX = border.getCenter().getX();
      double borderZ = border.getCenter().getZ();
      double borderSize =
          (border.getSize() / 2)
              - (portal.getPortalGeometry().getPortalWidth(portal.customPortal) * 2);

      if (newLocation.getX() > borderX) {
        newLocation.setX(Math.min(newLocation.getX(), borderX + borderSize));
      } else {
        newLocation.setX(Math.max(newLocation.getX(), borderX - borderSize));
      }

      if (newLocation.getZ() > borderZ) {
        newLocation.setZ(Math.min(newLocation.getZ(), borderZ + borderSize));
      } else {
        newLocation.setZ(Math.max(newLocation.getZ(), borderZ - borderSize));
      }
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

    if (overrideWorld == null
        && portal.destinationWorldName != null
        && Bukkit.getWorld(portal.destinationWorldName) == null) return null;
    if (portal.linkedPortal != null) return portal.linkedPortal;

    Location newLocation = getDestinationLocation(portal, overrideLocation, overrideWorld);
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
      boolean zAxis = portal.portalGeometry.iszAxis();
      byte width = portal.portalGeometry.getPortalWidth(portal.customPortal);
      byte height = portal.portalGeometry.getPortalHeight(portal.customPortal);

      DimensionsDebbuger.DEBUG.print(
          "Exit portal info: zAxis: " + zAxis + ", width: " + width + ", height: " + height);

      Location checkLocation =
          getSafeLocation(portal, newLocation, zAxis, destinationWorld, height, width);
      DimensionsDebbuger.DEBUG.print("SafeLocation found: " + checkLocation);
      if (checkLocation != null) newLocation = checkLocation;
      DimensionsDebbuger.DEBUG.print("Final location: " + newLocation);

      DimensionsDebbuger.DEBUG.print("Attempting to build portal...");
      portal.portalGeometry.buildPortal(newLocation, destinationWorld, portal.customPortal);
      DimensionsDebbuger.DEBUG.print("Portal should be built at: " + newLocation);

      PortalGeometry geom =
          PortalGeometry.getPortalGeometry(portal.customPortal)
              .getPortal(portal.customPortal, newLocation.add(zAxis ? 0 : 1, 1, zAxis ? 1 : 0));

      DimensionsDebbuger.DEBUG.print(
          "Identify built structure: " + (geom == null ? "NOPE" : "Yep"));
      if (geom == null) return null;
      destination =
          Dimensions.getCompletePortalManager()
              .createNew(
                  new CompletePortal(portal.customPortal, newLocation.getWorld(), geom),
                  null,
                  CustomPortalIgniteCause.EXIT_PORTAL,
                  null);
      DimensionsDebbuger.DEBUG.print(
          "Created portal instance: " + (destination == null ? "NOPE" : "Yep"));
      if (destination == null) return null;
    }

    if (destination.getLinkedPortal() == null) {
      portal.setLinkedPortal(destination);
      destination.setLinkedPortal(portal);
    }

    DimensionsDebbuger.DEBUG.print(
        "Final destination portal "
            + (destination == null ? "Houston, we have a problem" : destination.getCenter()));

    return destination;
  }

  public static double getWorldRatio(CompletePortal portal, World destinationWorld) {
    double currWorldSize = DimensionsSettings.getWorldConfiguration(portal.world).getSize();
    double worldSize = DimensionsSettings.getWorldConfiguration(destinationWorld).getSize();
    double ratio = worldSize / currWorldSize;

    return ratio;
  }

  private static Location getSafeLocation(
      CompletePortal portal,
      Location newLocation,
      boolean zAxis,
      World destinationWorld,
      int height,
      int width) {
    Location backupLocation = null;
    Location backupLocation2 = null;
    Location checkLocation;

    WorldConfiguration destWorldConfig = DimensionsSettings.getWorldConfiguration(destinationWorld);
    int maxWorldHeight = destWorldConfig.getMaxHeight() - height;

    var border = destinationWorld.getWorldBorder();
    int radius = DimensionsSettings.safeSpotSearchRadius;
    var overlaps =
        Dimensions.getCompletePortalManager()
            .createExitOverlapTest(
                destinationWorld, newLocation, radius + Math.abs((double) width));
    BoundingBox candidateBox = new BoundingBox();

    for (int m = 0; m < radius; m++) {
      checkLocation = newLocation.clone();

      boolean isCenter = !DimensionsSettings.safeSpotSearchAllY || m < radius - 1;
      int y = 0;
      int yAdd = 1;
      boolean step1 = true;
      while ((isCenter && y != m + 1) || !isCenter) {
        checkLocation.setY(newLocation.getY() + y);
        if (checkLocation.getY() >= destWorldConfig.getMinHeight()
            && checkLocation.getY() <= maxWorldHeight) {
          step1 = true;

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

            if (border.isInside(checkLocation)) {
              candidateBox.resize(
                  checkLocation.getX(),
                  checkLocation.getY(),
                  checkLocation.getZ(),
                  zAxis ? checkLocation.getX() : checkLocation.getX() + width,
                  checkLocation.getY() + height,
                  zAxis ? checkLocation.getZ() + width : checkLocation.getZ());
              if (!overlaps.test(candidateBox)) {
                if (canBuildPortal(
                    portal, checkLocation, zAxis, destinationWorld, height, width, true))
                  return checkLocation;
                if (backupLocation == null
                    && canBuildPortal(
                        portal, checkLocation, !zAxis, destinationWorld, height, width, true))
                  backupLocation = checkLocation.clone();
                if (backupLocation2 == null
                    && canBuildPortal(
                        portal, checkLocation, zAxis, destinationWorld, height, width, false))
                  backupLocation2 = checkLocation.clone();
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
        } else if (!isCenter) {
          if ((step1 = !step1)) break;
        }

        y += yAdd;
        if (yAdd > 0) yAdd = -(++yAdd);
        else yAdd = Math.abs(--yAdd);
      }
    }

    return backupLocation != null ? backupLocation : backupLocation2;
  }

  private static boolean canBuildPortal(
      CompletePortal portal,
      Location checkLocation,
      boolean zAxis,
      World destinationWorld,
      int height,
      int width,
      boolean checkPlatform) {

    double maxY = (checkLocation.getY() + height);
    double maxSide = ((zAxis ? checkLocation.getZ() : checkLocation.getX()) + width);

    for (double y = checkLocation.getY(); y <= maxY; y++) {
      for (double side = (zAxis ? checkLocation.getZ() : checkLocation.getX());
          side <= maxSide;
          side++) {
        Block block =
            new Location(
                    destinationWorld,
                    zAxis ? checkLocation.getX() : side,
                    y,
                    !zAxis ? checkLocation.getZ() : side)
                .getBlock();
        if (y == checkLocation.getY() && !block.getRelative(BlockFace.DOWN).getType().isSolid())
          return false; // check if has bottom

        if (checkPlatform
            && y == checkLocation.getY()
            && (!block
                    .getRelative(BlockFace.DOWN)
                    .getRelative(zAxis ? BlockFace.WEST : BlockFace.SOUTH)
                    .getType()
                    .isSolid()
                || !block
                    .getRelative(BlockFace.DOWN)
                    .getRelative(zAxis ? BlockFace.EAST : BlockFace.NORTH)
                    .getType()
                    .isSolid())) return false;

        if ((y == checkLocation.getY() || y == maxY)
            || ((side == (zAxis ? checkLocation.getZ() : checkLocation.getX()))
                || side == maxSide)) {
          if (!portal.customPortal.isPortalBlock(block) && !DimensionsUtils.isAir(block))
            return false;
        } else {
          if (!DimensionsUtils.isAir(block)) return false;
        }
      }
    }
    return true;
  }
}

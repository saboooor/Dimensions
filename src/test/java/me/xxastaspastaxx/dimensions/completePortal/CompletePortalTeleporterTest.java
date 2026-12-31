package me.xxastaspastaxx.dimensions.completePortal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyFloat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;
import java.util.logging.Logger;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsScheduler;
import me.xxastaspastaxx.dimensions.DimensionsUtils;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.events.CustomPortalUseEvent;
import me.xxastaspastaxx.dimensions.settings.DimensionsSettings;
import me.xxastaspastaxx.dimensions.settings.WorldConfiguration;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.plugin.PluginManager;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.MockedStatic;

class CompletePortalTeleporterTest {
  private final World world = mock(World.class);
  private final WorldBorder border = mock(WorldBorder.class);
  private final Entity entity = mock(Entity.class);
  private final CustomPortal type = mock(CustomPortal.class);
  private final CompletePortal origin = portalAt(0);
  private final CompletePortal exit = portalAt(10);
  private final CompletableFuture<Chunk> loading = new CompletableFuture<>();
  private final CompletableFuture<Boolean> result = new CompletableFuture<>();

  private MockedStatic<Bukkit> bukkit;
  private MockedStatic<Dimensions> dimensions;
  private MockedStatic<DimensionsScheduler> scheduler;
  private ScheduledTask scheduled;
  private Runnable countdown;
  private Runnable retired;
  private final List<Boolean> outcomes = new ArrayList<>();

  private CompletePortal portalAt(int x) {
    return new CompletePortal(
        type, world, new PortalGeometry(new Vector(x, 64, 0), new Vector(x + 4, 69, 0)));
  }

  @BeforeEach
  void setUp() {
    bukkit = mockStatic(Bukkit.class);
    when(world.getName()).thenReturn("world");
    bukkit.when(() -> Bukkit.getWorld("world")).thenReturn(world);
    dimensions = mockStatic(Dimensions.class);
    scheduler = mockStatic(DimensionsScheduler.class);
    Dimensions plugin = mock(Dimensions.class);
    when(plugin.getLogger()).thenReturn(mock(Logger.class));
    dimensions.when(Dimensions::getInstance).thenReturn(plugin);
    var manager = mock(PluginManager.class);
    bukkit.when(Bukkit::getPluginManager).thenReturn(manager);
    doAnswer(
            i -> {
              CustomPortalUseEvent event = i.getArgument(0);
              event.onTeleportResult(outcomes::add);
              return null;
            })
        .when(manager)
        .callEvent(any(CustomPortalUseEvent.class));
    bukkit.when(() -> Bukkit.isOwnedByCurrentRegion(entity)).thenReturn(true);
    scheduler
        .when(
            () ->
                DimensionsScheduler.runEntityDelayed(
                    eq(entity), eq(plugin), any(), any(), anyLong()))
        .thenAnswer(
            invocation -> {
              countdown = invocation.getArgument(2);
              retired = invocation.getArgument(3);
              scheduled = mock(ScheduledTask.class);
              return scheduled;
            });
    scheduler
        .when(() -> DimensionsScheduler.run(eq(plugin), any(Location.class), any()))
        .thenAnswer(
            invocation -> {
              invocation.<Runnable>getArgument(2).run();
              return mock(ScheduledTask.class);
            });
    scheduler
        .when(() -> DimensionsScheduler.run(eq(plugin), any(Runnable.class)))
        .thenAnswer(
            invocation -> {
              invocation.<Runnable>getArgument(1).run();
              return mock(ScheduledTask.class);
            });
    when(entity.getLocation()).thenReturn(origin.getCenter());
    when(entity.isValid()).thenReturn(true);
    when(entity.teleportAsync(any(Location.class))).thenReturn(result);
    when(world.getWorldBorder()).thenReturn(border);
    when(border.isInside(any())).thenReturn(true);
    when(world.getChunkAtAsync(any(Location.class))).thenReturn(loading);
    origin.setLinkedPortal(exit);
    origin.handleEntity(entity);
    countdown.run();
  }

  @AfterEach
  void tearDown() {
    scheduler.close();
    dimensions.close();
    bukkit.close();
  }

  private void cancelInitialAttempt() {
    origin.removeFromHold(entity);
    assertEquals(List.of(false), outcomes);
    outcomes.clear();
  }

  @Test
  void retiredCountdownCannotCancelAReplacement() {
    Runnable stale = retired;
    origin.removeFromHold(entity);
    origin.handleEntity(entity);
    stale.run();
    assertTrue(origin.hasInHold(entity));
  }

  @Test
  void staleCountdownCannotStartTheReplacementEarly() {
    origin.removeFromHold(entity);
    origin.handleEntity(entity);
    Runnable stale = countdown;
    origin.removeFromHold(entity);
    origin.handleEntity(entity);
    stale.run();
    // The only chunk request must still be the one started in setUp.
    verify(world).getChunkAtAsync(any(Location.class));
  }

  @Test
  void failedChunkLoadReleasesTheQueue() {
    loading.completeExceptionally(new IllegalStateException("chunk unavailable"));
    assertEquals(List.of(false), outcomes);
    assertFalse(origin.hasInHold(entity));
    verify(entity, never()).teleportAsync(any(Location.class));
  }

  @Test
  void exitingAndReenteringInvalidatesTheOldChunkRequest() {
    origin.removeFromHold(entity);
    origin.handleEntity(entity);
    loading.complete(mock(Chunk.class));
    verify(entity, never()).teleportAsync(any(Location.class));
    assertTrue(origin.hasInHold(entity));
    assertEquals(List.of(false), outcomes);
  }

  @Test
  void rejectedTeleportReleasesBothPortalsWithoutSound() {
    loading.complete(mock(Chunk.class));
    assertTrue(exit.hasInHold(entity));
    result.complete(false);
    assertEquals(List.of(false), outcomes);
    assertFalse(origin.hasInHold(entity));
    assertFalse(exit.hasInHold(entity));
    verify(world, never()).playSound(any(Location.class), any(Sound.class), anyFloat(), anyFloat());
  }

  @Test
  void failedTeleportDoesNotRemoveANewerHold() {
    loading.complete(mock(Chunk.class));
    exit.removeFromHold(entity);
    exit.pushToHold(entity);
    result.completeExceptionally(new IllegalStateException("teleport unavailable"));
    assertEquals(List.of(false), outcomes);
    assertFalse(origin.hasInHold(entity));
    assertTrue(exit.hasInHold(entity));
  }

  @Test
  void successfulTeleportKeepsOnlyTheArrivalHold() {
    loading.complete(mock(Chunk.class));
    assertTrue(outcomes.isEmpty());
    result.complete(true);
    assertEquals(List.of(true), outcomes);
    assertFalse(origin.hasInHold(entity));
    assertTrue(exit.hasInHold(entity));
    verify(world).playSound(any(Location.class), any(Sound.class), anyFloat(), anyFloat());
  }

  private final List<Entity> nearby = new ArrayList<>();

  private void scanEntities() {
    exit.setLinkedPortal(origin);
    when(type.isEnableEntitiesTeleport()).thenReturn(true);
    when(world.isChunkLoaded(0, 0)).thenReturn(true);
    when(world.getNearbyEntities(any(BoundingBox.class), any()))
        .thenAnswer(
            call -> nearby.stream().filter(call.<Predicate<Entity>>getArgument(1)).toList());
  }

  @Test
  void arrivalSurvivesTheTransferAndCanReenterAfterLeaving() {
    scanEntities();
    loading.complete(mock(Chunk.class));
    exit.updatePortal();
    assertTrue(exit.hasInHold(entity));
    when(entity.getLocation()).thenReturn(exit.getCenter());
    nearby.add(entity);
    result.complete(true);
    exit.updatePortal();
    assertTrue(exit.hasInHold(entity));
    assertTrue(exit.queue.isEmpty());
    nearby.clear();
    exit.updatePortal();
    assertFalse(exit.hasInHold(entity));
    nearby.add(entity);
    exit.updatePortal();
    assertTrue(exit.queue.containsKey(entity));
  }

  @Test
  void aSpawnedEntityThatLeavesBeforeTheFirstScanIsReleased() {
    scanEntities();
    exit.pushToHold(entity);
    exit.updatePortal();
    assertFalse(exit.hasInHold(entity));
  }

  @Test
  void aVanishedEntityCannotFinishItsCountdownAtItsLastLocation() {
    scanEntities();
    nearby.add(entity);
    origin.updatePortal();
    nearby.clear();
    origin.updatePortal();
    assertFalse(origin.hasInHold(entity));
    scheduler.verify(() -> DimensionsScheduler.cancel(scheduled));
    assertEquals(List.of(false), outcomes);
    loading.complete(mock(Chunk.class));
    verify(entity, never()).teleportAsync(any(Location.class));
    assertEquals(List.of(false), outcomes);
  }

  @Test
  void aBorderThatShrinksWhileLoadingInvalidatesTheExitWithoutBreakingItsLink() {
    when(border.isInside(any())).thenReturn(false);
    loading.complete(mock(Chunk.class));
    verify(entity, never()).teleportAsync(any(Location.class));
    assertFalse(origin.hasInHold(entity));
    assertFalse(exit.hasInHold(entity));
    assertSame(exit, origin.getLinkedPortal());
    assertEquals(List.of(false), outcomes);
  }

  @Test
  void anAlreadyExcludedExitDoesNotStartASecondChunkLoad() {
    when(border.isInside(any())).thenReturn(false);
    cancelInitialAttempt();
    origin.handleEntity(entity);
    countdown.run();
    verify(world).getChunkAtAsync(any(Location.class));
    assertFalse(origin.hasInHold(entity));
    assertEquals(List.of(false), outcomes);
  }

  @Test
  void aBrokenExitReleasesTheUseWithoutStartingATeleport() {
    exit.brokenPortal = true;
    loading.complete(mock(Chunk.class));
    assertEquals(List.of(false), outcomes);
    verify(entity, never()).teleportAsync(any(Location.class));
    assertFalse(origin.hasInHold(entity));
  }

  @Test
  void closingTheEntranceOnLastUseDoesNotUndoAnAlreadyCompletedTrip() {
    cancelInitialAttempt();
    var uses = new ArrayList<Boolean>();
    var manager = Bukkit.getPluginManager();
    doAnswer(
            i -> {
              CustomPortalUseEvent event = i.getArgument(0);
              event.onTeleportResult(success -> origin.brokenPortal = success);
              event.onTeleportResult(outcomes::add);
              event.onUseResult(uses::add);
              return null;
            })
        .when(manager)
        .callEvent(any(CustomPortalUseEvent.class));
    origin.handleEntity(entity);
    countdown.run();
    loading.complete(mock(Chunk.class));
    assertTrue(uses.isEmpty());
    result.complete(true);
    assertTrue(origin.isBroken());
    assertEquals(List.of(false), outcomes);
    assertEquals(List.of(true), uses);
  }

  @Test
  void onlyUncancelledHandoffsCountAsUsesWithoutMovement() {
    cancelInitialAttempt();
    var uses = new ArrayList<Boolean>();
    var manager = Bukkit.getPluginManager();
    doAnswer(
            i -> {
              CustomPortalUseEvent event = i.getArgument(0);
              event.onUseResult(uses::add);
              event.onTeleportResult(outcomes::add);
              if (uses.size() == 1) event.setCancelled(true);
              if (uses.size() < 2) event.disableTeleport();
              return null;
            })
        .when(manager)
        .callEvent(any(CustomPortalUseEvent.class));
    for (int i = 0; i < 3; i++) {
      if (i == 2) origin.setTag("disableTP", true);
      origin.removeFromHold(entity);
      origin.handleEntity(entity);
      countdown.run();
    }
    assertEquals(List.of(true, false, true), uses);
    assertEquals(List.of(false, false, false), outcomes);
    verify(entity, never()).teleportAsync(any(Location.class));
  }

  @Test
  void externalUseKeepsItsImmediateCancellationSemantics() {
    var event = new CustomPortalUseEvent(origin, entity, exit);
    event.onUseResult(outcomes::add);
    event.setCancelled(true);
    event.onUseResult(outcomes::add);
    assertEquals(List.of(true, false), outcomes);
  }

  @Test
  void aFailureInOneObserverDoesNotStrandLaterReservations() {
    cancelInitialAttempt();
    var manager = Bukkit.getPluginManager();
    doAnswer(
            i -> {
              CustomPortalUseEvent event = i.getArgument(0);
              event.onTeleportResult(
                  ok -> {
                    throw new IllegalStateException("listener");
                  });
              event.onTeleportResult(outcomes::add);
              return null;
            })
        .when(manager)
        .callEvent(any(CustomPortalUseEvent.class));
    origin.handleEntity(entity);
    countdown.run();
    loading.complete(mock(Chunk.class));
    result.complete(true);
    assertEquals(List.of(true), outcomes);
  }

  @Test
  void aLateCancellationReleasesTheUseAndKeepsTheEntryHold() {
    cancelInitialAttempt();
    var manager = Bukkit.getPluginManager();
    doAnswer(
            i -> {
              CustomPortalUseEvent event = i.getArgument(0);
              event.onTeleportResult(outcomes::add);
              event.setCancelled(true);
              return null;
            })
        .when(manager)
        .callEvent(any(CustomPortalUseEvent.class));
    origin.handleEntity(entity);
    countdown.run();
    assertEquals(List.of(false), outcomes);
    assertTrue(origin.hasInHold(entity));
    verify(entity, never()).teleportAsync(any(Location.class));
  }

  @Test
  void cannotCloneAnEntityFromAnotherRegion() {
    bukkit.when(() -> Bukkit.isOwnedByCurrentRegion(entity)).thenReturn(false);
    when(entity.getType()).thenReturn(EntityType.COW);
    when(type.getEntityTransformation(EntityType.COW)).thenReturn(EntityType.PIG);
    loading.complete(mock(Chunk.class));
    verify(world, never()).spawnEntity(any(Location.class), any(EntityType.class));
    verify(entity, never()).remove();
    assertFalse(origin.hasInHold(entity));
    assertEquals(List.of(false), outcomes);
  }

  private Entity transformCow() {
    var replacement = mock(Entity.class);
    when(entity.getType()).thenReturn(EntityType.COW);
    when(type.getEntityTransformation(EntityType.COW)).thenReturn(EntityType.PIG);
    when(world.spawnEntity(any(Location.class), eq(EntityType.PIG))).thenReturn(replacement);
    when(replacement.isValid()).thenReturn(true);
    bukkit.when(() -> Bukkit.isOwnedByCurrentRegion(replacement)).thenReturn(true);
    scheduler
        .when(() -> DimensionsScheduler.runOnEntity(eq(replacement), any(), any()))
        .thenCallRealMethod();
    return replacement;
  }

  @Test
  void cancelledReplacementSpawnDoesNotRemoveTheSource() {
    var replacement = transformCow();
    when(replacement.isValid()).thenReturn(false);
    try (var utils = mockStatic(DimensionsUtils.class)) {
      loading.complete(mock(Chunk.class));
      utils.verify(() -> DimensionsUtils.cloneEntity(entity, replacement), never());
    }
    verify(entity, never()).remove();
    assertFalse(exit.hasInHold(replacement));
    assertFalse(origin.hasInHold(entity));
    assertEquals(List.of(false), outcomes);
  }

  @Test
  void leavingDuringTheSpawnDiscardsOnlyTheReplacement() {
    var replacement = transformCow();
    when(world.spawnEntity(any(Location.class), eq(EntityType.PIG)))
        .thenAnswer(
            call -> {
              origin.removeFromHold(entity);
              origin.handleEntity(entity);
              return replacement;
            });
    try (var utils = mockStatic(DimensionsUtils.class)) {
      loading.complete(mock(Chunk.class));
      utils.verify(() -> DimensionsUtils.cloneEntity(entity, replacement), never());
    }
    verify(replacement).remove();
    verify(entity, never()).remove();
    assertTrue(origin.hasInHold(entity));
    assertEquals(List.of(false), outcomes);
  }

  @Test
  void losingTheDestinationDuringCopyPreservesTheSource() {
    var replacement = transformCow();
    try (var utils = mockStatic(DimensionsUtils.class)) {
      utils
          .when(() -> DimensionsUtils.cloneEntity(entity, replacement))
          .thenAnswer(
              call -> {
                bukkit.when(() -> Bukkit.getWorld("world")).thenReturn(null);
                return null;
              });
      loading.complete(mock(Chunk.class));
    }
    verify(replacement).remove();
    verify(entity, never()).remove();
    assertFalse(exit.hasInHold(replacement));
    assertFalse(origin.hasInHold(entity));
    assertEquals(List.of(false), outcomes);
  }

  @Test
  void aBorderChangeDuringTransformationKeepsTheOriginalEntity() {
    var replacement = transformCow();
    try (var utils = mockStatic(DimensionsUtils.class)) {
      utils
          .when(() -> DimensionsUtils.cloneEntity(entity, replacement))
          .thenAnswer(
              call -> {
                when(border.isInside(any())).thenReturn(false);
                return null;
              });
      loading.complete(mock(Chunk.class));
    }
    verify(replacement).remove();
    verify(entity, never()).remove();
    assertFalse(exit.hasInHold(replacement));
    assertFalse(origin.hasInHold(entity));
    assertEquals(List.of(false), outcomes);
  }

  @Test
  void losingTheReplacementDuringCopyPreservesTheSource() {
    var replacement = transformCow();
    try (var utils = mockStatic(DimensionsUtils.class)) {
      utils
          .when(() -> DimensionsUtils.cloneEntity(entity, replacement))
          .thenAnswer(
              call -> {
                when(replacement.isValid()).thenReturn(false);
                return null;
              });
      loading.complete(mock(Chunk.class));
    }
    verify(entity, never()).remove();
    assertFalse(exit.hasInHold(replacement));
    assertEquals(List.of(false), outcomes);
  }

  @Test
  void failedSourceRemovalRollsBackTheReplacementAndHold() {
    var replacement = transformCow();
    doThrow(new IllegalStateException("in use")).when(entity).remove();
    try (var utils = mockStatic(DimensionsUtils.class)) {
      loading.complete(mock(Chunk.class));
      utils.verify(() -> DimensionsUtils.cloneEntity(entity, replacement));
    }
    verify(replacement).remove();
    assertFalse(exit.hasInHold(replacement));
    assertFalse(origin.hasInHold(entity));
    assertEquals(List.of(false), outcomes);
  }

  @Test
  void failedCopyClearsTheTemporaryEntityAndReportsOneFailure() {
    var replacement = transformCow();
    try (var utils = mockStatic(DimensionsUtils.class)) {
      utils
          .when(() -> DimensionsUtils.cloneEntity(entity, replacement))
          .thenThrow(new IllegalStateException("cannot clone"));
      loading.complete(mock(Chunk.class));
    }
    verify(replacement).remove();
    verify(entity, never()).remove();
    assertFalse(exit.hasInHold(replacement));
    assertEquals(List.of(false), outcomes);
  }

  @Test
  void aSuccessfulTransformationAlsoCommitsTheUse() {
    var replacement = transformCow();
    try (var utils = mockStatic(DimensionsUtils.class)) {
      loading.complete(mock(Chunk.class));
      utils.verify(() -> DimensionsUtils.cloneEntity(entity, replacement));
      verify(entity).remove();
      assertTrue(exit.hasInHold(replacement));
      assertFalse(origin.hasInHold(entity));
      assertEquals(List.of(true), outcomes);
    }
  }

  private void selectPoint(Location point, boolean cancel) {
    var manager = Bukkit.getPluginManager();
    cancelInitialAttempt();
    doAnswer(
            i -> {
              CustomPortalUseEvent event = i.getArgument(0);
              event.onTeleportResult(outcomes::add);
              event.setDestinationLocation(point, false);
              event.setCancelled(cancel);
              return null;
            })
        .when(manager)
        .callEvent(any(CustomPortalUseEvent.class));
    origin.handleEntity(entity);
    countdown.run();
  }

  private void directArrival(Location target, CompletePortal interior) {
    var manager = mock(CompletePortalManager.class);
    dimensions.when(Dimensions::getCompletePortalManager).thenReturn(manager);
    when(manager.getCompletePortal(target, false, false)).thenReturn(interior);
    when(world.getMaxHeight()).thenReturn(320);
    var feet = mock(Block.class);
    var floor = mock(Block.class);
    var solid = mock(Material.class);
    when(solid.isSolid()).thenReturn(true);
    when(floor.getType()).thenReturn(solid);
    when(feet.getType()).thenReturn(Material.AIR);
    when(feet.getRelative(BlockFace.UP)).thenReturn(feet);
    when(feet.getRelative(BlockFace.DOWN)).thenReturn(floor);
    when(world.getBlockAt(target)).thenReturn(feet);
    selectPoint(target, false);
  }

  @ParameterizedTest
  @ValueSource(booleans = {true, false})
  void directNonPlayerArrivalsNeedAHoldOnlyWhereEntityScansCanReleaseIt(boolean scans) {
    var target = new Location(world, 12.5, 65, 0.5);
    when(type.isEnableEntitiesTeleport()).thenReturn(scans);
    directArrival(target, exit);
    loading.complete(mock(Chunk.class));
    verify(entity).teleportAsync(target);
    result.complete(true);
    assertEquals(scans, exit.hasInHold(entity));
    assertEquals(List.of(true), outcomes);
  }

  @Test
  void aPointOverrideLoadsAndLandsAtTheSameSpotWithoutTouchingTheOriginalLink() {
    var target = new Location(world, 80.5, 59, -40.5);
    directArrival(target, null);
    verify(world).getChunkAtAsync(target);
    verify(world, never()).getBlockAt(any(Location.class));
    loading.complete(mock(Chunk.class));
    verify(entity).teleportAsync(target);
    result.complete(true);
    assertEquals(List.of(true), outcomes);
    assertEquals(exit, origin.getLinkedPortal());
    assertFalse(exit.hasInHold(entity));
  }

  @Test
  void aCancelledRedirectDoesNotLoadOrModifyItsDestination() {
    var target = new Location(world, 50, 71, 80);
    selectPoint(target, true);
    loading.complete(mock(Chunk.class));
    verify(world, never()).getChunkAtAsync(target);
    verify(world, never()).getBlockAt(any(Location.class));
    verify(entity, never()).teleportAsync(any(Location.class));
    assertEquals(List.of(false), outcomes);
    assertEquals(exit, origin.getLinkedPortal());
  }

  @Test
  void cancelledPreviewDoesNotClaimAnUnlinkedDestination() {
    var manager = mock(CompletePortalManager.class);
    dimensions.when(Dimensions::getCompletePortalManager).thenReturn(manager);
    when(manager.getNearestPortal(
            any(), eq(origin), anyDouble(), anyBoolean(), anyBoolean(), any()))
        .thenReturn(exit);
    when(type.getWorld()).thenReturn(world);
    origin.unlinkPortal();
    try (var settings = mockStatic(DimensionsSettings.class)) {
      settings
          .when(() -> DimensionsSettings.getWorldConfiguration(world))
          .thenReturn(new WorldConfiguration(-64, 320, 200));
      selectPoint(new Location(world, 50, 71, 80), true);
    }
    verify(manager)
        .getNearestPortal(any(), eq(origin), anyDouble(), anyBoolean(), anyBoolean(), any());
    assertNull(origin.getLinkedPortal());
    assertNull(exit.getLinkedPortal());
  }

  @Test
  void aCommandOnlyUseHoldsThisEntryWithoutPersistingOrCancellingOtherTrips() {
    cancelInitialAttempt();
    var manager = Bukkit.getPluginManager();
    doAnswer(
            i -> {
              CustomPortalUseEvent event = i.getArgument(0);
              event.onTeleportResult(outcomes::add);
              event.disableTeleport();
              return null;
            })
        .doNothing()
        .when(manager)
        .callEvent(any(CustomPortalUseEvent.class));
    origin.handleEntity(entity);
    countdown.run();
    assertEquals(List.of(false), outcomes);
    assertTrue(origin.hasInHold(entity));
    assertTrue(origin.getTags().isEmpty());
    origin.removeFromHold(entity);
    origin.handleEntity(entity);
    countdown.run();
    loading.complete(mock(Chunk.class));
    verify(entity).teleportAsync(any(Location.class));
  }

  @Test
  void olderAddonSuppressionTagsAreConsumedOnce() {
    cancelInitialAttempt();
    origin.setTag("disableTP", true);
    origin.handleEntity(entity);
    countdown.run();
    assertTrue(origin.getTags().isEmpty());
    assertTrue(origin.hasInHold(entity));
    assertEquals(List.of(false), outcomes);
  }

  @Test
  void immediateTravelDoesNotChangeThePlayerOrWaitForAnotherCountdown() {
    var player = mock(org.bukkit.entity.Player.class);
    when(type.getTeleportDelay()).thenReturn(Integer.MAX_VALUE);
    origin.handleEntityImmediately(player);
    scheduler.verify(
        () -> DimensionsScheduler.runEntityDelayed(eq(player), any(), any(), any(), eq(0L)));
    verify(player, never()).getGameMode();
    verify(player, never()).setGameMode(any());
    verify(player, never()).teleport(any(Location.class));
    var mob = mock(Entity.class);
    origin.handleEntity(mob);
    scheduler.verify(
        () ->
            DimensionsScheduler.runEntityDelayed(
                eq(mob), any(), any(), any(), eq(20L * Integer.MAX_VALUE)));
  }

  @Test
  void successfulResultIncludesAnExitResolvedAfterDispatch() {
    var point = new Location(world, 3, 65, 4);
    var finalPortal = portalAt(25);
    var manager = mock(CompletePortalManager.class);
    dimensions.when(Dimensions::getCompletePortalManager).thenReturn(manager);
    when(manager.getNearestPortal(
            eq(point), eq(origin), anyDouble(), anyBoolean(), anyBoolean(), any()))
        .thenReturn(finalPortal);
    when(type.canBuildExitPortal()).thenReturn(true);
    var reached = new ArrayList<CompletePortal>();
    var events = Bukkit.getPluginManager();
    doAnswer(
            i -> {
              CustomPortalUseEvent event = i.getArgument(0);
              event.setDestinationLocation(point, false);
              event.onTeleportResult(
                  success -> {
                    if (success) reached.add(event.getDestinationPortal());
                  });
              return null;
            })
        .when(events)
        .callEvent(any(CustomPortalUseEvent.class));
    origin.removeFromHold(entity);
    origin.handleEntityImmediately(entity);
    countdown.run();
    try (var settings = mockStatic(DimensionsSettings.class)) {
      settings
          .when(() -> DimensionsSettings.getWorldConfiguration(world))
          .thenReturn(new WorldConfiguration(-64, 320, 500));
      loading.complete(mock(Chunk.class));
      assertTrue(reached.isEmpty());
      result.complete(true);
    }
    assertEquals(List.of(finalPortal), reached);
    assertNull(finalPortal.getLinkedPortal());
    assertEquals(exit, origin.getLinkedPortal());
  }
}

package me.xxastaspastaxx.dimensions.completePortal;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.logging.Logger;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsScheduler;
import me.xxastaspastaxx.dimensions.DimensionsUtils;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.events.CustomPortalUseEvent;
import me.xxastaspastaxx.dimensions.listener.PortalListener;
import me.xxastaspastaxx.dimensions.settings.DimensionsSettings;
import me.xxastaspastaxx.dimensions.settings.WorldConfiguration;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.plugin.PluginManager;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

class PortalTravelWorldTest {
  private final Map<String, World> loaded = new HashMap<>();
  private final Map<World, CompletePortal> portals = new HashMap<>();
  private final Queue<Runnable> actors = new ArrayDeque<>();
  private final Queue<Runnable> regions = new ArrayDeque<>();
  private final CompletableFuture<Chunk> loading = new CompletableFuture<>();
  private final List<Boolean> uses = new ArrayList<>();
  private final List<Boolean> trips = new ArrayList<>();
  private final CustomPortal type = mock(CustomPortal.class);
  private final Player player = mock(Player.class);
  private final CompletePortal origin = portal("source");
  private final CompletePortal exit = portal("destination");
  private final CompletePortal fallback = portal("fallback");
  private final World previousFallback = DimensionsSettings.fallbackWorld;
  private MockedStatic<Bukkit> bukkit;
  private MockedStatic<Dimensions> dimensions;
  private MockedStatic<DimensionsSettings> settings;
  private MockedStatic<DimensionsScheduler> scheduler;
  private Consumer<CustomPortalUseEvent> onUse = event -> {};

  private CompletePortal portal(String name) {
    World world = mock(World.class, name + "-world");
    when(world.getName()).thenReturn(name);
    var border = mock(WorldBorder.class);
    when(world.getWorldBorder()).thenReturn(border);
    when(border.isInside(any())).thenReturn(true);
    when(world.getChunkAtAsync(any(Location.class))).thenReturn(loading);
    var geometry = new PortalGeometry(new Vector(0, 64, 0), new Vector(4, 69, 0));
    var portal = new CompletePortal(type, world, geometry);
    loaded.put(name, world);
    portals.put(world, portal);
    return portal;
  }

  @BeforeEach
  void setUp() {
    var plugin = mock(Dimensions.class);
    when(plugin.getLogger()).thenReturn(mock(Logger.class));
    var manager = mock(CompletePortalManager.class);
    when(manager.getNearestPortal(
            any(), eq(origin), anyDouble(), anyBoolean(), anyBoolean(), any()))
        .thenAnswer(call -> portals.get(call.<Location>getArgument(0).getWorld()));
    dimensions = mockStatic(Dimensions.class);
    dimensions.when(Dimensions::getInstance).thenReturn(plugin);
    dimensions.when(Dimensions::getCompletePortalManager).thenReturn(manager);
    settings = mockStatic(DimensionsSettings.class);
    settings.when(DimensionsSettings::getPrefix).thenReturn(Component.empty());
    settings
        .when(() -> DimensionsSettings.getWorldConfiguration(any(World.class)))
        .thenReturn(new WorldConfiguration(-64, 320, 1000));
    DimensionsSettings.fallbackWorld = fallback.getWorld();
    when(type.getWorld()).thenAnswer(call -> loaded.get("destination"));
    when(type.getTeleportDelay()).thenReturn(3);
    when(player.getLocation()).thenReturn(origin.getCenter());
    when(player.isValid()).thenReturn(true);
    when(player.teleportAsync(any(Location.class)))
        .thenReturn(CompletableFuture.completedFuture(true));

    bukkit = mockStatic(Bukkit.class);
    bukkit
        .when(() -> Bukkit.getWorld(anyString()))
        .thenAnswer(call -> loaded.get(call.<String>getArgument(0)));
    bukkit.when(() -> Bukkit.isOwnedByCurrentRegion(player)).thenReturn(true);
    bukkit.when(() -> Bukkit.isOwnedByCurrentRegion(any(Location.class))).thenReturn(true);
    var events = mock(PluginManager.class);
    bukkit.when(Bukkit::getPluginManager).thenReturn(events);
    doAnswer(
            call -> {
              CustomPortalUseEvent event = call.getArgument(0);
              event.onUseResult(uses::add);
              event.onTeleportResult(trips::add);
              onUse.accept(event);
              return null;
            })
        .when(events)
        .callEvent(any(CustomPortalUseEvent.class));

    scheduler = mockStatic(DimensionsScheduler.class);
    scheduler
        .when(
            () ->
                DimensionsScheduler.runEntityDelayed(
                    eq(player), eq(plugin), any(), any(), anyLong()))
        .thenAnswer(
            call -> {
              actors.add(call.getArgument(2));
              return mock(ScheduledTask.class);
            });
    scheduler
        .when(() -> DimensionsScheduler.run(eq(plugin), any(Location.class), any()))
        .thenAnswer(
            call -> {
              regions.add(call.getArgument(2));
              return mock(ScheduledTask.class);
            });
  }

  @AfterEach
  void close() {
    scheduler.close();
    bukkit.close();
    settings.close();
    dimensions.close();
    DimensionsSettings.fallbackWorld = previousFallback;
  }

  private void enter() {
    origin.handleEntity(player);
    actors.remove().run();
  }

  private void load() {
    loading.complete(mock(Chunk.class));
    while (!regions.isEmpty()) regions.remove().run();
  }

  private void failedAfterDispatch() {
    verify(player, never()).teleportAsync(any(Location.class));
    assertFalse(origin.hasInHold(player));
    assertFalse(exit.hasInHold(player));
    assertEquals(List.of(false), uses);
    assertEquals(List.of(false), trips);
  }

  @Test
  void preparingAnExitCannotPairWithTheFallbackWhenTheConfiguredWorldIsMissing() {
    loaded.remove("destination");
    assertNull(origin.getDestinationPortal(true, null, null));
    assertNull(origin.getLinkedPortal());
    assertNull(fallback.getLinkedPortal());
  }

  @Test
  void aValidExplicitWorldCanStillOverrideAMissingDefault() {
    loaded.remove("destination");
    assertSame(fallback, origin.getDestinationPortal(true, null, fallback.getWorld()));
    assertSame(fallback, origin.getLinkedPortal());
    assertSame(origin, fallback.getLinkedPortal());
  }

  @Test
  void preparingAnExitCannotUseAnExplicitRetiredWorld() {
    portal("destination");
    assertNull(origin.getDestinationPortal(true, null, exit.getWorld()));
    assertNull(origin.getLinkedPortal());
    assertNull(exit.getLinkedPortal());
  }

  @Test
  void aRetiredPortalFoundByTheSearchCannotBeLinkedToTheReplacementWorld() {
    var replacement = portal("destination");
    portals.put(replacement.getWorld(), exit);
    assertNull(origin.getDestinationPortal(true, null, null));
    assertNull(origin.getLinkedPortal());
    assertNull(exit.getLinkedPortal());
  }

  @Test
  void aSavedLinkToARetiredWorldIsPreservedButNotUsed() {
    PortalLinks.connect(origin, exit);
    portal("destination");
    assertNull(origin.getDestinationPortal(true, null, null));
    assertSame(exit, origin.getLinkedPortal());
    assertSame(origin, exit.getLinkedPortal());
  }

  @Test
  void aReturnTripRemembersTheWorldNameAfterTheLinkedFrameIsRemoved() {
    when(type.getWorld()).thenReturn(origin.getWorld());
    assertTrue(PortalLinks.connect(origin, exit));
    assertTrue(PortalLinks.disconnect(origin));
    loaded.remove("destination");
    assertNull(origin.getDestinationPortal(false, null, null));
    assertNull(fallback.getLinkedPortal());
    var replacement = portal("destination");
    assertSame(replacement, origin.getDestinationPortal(false, null, null));
    assertSame(origin, replacement.getLinkedPortal());
    assertNull(exit.getLinkedPortal());
  }

  @Test
  void anUnavailableExplicitPairStaysReservedUntilTheBorderReopens() {
    PortalLinks.connect(origin, exit);
    var border = exit.getWorld().getWorldBorder();
    when(border.isInside(any())).thenReturn(false);
    assertNull(origin.getDestinationPortal(true, null, null));
    assertSame(exit, origin.getLinkedPortal());
    assertSame(origin, exit.getLinkedPortal());
    when(border.isInside(any())).thenReturn(true);
    assertSame(exit, origin.getDestinationPortal(true, null, null));
  }

  @Test
  void preparingAnExitCannotCommitAPairOutsideTheCurrentBorder() {
    when(exit.getWorld().getWorldBorder().isInside(any())).thenReturn(false);
    when(exit.getWorld().getWorldBorder().getCenter()).thenReturn(exit.getCenter());
    assertNull(origin.getDestinationPortal(false, null, null));
    assertNull(origin.getLinkedPortal());
    assertNull(exit.getLinkedPortal());
  }

  @Test
  void theBorderCanMoveDuringTheFinalHandoffToThePlayer() {
    enter();
    bukkit.when(() -> Bukkit.isOwnedByCurrentRegion(player)).thenReturn(false);
    load();
    when(exit.getWorld().getWorldBorder().isInside(any())).thenReturn(false);
    bukkit.when(() -> Bukkit.isOwnedByCurrentRegion(player)).thenReturn(true);
    actors.remove().run();
    failedAfterDispatch();
    assertNull(origin.getLinkedPortal());
    assertNull(exit.getLinkedPortal());
  }

  @Test
  void aLostOverrideCannotSendThePlayerToTheDefaultWorld() {
    origin.setDestinationOverride("fallback", null);
    origin.handleEntity(player);
    loaded.remove("fallback");
    actors.remove().run();
    load();
    verify(player, never()).teleportAsync(any(Location.class));
    verify(player).sendMessage(any(Component.class));
    verify(exit.getWorld(), never()).getChunkAtAsync(any(Location.class));
    assertNull(origin.getLinkedPortal());
    assertFalse(origin.hasInHold(player));
    assertTrue(uses.isEmpty());
  }

  @Test
  void aMissingConfiguredWorldCannotSilentlySwitchToTheFallback() {
    origin.handleEntity(player);
    loaded.remove("destination");
    actors.remove().run();
    load();
    verify(player, never()).teleportAsync(any(Location.class));
    verify(player).sendMessage(any(Component.class));
    verify(fallback.getWorld(), never()).getChunkAtAsync(any(Location.class));
    assertFalse(origin.hasInHold(player));
    assertTrue(uses.isEmpty());
  }

  @Test
  void aLinkedWorldReplacedDuringTheCountdownCannotStartAUse() {
    PortalLinks.connect(origin, exit);
    origin.handleEntity(player);
    portal("destination");
    actors.remove().run();
    verify(player).sendMessage(any(Component.class));
    verify(exit.getWorld(), never()).getChunkAtAsync(any(Location.class));
    assertFalse(origin.hasInHold(player));
    assertTrue(uses.isEmpty());
  }

  @Test
  void unloadingAnExitDuringDispatchReleasesBothKindsOfReservation() {
    onUse = event -> loaded.remove("destination");
    enter();
    verify(exit.getWorld(), never()).getChunkAtAsync(any(Location.class));
    failedAfterDispatch();
  }

  @Test
  void anEmptyExitSearchCannotMoveToANewWorldDuringDispatch() {
    portals.remove(exit.getWorld());
    onUse = event -> portal("destination");
    enter();
    verify(exit.getWorld(), never()).getChunkAtAsync(any(Location.class));
    verify(loaded.get("destination"), never()).getChunkAtAsync(any(Location.class));
    failedAfterDispatch();
  }

  @Test
  void replacingTheWorldBeforeChunkCompletionDoesNotScheduleItsOldRegion() {
    enter();
    portal("destination");
    loading.complete(mock(Chunk.class));
    assertTrue(regions.isEmpty());
    assertNull(origin.getLinkedPortal());
    failedAfterDispatch();
  }

  @Test
  void staleRegionTaskCannotClaimTheOldExitAndANewUseCanRetry() {
    enter();
    loading.complete(mock(Chunk.class));
    var oldTask = regions.remove();
    var replacement = portal("destination");
    oldTask.run();
    failedAfterDispatch();
    assertNull(origin.getLinkedPortal());
    assertNull(exit.getLinkedPortal());

    enter();
    regions.remove().run();
    assertSame(replacement, origin.getLinkedPortal());
    assertTrue(replacement.hasInHold(player));
    assertEquals(List.of(false, true), uses);
    assertEquals(uses, trips);
  }

  @Test
  void anUnloadDuringTheHandoffToThePlayerPreventsTravel() {
    enter();
    bukkit.when(() -> Bukkit.isOwnedByCurrentRegion(player)).thenReturn(false);
    load();
    loaded.remove("destination");
    bukkit.when(() -> Bukkit.isOwnedByCurrentRegion(player)).thenReturn(true);
    actors.remove().run();
    failedAfterDispatch();
    assertNull(origin.getLinkedPortal());
  }

  @Test
  void removingThePlayerDuringTheCountdownCannotTriggerAUse() {
    origin.handleEntity(player);
    when(player.isValid()).thenReturn(false);
    actors.remove().run();
    verify(exit.getWorld(), never()).getChunkAtAsync(any(Location.class));
    assertFalse(origin.hasInHold(player));
    assertTrue(uses.isEmpty());
  }

  @Test
  void leavingDuringEventDispatchCannotRequestAnotherChunk() {
    var lateResults = new ArrayList<Boolean>();
    onUse =
        event -> {
          origin.removeFromHold(player);
          // Other plug-ins may still reserve the use later in the same dispatch.
          assertTrue(uses.isEmpty());
          event.onUseResult(lateResults::add);
        };
    enter();
    verify(exit.getWorld(), never()).getChunkAtAsync(any(Location.class));
    failedAfterDispatch();
    assertEquals(uses, lateResults);
  }

  @Test
  void leavingReleasesTheUseBeforeTheChunkLoadsAndAllowsASecondTrip() {
    enter();
    origin.removeFromHold(player);
    assertFalse(loading.isDone());
    failedAfterDispatch();

    enter();
    load();
    verify(player).teleportAsync(any(Location.class));
    assertEquals(List.of(false, true), uses);
    assertEquals(uses, trips);
    assertTrue(exit.hasInHold(player));
  }

  @Test
  void abandoningTheQueuedExitTaskDoesNotRequireTheRegionToRunAgain() {
    enter();
    loading.complete(mock(Chunk.class));
    var stale = regions.remove();
    origin.removeFromHold(player);
    failedAfterDispatch();
    stale.run();
    failedAfterDispatch();
  }

  @Test
  void destroyingAnEntranceReleasesPendingUsesBeforeTheWorldCanRespond() {
    enter();
    try (var ignored = mockStatic(DimensionsUtils.class)) {
      origin.destroy(null);
    }
    assertTrue(origin.isBroken());
    failedAfterDispatch();
    load();
    failedAfterDispatch();
  }

  @Test
  void leavingFromAnotherRegionReportsFailureOnceOnTheEntranceRegion() {
    enter();
    bukkit.when(() -> Bukkit.isOwnedByCurrentRegion(origin.getCenter())).thenReturn(false);
    origin.removeFromHold(player);
    assertTrue(uses.isEmpty());
    assertFalse(origin.hasInHold(player));
    regions.remove().run();
    failedAfterDispatch();
    load();
    failedAfterDispatch();
  }

  @Test
  void aCancelledPlayerHandoffCannotFinishTwiceOrTouchANewerCountdown() {
    enter();
    bukkit.when(() -> Bukkit.isOwnedByCurrentRegion(player)).thenReturn(false);
    load();
    var stale = actors.remove();
    bukkit.when(() -> Bukkit.isOwnedByCurrentRegion(player)).thenReturn(true);
    origin.removeFromHold(player);
    failedAfterDispatch();
    origin.handleEntity(player);
    stale.run();
    assertTrue(origin.hasInHold(player));
    verify(player, never()).teleportAsync(any(Location.class));
    assertEquals(List.of(false), uses);
    assertEquals(uses, trips);
  }

  @Test
  void anUnloadedPointOverrideCannotReadOrChangeTerrain() {
    onUse =
        event -> {
          event.setDestinationLocation(fallback.getCenter(), false);
          loaded.remove("fallback");
        };
    enter();
    load();
    verify(fallback.getWorld(), never()).getChunkAtAsync(any(Location.class));
    verify(fallback.getWorld(), never()).getBlockAt(any(Location.class));
    failedAfterDispatch();
  }

  @Test
  void aRejectedTransferDoesNotCreateAPersistentReturnLink() {
    when(player.teleportAsync(any(Location.class)))
        .thenReturn(CompletableFuture.completedFuture(false));
    enter();
    load();
    assertNull(origin.getLinkedPortal());
    assertNull(exit.getLinkedPortal());
    assertFalse(exit.hasInHold(player));
    assertEquals(List.of(false), uses);
    assertEquals(uses, trips);
  }

  @Test
  void aSuccessfulTransferPublishesThePairBeforeNotifyingListeners() {
    var travel = new CompletableFuture<Boolean>();
    when(player.teleportAsync(any(Location.class))).thenReturn(travel);
    var observed = new ArrayList<CompletePortal>();
    onUse = event -> event.onTeleportResult(success -> observed.add(origin.getLinkedPortal()));
    enter();
    load();
    assertTrue(exit.hasInHold(player));
    assertNull(origin.getLinkedPortal());
    assertNull(exit.getLinkedPortal());
    assertTrue(uses.isEmpty());

    // PlayerTeleportEvent can release the entry before the future completes.
    origin.removeFromHold(player);
    assertTrue(uses.isEmpty());
    assertTrue(exit.hasInHold(player));
    travel.complete(true);
    assertEquals(List.of(exit), observed);
    assertSame(origin, exit.getLinkedPortal());
    assertTrue(exit.hasInHold(player));
    assertEquals(List.of(true), uses);
    assertEquals(uses, trips);
  }

  @Test
  void lateSuccessDoesNotOverwriteAnotherPortalsNewPair() {
    var travel = new CompletableFuture<Boolean>();
    when(player.teleportAsync(any(Location.class))).thenReturn(travel);
    enter();
    load();
    assertTrue(PortalLinks.connect(exit, fallback));
    travel.complete(true);
    assertSame(fallback, exit.getLinkedPortal());
    assertSame(exit, fallback.getLinkedPortal());
    assertNull(origin.getLinkedPortal());
    assertEquals(List.of(true), uses);
    assertEquals(uses, trips);
  }

  @Test
  void lateSuccessCountsTheTripWithoutRetainingOrPlayingInARetiredExit() {
    var travel = new CompletableFuture<Boolean>();
    when(player.teleportAsync(any(Location.class))).thenReturn(travel);
    enter();
    load();
    portal("destination");
    travel.complete(true);
    assertFalse(exit.hasInHold(player));
    assertNull(origin.getLinkedPortal());
    assertEquals(List.of(true), uses);
    assertEquals(uses, trips);
    verify(exit.getWorld(), never())
        .playSound(any(Location.class), any(Sound.class), anyFloat(), anyFloat());
  }

  @Test
  void aDirectLandingInsideAnotherPortalDoesNotStartASecondTripOrClaimItsLink() {
    var target = directLanding();
    var observed = new ArrayList<CustomPortalUseEvent>();
    onUse = onUse.andThen(observed::add);
    var listener = new PortalListener(Dimensions.getInstance());
    var moved = new PlayerTeleportEvent(player, origin.getCenter(), target);
    when(player.teleportAsync(target))
        .thenAnswer(
            call -> {
              // Paper fires the movement event before completing the teleport future.
              listener.onPortalTeleport(moved);
              return CompletableFuture.completedFuture(true);
            });
    boolean effect = DimensionsSettings.enableNetherPortalEffect;
    try {
      DimensionsSettings.enableNetherPortalEffect = false;
      enter();
      load();
    } finally {
      DimensionsSettings.enableNetherPortalEffect = effect;
    }
    verify(player).teleportAsync(target);
    assertTrue(actors.isEmpty());
    assertTrue(fallback.hasInHold(player));
    assertFalse(origin.hasInHold(player));
    assertSame(exit, origin.getLinkedPortal());
    assertNull(fallback.getLinkedPortal());
    assertNull(observed.getFirst().getDestinationPortal());
    assertEquals(target, observed.getFirst().getDestinationOverride());
    assertEquals(List.of(true), uses);
    fallback.removeFromHold(player);
    fallback.handleEntity(player);
    assertEquals(1, actors.size());
  }

  @Test
  void aRejectedDirectTransferReleasesOnlyItsTemporaryHold() {
    var target = directLanding();
    var transfer = new CompletableFuture<Boolean>();
    when(player.teleportAsync(target)).thenReturn(transfer);
    enter();
    load();
    assertTrue(fallback.hasInHold(player));
    transfer.complete(false);
    assertFalse(fallback.hasInHold(player));
    assertFalse(origin.hasInHold(player));
    assertSame(exit, origin.getLinkedPortal());
    assertEquals(List.of(false), uses);
  }

  private Location directLanding() {
    PortalLinks.connect(origin, exit);
    World world = fallback.getWorld();
    var target = new Location(world, 2.5, 65, 0.5);
    assertTrue(fallback.isInsidePortal(target, false, false));
    var feet = mock(Block.class);
    var floor = mock(Block.class);
    var solid = mock(Material.class);
    when(solid.isSolid()).thenReturn(true);
    when(floor.getType()).thenReturn(solid);
    when(feet.getType()).thenReturn(Material.LIGHT);
    when(feet.getRelative(BlockFace.UP)).thenReturn(feet);
    when(feet.getRelative(BlockFace.DOWN)).thenReturn(floor);
    when(world.getMaxHeight()).thenReturn(320);
    when(world.getBlockAt(target)).thenReturn(feet);
    var manager = Dimensions.getCompletePortalManager();
    when(manager.getCompletePortal(target, false, false)).thenReturn(fallback);
    when(manager.getCompletePortal(origin.getCenter(), false, false)).thenReturn(origin);
    onUse = event -> event.setDestinationLocation(target, false);
    return target;
  }

  @Test
  void anExplicitListenerRedirectCanStillChooseALiveWorld() {
    onUse =
        event -> {
          loaded.remove("destination");
          event.setDestinationPortal(fallback, false);
        };
    enter();
    load();
    verify(exit.getWorld(), never()).getChunkAtAsync(any(Location.class));
    assertTrue(fallback.hasInHold(player));
    assertNull(origin.getLinkedPortal());
    assertEquals(List.of(true), uses);
    assertEquals(uses, trips);
  }

  @Test
  void anUnlinkedReturnTripStillUsesTheConfiguredFallback() {
    when(type.getWorld()).thenReturn(origin.getWorld());
    enter();
    load();
    assertTrue(fallback.hasInHold(player));
    assertSame(fallback, origin.getLinkedPortal());
    assertEquals(List.of(true), uses);
    assertEquals(uses, trips);
  }
}

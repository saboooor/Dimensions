package me.xxastaspastaxx.dimensions.addons.dimensionsportaltp;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.util.ArrayDeque;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Logger;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsScheduler;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortalManager;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalManager;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

class PortalTripTest {
  private final Dimensions plugin = mock(Dimensions.class);
  private final Player player = mock(Player.class);
  private final CommandSender console = mock(CommandSender.class);
  private final World world = mock(World.class);
  private final WorldBorder border = mock(WorldBorder.class);
  private final CompletePortalManager manager = mock(CompletePortalManager.class);
  private final CompletePortal portal = mock(CompletePortal.class);
  private final Location column = new Location(world, 41.5, 64, -5.5);
  private final CompletableFuture<Chunk> loading = new CompletableFuture<>();
  private final CompletableFuture<Boolean> travel = new CompletableFuture<>();
  private final ArrayDeque<Runnable> entityTasks = new ArrayDeque<>(),
      regionTasks = new ArrayDeque<>();
  private MockedStatic<Bukkit> bukkit;
  private MockedStatic<Dimensions> dimensions;
  private MockedStatic<DimensionsScheduler> scheduling;
  private MockedStatic<PortalLanding> landings;

  @BeforeEach
  void start() {
    bukkit = mockStatic(Bukkit.class);
    dimensions = mockStatic(Dimensions.class);
    scheduling = mockStatic(DimensionsScheduler.class);
    landings = mockStatic(PortalLanding.class);
    var types = mock(CustomPortalManager.class);
    var type = mock(CustomPortal.class);
    when(types.getCustomPortal("gate")).thenReturn(type);
    when(plugin.getLogger()).thenReturn(mock(Logger.class));
    dimensions.when(Dimensions::getCustomPortalManager).thenReturn(types);
    dimensions.when(Dimensions::getCompletePortalManager).thenReturn(manager);
    dimensions.when(Dimensions::getInstance).thenReturn(plugin);
    bukkit.when(() -> Bukkit.getPlayerExact("Alex")).thenReturn(player);
    when(player.isOnline()).thenReturn(true);
    when(portal.getWorld()).thenReturn(world);
    when(world.getName()).thenReturn("home");
    bukkit.when(() -> Bukkit.getWorld("home")).thenReturn(world);
    when(world.getWorldBorder()).thenReturn(border);
    when(border.isInside(any())).thenReturn(true);
    when(player.getWorld()).thenReturn(world);
    when(player.getLocation()).thenReturn(new Location(world, 0, 65, 0, 24, -11));
    when(player.teleportAsync(any(Location.class))).thenReturn(travel);
    when(manager.getNearestPortal(any(), eq(type))).thenReturn(portal);
    when(manager.isRegistered(portal)).thenReturn(true);
    landings.when(() -> PortalLanding.column(portal, 0)).thenReturn(column);
    landings.when(() -> PortalLanding.find(column, manager)).thenReturn(column.clone());
    when(world.getChunkAtAsync(any(Location.class), eq(false))).thenReturn(loading);
    scheduling
        .when(
            () ->
                DimensionsScheduler.runEntityDelayed(eq(player), eq(plugin), any(), any(), eq(1L)))
        .thenAnswer(
            i -> {
              entityTasks.add(i.getArgument(2));
              return mock(ScheduledTask.class);
            });
    scheduling
        .when(() -> DimensionsScheduler.run(eq(plugin), eq(column), any()))
        .thenAnswer(
            i -> {
              regionTasks.add(i.getArgument(2));
              return mock(ScheduledTask.class);
            });
    var command =
        new TpToClosestCommand(
            "tpToClosest", "", new String[0], "", "", true, new DimensionsPortalTp());
    command.execute(console, new String[] {"tpToClosest", "gate", "Alex"});
    verify(player, never()).getLocation();
    entityTasks.remove().run();
    verify(world).getChunkAtAsync(column, false);
    assertTrue(regionTasks.isEmpty());
    verify(player, never()).teleport(any(Location.class));
  }

  private void load() {
    loading.complete(mock(Chunk.class));
    assertTrue(entityTasks.isEmpty());
    regionTasks.remove().run();
    verify(player, never()).teleportAsync(any(Location.class));
  }

  @AfterEach
  void close() {
    landings.close();
    scheduling.close();
    dimensions.close();
    bukkit.close();
  }

  @Test
  void asynchronousTravelRunsOnThePlayerAndPreservesViewAngles() {
    load();
    entityTasks.remove().run();
    verify(player).teleportAsync(new Location(world, 41.5, 64, -5.5, 24, -11));
    travel.complete(true);
    verifyNoInteractions(console);
  }

  @Test
  void aWorldReplacedWhileLoadingNeverReceivesARegionTask() {
    bukkit.when(() -> Bukkit.getWorld("home")).thenReturn(mock(World.class));
    loading.complete(mock(Chunk.class));
    assertTrue(regionTasks.isEmpty());
    verify(console).sendMessage(contains("no longer available"));
    verify(player, never()).teleportAsync(any(Location.class));
  }

  @Test
  void anUnloadedWorldIsNotInspectedByAnOldRegionTask() {
    loading.complete(mock(Chunk.class));
    bukkit.when(() -> Bukkit.getWorld("home")).thenReturn(null);
    regionTasks.remove().run();
    landings.verify(() -> PortalLanding.find(any(), any()), never());
    verify(console).sendMessage(contains("no longer available"));
    assertTrue(entityTasks.isEmpty());
  }

  @Test
  void aWorldReplacementAfterInspectionStopsTheTransfer() {
    load();
    bukkit.when(() -> Bukkit.getWorld("home")).thenReturn(mock(World.class));
    entityTasks.remove().run();
    verify(player, never()).teleportAsync(any(Location.class));
    verify(console).sendMessage(contains("no longer available"));
  }

  @Test
  void aShrinkingBorderCanInvalidateThePreviouslyClearLanding() {
    load();
    when(border.isInside(any())).thenReturn(false);
    entityTasks.remove().run();
    verify(player, never()).teleportAsync(any(Location.class));
    verify(console).sendMessage(contains("world border"));
  }

  @Test
  void aRemovedPortalAbortsBeforeReadingBlocks() {
    when(manager.isRegistered(portal)).thenReturn(false);
    loading.complete(mock(Chunk.class));
    assertTrue(regionTasks.isEmpty());
    landings.verify(() -> PortalLanding.find(any(), any()), never());
    verify(console).sendMessage(contains("no longer available"));
    assertTrue(entityTasks.isEmpty());
  }

  @Test
  void changedWorldPreventsALateTeleport() {
    load();
    when(player.getWorld()).thenReturn(mock(World.class));
    entityTasks.remove().run();
    verify(player, never()).teleportAsync(any(Location.class));
    verify(console).sendMessage(contains("changed worlds"));
  }

  @Test
  void anUnavailableLandingCannotForceAnUnsafeTeleport() {
    landings.when(() -> PortalLanding.find(column, manager)).thenReturn(null);
    load();
    verify(console).sendMessage(contains("clear landing"));
    assertTrue(entityTasks.isEmpty());
  }

  @Test
  void failedChunkLoadsAreReported() {
    loading.completeExceptionally(new IllegalStateException("chunk"));
    verify(console).sendMessage(contains("Teleport failed"));
    assertTrue(entityTasks.isEmpty());
  }

  @Test
  void offlineTargetCannotBeMovedByADelayedChunk() {
    load();
    when(player.isOnline()).thenReturn(false);
    entityTasks.remove().run();
    verify(player, never()).teleportAsync(any(Location.class));
    verify(console).sendMessage(contains("no longer online"));
  }

  @Test
  void anExcludedColumnIsSkippedWithoutLoadingItsChunk() {
    var outside = column.clone().add(0, 0, 10);
    var inside = column.clone().add(0, 0, 3);
    landings.when(() -> PortalLanding.column(portal, 1)).thenReturn(outside);
    landings.when(() -> PortalLanding.column(portal, 2)).thenReturn(inside);
    when(border.isInside(outside)).thenReturn(false);
    when(world.getChunkAtAsync(inside, false)).thenReturn(CompletableFuture.completedFuture(null));
    loading.complete(null);
    verify(world, never()).getChunkAtAsync(outside, false);
    verify(world).getChunkAtAsync(inside, false);
    verify(console).sendMessage(contains("clear landing"));
  }

  @Test
  void anUngeneratedFirstChoiceFallsBackWithoutGeneratingNewTerrain() {
    var otherSide = column.clone().add(0, 0, 10);
    landings.when(() -> PortalLanding.column(portal, 1)).thenReturn(otherSide);
    when(world.getChunkAtAsync(otherSide, false))
        .thenReturn(CompletableFuture.completedFuture(null));
    loading.complete(null);
    verify(world).getChunkAtAsync(otherSide, false);
    verify(world, never()).getChunkAtAsync(any(Location.class), eq(true));
    verify(console).sendMessage(contains("clear landing"));
  }

  @Test
  void cancellationIsReportedToTheCaller() {
    load();
    entityTasks.remove().run();
    travel.complete(false);
    verify(console).sendMessage(contains("cancelled"));
  }
}

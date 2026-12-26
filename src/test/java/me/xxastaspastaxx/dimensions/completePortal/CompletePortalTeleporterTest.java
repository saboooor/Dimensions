package me.xxastaspastaxx.dimensions.completePortal;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyFloat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Logger;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsScheduler;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.PluginManager;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

class CompletePortalTeleporterTest {
  private final World world = mock(World.class);
  private final Entity entity = mock(Entity.class);
  private final CustomPortal type = mock(CustomPortal.class);
  private final CompletePortal origin = portalAt(0);
  private final CompletePortal exit = portalAt(10);
  private final CompletableFuture<Chunk> loading = new CompletableFuture<>();
  private final CompletableFuture<Boolean> result = new CompletableFuture<>();

  private MockedStatic<Bukkit> bukkit;
  private MockedStatic<Dimensions> dimensions;
  private MockedStatic<DimensionsScheduler> scheduler;
  private Runnable countdown;

  private CompletePortal portalAt(int x) {
    return new CompletePortal(
        type, world, new PortalGeometry(new Vector(x, 64, 0), new Vector(x + 4, 69, 0)));
  }

  @BeforeEach
  void setUp() {
    bukkit = mockStatic(Bukkit.class);
    dimensions = mockStatic(Dimensions.class);
    scheduler = mockStatic(DimensionsScheduler.class);
    Dimensions plugin = mock(Dimensions.class);
    when(plugin.getLogger()).thenReturn(mock(Logger.class));
    dimensions.when(Dimensions::getInstance).thenReturn(plugin);
    bukkit.when(Bukkit::getPluginManager).thenReturn(mock(PluginManager.class));
    bukkit.when(() -> Bukkit.isOwnedByCurrentRegion(entity)).thenReturn(true);
    scheduler
        .when(
            () ->
                DimensionsScheduler.runEntityDelayed(
                    eq(entity), eq(plugin), any(), any(), anyLong()))
        .thenAnswer(
            invocation -> {
              countdown = invocation.getArgument(2);
              return mock(ScheduledTask.class);
            });
    scheduler
        .when(() -> DimensionsScheduler.run(eq(plugin), any(Location.class), any()))
        .thenAnswer(
            invocation -> {
              invocation.<Runnable>getArgument(2).run();
              return mock(ScheduledTask.class);
            });
    when(entity.getLocation()).thenReturn(origin.getCenter());
    when(entity.isValid()).thenReturn(true);
    when(entity.teleportAsync(any(Location.class))).thenReturn(result);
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

  @Test
  void failedChunkLoadReleasesTheQueue() {
    loading.completeExceptionally(new IllegalStateException("chunk unavailable"));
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
  }

  @Test
  void rejectedTeleportReleasesBothPortalsWithoutSound() {
    loading.complete(mock(Chunk.class));
    assertTrue(exit.hasInHold(entity));
    result.complete(false);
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
    assertFalse(origin.hasInHold(entity));
    assertTrue(exit.hasInHold(entity));
  }

  @Test
  void successfulTeleportKeepsOnlyTheArrivalHold() {
    loading.complete(mock(Chunk.class));
    result.complete(true);
    assertFalse(origin.hasInHold(entity));
    assertTrue(exit.hasInHold(entity));
    verify(world).playSound(any(Location.class), any(Sound.class), anyFloat(), anyFloat());
  }
}

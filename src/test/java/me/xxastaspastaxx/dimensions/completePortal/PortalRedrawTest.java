package me.xxastaspastaxx.dimensions.completePortal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyFloat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.util.ArrayList;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsScheduler;
import me.xxastaspastaxx.dimensions.DimensionsUtils;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.settings.DimensionsSettings;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

class PortalRedrawTest {
  private final World world = mock(World.class);
  private final Player viewer = mock(Player.class);
  private final CustomPortal type = mock(CustomPortal.class);
  private final CompletePortal portal =
      new CompletePortal(
          type, world, new PortalGeometry(new Vector(0, 64, 0), new Vector(4, 69, 0)));
  private final PortalEntity first = mock(PortalEntity.class);
  private final PortalEntity second = mock(PortalEntity.class);
  private final ArrayList<Runnable> redraws = new ArrayList<>();
  private MockedStatic<Bukkit> bukkit;
  private MockedStatic<Dimensions> dimensions;
  private MockedStatic<DimensionsUtils> utils;
  private MockedStatic<DimensionsScheduler> scheduler;

  @BeforeEach
  void setUp() {
    bukkit = mockStatic(Bukkit.class);
    dimensions = mockStatic(Dimensions.class);
    utils = mockStatic(DimensionsUtils.class);
    scheduler = mockStatic(DimensionsScheduler.class);
    bukkit.when(() -> Bukkit.isOwnedByCurrentRegion(any(Location.class))).thenReturn(true);
    scheduler
        .when(
            () ->
                DimensionsScheduler.runDelayed(
                    isNull(), any(Location.class), any(Runnable.class), anyLong()))
        .thenAnswer(
            call -> {
              redraws.add(call.getArgument(2));
              return mock(ScheduledTask.class);
            });
    when(viewer.isOnline()).thenReturn(true);
    when(viewer.getWorld()).thenReturn(world);
    when(world.isChunkLoaded(0, 0)).thenReturn(true);
    when(type.getInsideBlockData(false)).thenReturn(mock(BlockData.class));
    when(first.getLocation()).thenReturn(portal.getCenter());
    when(second.getLocation()).thenReturn(portal.getCenter());
    portal.getPortalEntities().add(first);
    portal.getPortalEntities().add(second);
  }

  @AfterEach
  void close() {
    DimensionsAddon.resetOptions();
    scheduler.close();
    utils.close();
    dimensions.close();
    bukkit.close();
  }

  @Test
  void anExplicitOptOutDoesNotScheduleEmptyEntityScans() {
    boolean original = DimensionsSettings.enableEntitiesTeleport;
    try {
      DimensionsSettings.enableEntitiesTeleport = true;
      when(type.isEnableEntitiesTeleport()).thenReturn(false);
      portal.fill(null);
      scheduler.verify(
          () ->
              DimensionsScheduler.runAtFixedRate(
                  isNull(),
                  any(Location.class),
                  any(Runnable.class),
                  eq(1L),
                  eq(DimensionsSettings.updateEveryTick)),
          never());
    } finally {
      DimensionsSettings.enableEntitiesTeleport = original;
    }
  }

  @Test
  void refillingWithAChangedEntityRuleRetiresThePreviousScan() {
    var scan = mock(ScheduledTask.class);
    scheduler
        .when(
            () ->
                DimensionsScheduler.runAtFixedRate(
                    isNull(),
                    any(Location.class),
                    any(Runnable.class),
                    eq(1L),
                    eq(DimensionsSettings.updateEveryTick)))
        .thenReturn(scan);
    when(type.isEnableEntitiesTeleport()).thenReturn(true);
    portal.fill(null);
    when(type.isEnableEntitiesTeleport()).thenReturn(false);
    portal.fill(null);
    scheduler.verify(() -> DimensionsScheduler.cancel(scan));
    scheduler.verify(
        () ->
            DimensionsScheduler.runAtFixedRate(
                isNull(),
                any(Location.class),
                any(Runnable.class),
                eq(1L),
                eq(DimensionsSettings.updateEveryTick)));
  }

  private ScheduledTask captureRepeatingTask(long period) {
    var task = mock(ScheduledTask.class);
    scheduler
        .when(
            () ->
                DimensionsScheduler.runAtFixedRate(
                    isNull(), any(Location.class), any(Runnable.class), eq(period), eq(period)))
        .thenAnswer(
            call -> {
              redraws.add(call.getArgument(2));
              return task;
            });
    return task;
  }

  @Test
  void silentAmbientOverridesSkipTheTaskAndRefillingRestoresTheTypeSound() {
    DimensionsAddon.setOption(type, "ambientSound", "example:portal.hum");
    DimensionsAddon.setOption(portal, "ambientSound", " None ");
    captureRepeatingTask(80);
    portal.fill(null);
    assertEquals(0, redraws.size());
    DimensionsAddon.setOption(portal, "ambientSound", "bad key");
    portal.fill(null);
    assertEquals(0, redraws.size());
    DimensionsAddon.setOption(portal, "ambientSound", null);
    DimensionsAddon.setOption(portal, "ambientSoundFrequency", 15L);
    captureRepeatingTask(15);
    portal.fill(null);
    assertEquals(1, redraws.size());
    redraws.getFirst().run();
    redraws.getFirst().run();
    verify(world, times(2))
        .playSound(eq(portal.getCenter()), eq("example:portal.hum"), eq(1f), anyFloat());
  }

  @Test
  void retiringAnEntranceStopsEffectsBeforeTheRegionCanTearItDown() {
    when(type.canSpawnEntities()).thenReturn(true);
    when(type.getSpawnDelay()).thenReturn(30);
    when(type.isEnableParticles()).thenReturn(true);
    captureRepeatingTask(30);
    captureRepeatingTask(80);
    captureRepeatingTask(20);
    portal.fill(null);
    assertEquals(3, redraws.size());
    PortalLinks.retire(portal);
    redraws.forEach(Runnable::run);
    verify(type, never()).getNextSpawn();
    verify(first, never()).emitParticles(any());
    utils.verifyNoInteractions();
  }

  @Test
  void refillingWithoutSpawnsOrAnInteriorRetiresBothTasks() {
    when(type.canSpawnEntities()).thenReturn(true);
    when(type.getSpawnDelay()).thenReturn(30);
    when(type.isEnableParticles()).thenReturn(true);
    var spawns = captureRepeatingTask(30);
    var particles = captureRepeatingTask(20);
    portal.fill(null);
    when(type.canSpawnEntities()).thenReturn(false);
    portal.setTag("hidePortalInside", true);
    portal.fill(null);
    scheduler.verify(() -> DimensionsScheduler.cancel(spawns));
    scheduler.verify(() -> DimensionsScheduler.cancel(particles));
    assertEquals(2, redraws.size());
  }

  @Test
  void cancelledEntitySpawnsDoNotReserveAnArrival() {
    when(type.canSpawnEntities()).thenReturn(true);
    when(type.getSpawnDelay()).thenReturn(30);
    when(type.getNextSpawn()).thenReturn(EntityType.COW);
    when(type.isEnableEntitiesTeleport()).thenReturn(true);
    var cancelled = mock(Entity.class);
    var spawned = mock(Entity.class);
    when(spawned.isValid()).thenReturn(true);
    when(world.spawnEntity(any(Location.class), eq(EntityType.COW))).thenReturn(cancelled, spawned);
    captureRepeatingTask(30);
    portal.fill(null);
    redraws.getFirst().run();
    assertEquals(0, portal.hold.size());
    redraws.getFirst().run();
    assertEquals(java.util.Set.of(spawned), portal.hold.keySet());
  }

  @Test
  void aCustomPackAndAHiddenViewSuppressDefaultParticlesIndependently() {
    when(type.isEnableParticles()).thenReturn(true);
    captureRepeatingTask(20);
    portal.fill(null);
    assertEquals(1, redraws.size());
    portal.setCustomParticlesActive(true);
    assertEquals(0, portal.getTags().size());
    redraws.getFirst().run();
    portal.setTag("hidePortalParticles", true);
    portal.setCustomParticlesActive(false);
    redraws.getFirst().run();
    portal.setCustomParticlesActive(true);
    portal.setTag("hidePortalParticles", null);
    redraws.getFirst().run();
    verify(first, never()).emitParticles(any());
    portal.setCustomParticlesActive(false);
    redraws.getFirst().run();
    verify(first).emitParticles(type.getParticlesColor());
  }

  @Test
  void duplicateChunkNotificationsShareOneRedrawForAllBlocks() {
    portal.fill(viewer);
    portal.fill(viewer);
    assertEquals(1, redraws.size());
    redraws.getFirst().run();
    verify(first).summon(viewer);
    verify(second).summon(viewer);
    portal.fill(viewer);
    assertEquals(2, redraws.size());
  }

  @Test
  void destroyedPortalCannotBeRedrawnEvenByLateCallbacks() {
    portal.fill(viewer);
    portal.destroy(null);
    redraws.getFirst().run();
    portal.fill(viewer);
    assertEquals(1, redraws.size());
    verify(first, never()).summon(viewer);
  }

  @Test
  void hidingOneViewDoesNotBroadcastBreakEffects() {
    portal.destroy(viewer);
    verify(first).destroy(viewer);
    verify(second).destroy(viewer);
    verify(first, never()).destroyBroadcast();
    verify(second, never()).destroyBroadcast();
    utils.verifyNoInteractions();
    verify(type, never()).getBreakSound();
    verify(world, never()).spawnParticle(any(), any(Location.class), eq(10), any(BlockData.class));

    portal.destroy(null);
    verify(first).destroyBroadcast();
    verify(second).destroyBroadcast();
    verify(type).getBreakSound();
    verify(world, times(2)).spawnParticle(any(), any(Location.class), eq(10), any(BlockData.class));
  }

  @Test
  void destructionRespectsTheEntranceSoundBeforeTheTypeDefault() {
    DimensionsAddon.setOption(type, "breakSound", "example:type");
    DimensionsAddon.setOption(portal, "breakSound", "example:entrance");
    portal.destroy(null);
    utils.verify(
        () ->
            DimensionsUtils.playPortalSound(portal.getCenter(), "example:entrance", null, 1f, 8f));
  }

  @Test
  void onlyGlobalTeardownCancelsTravelAndDropsHolds() {
    var countdown = mock(ScheduledTask.class);
    var traveller = mock(Player.class);
    portal.pushToHold(viewer);
    when(type.getWorld()).thenReturn(world);
    scheduler
        .when(
            () ->
                DimensionsScheduler.runEntityDelayed(
                    eq(traveller), isNull(), any(), any(), anyLong()))
        .thenReturn(countdown);
    portal.handleEntity(traveller);
    portal.destroy(viewer);
    assertEquals(1, portal.hold.size());
    assertEquals(1, portal.queue.size());
    portal.destroy(null);
    assertEquals(0, portal.hold.size());
    assertEquals(0, portal.queue.size());
    scheduler.verify(() -> DimensionsScheduler.cancel(countdown));
  }

  @Test
  void hiddenOrDisconnectedViewersReceiveNoLatePackets() {
    portal.fill(viewer);
    portal.setTag("hidePortalInside", true);
    redraws.getFirst().run();
    portal.setTag("hidePortalInside", null);
    portal.fill(viewer);
    when(viewer.getWorld()).thenReturn(mock(World.class));
    redraws.get(1).run();
    when(viewer.getWorld()).thenReturn(world);
    portal.fill(viewer);
    when(viewer.isOnline()).thenReturn(false);
    redraws.get(2).run();
    verify(first, never()).summon(viewer);
  }

  @Test
  void cancellingOneViewerAndUnloadingTheChunkPreventRedraws() {
    portal.fill(viewer);
    portal.destroy(viewer);
    redraws.getFirst().run();
    portal.fill(viewer);
    when(world.isChunkLoaded(0, 0)).thenReturn(false);
    redraws.get(1).run();
    verify(first, never()).summon(viewer);
  }
}

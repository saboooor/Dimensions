package me.xxastaspastaxx.dimensions.addons.particles;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Logger;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsScheduler;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.completePortal.PortalEntity;
import me.xxastaspastaxx.dimensions.completePortal.PortalGeometry;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

class ParticlePlaybackTest {
  private final List<Runnable> background = new ArrayList<>();
  private final List<Runnable> region = new ArrayList<>();
  private final World world = mock(World.class);
  private final CompletePortal portal = mock(CompletePortal.class);
  private final Dimensions plugin = mock(Dimensions.class);
  private final Logger logger = mock(Logger.class);
  private final Location center = new Location(world, 3, 64, -9);
  private final Location tile = new Location(world, 2, 64, -9);
  private MockedStatic<Dimensions> dimensions;
  private MockedStatic<DimensionsScheduler> scheduler;

  @BeforeEach
  void setup() {
    dimensions = mockStatic(Dimensions.class);
    dimensions.when(Dimensions::getInstance).thenReturn(plugin);
    when(plugin.getLogger()).thenReturn(logger);
    scheduler = mockStatic(DimensionsScheduler.class);
    scheduler
        .when(() -> DimensionsScheduler.runAsync(same(plugin), any()))
        .thenAnswer(
            i -> {
              background.add(i.getArgument(1));
              return null;
            });
    scheduler
        .when(() -> DimensionsScheduler.run(same(plugin), eq(center), any()))
        .thenAnswer(
            i -> {
              region.add(i.getArgument(2));
              return null;
            });
    when(portal.isActive()).thenReturn(true);
    when(portal.getCenter()).thenReturn(center);
    var geometry = mock(PortalGeometry.class);
    when(geometry.getPortalWidth()).thenReturn((byte) 4);
    when(geometry.getPortalHeight()).thenReturn((byte) 5);
    when(portal.getPortalGeometry()).thenReturn(geometry);
    var entity = mock(PortalEntity.class);
    when(entity.getLocation()).thenReturn(tile);
    when(portal.getPortalEntities())
        .thenReturn(new ArrayList<>(java.util.Collections.nCopies(100, entity)));
  }

  @AfterEach
  void cleanup() {
    scheduler.close();
    dimensions.close();
    ParticlePack.unloadAll();
  }

  private ParticlePack sample(String name) throws Exception {
    var yaml = new YamlConfiguration();
    yaml.load(new File("../../bundle/addons/Particles/" + name + ".yml"));
    return new ParticlePack(name, yaml);
  }

  @Test
  void localPointsTurnWithTheFrameAndWorldCommandsKeepAbsoluteCoordinates() {
    var config = new YamlConfiguration();
    config.set(
        "portal.play",
        List.of("playLocal FLAME portalWidth/2 3 0.5 1 0.1 0.2 0.3", "play CRIT 1 2 3 1 0 0 0"));
    var pack = new ParticlePack("local", config);
    var geometry = portal.getPortalGeometry();

    pack.playOnce(portal, () -> true);
    verify(world).spawnParticle(Particle.FLAME, 5d, 67d, -8.5, 1, 0.1, 0.2, 0.3, null);
    when(geometry.iszAxis()).thenReturn(true);
    pack.playOnce(portal, () -> true);
    verify(world).spawnParticle(Particle.FLAME, 2.5, 67d, -7d, 1, 0.1, 0.2, 0.3, null);
    when(geometry.getPortalHeight()).thenReturn((byte) 0);
    when(geometry.iszAxis()).thenReturn(false);
    pack.playOnce(portal, () -> true);
    verify(world).spawnParticle(Particle.FLAME, 5d, 64.5, -12d, 1, 0.1, 0.2, 0.3, null);
    verify(world, times(3)).spawnParticle(Particle.CRIT, 1d, 2d, 3d, 1, 0d, 0d, 0d, null);
    verifyNoMoreInteractions(world);
  }

  @Test
  void localTilePointsUseTheLocationAndOrientationCapturedOnTheRegion() {
    var config = new YamlConfiguration();
    config.set(
        "tile.play",
        List.of("playLocal\tDUST 1 -0.5 0.25 1 0 0 0 DustOptions(Color(17,31,75),1.5)"));
    var pack = new ParticlePack("tiles", config);
    var geometry = portal.getPortalGeometry();
    when(geometry.iszAxis()).thenReturn(true);
    pack.begin(portal);
    when(geometry.iszAxis()).thenReturn(false);
    tile.setZ(777);
    background.removeFirst().run();
    verifyNoInteractions(world);
    region.removeFirst().run();
    verify(world, times(100))
        .spawnParticle(
            eq(Particle.DUST),
            eq(1.75),
            eq(63.5),
            eq(-8d),
            eq(1),
            eq(0d),
            eq(0d),
            eq(0d),
            any(Particle.DustOptions.class));
  }

  @Test
  void preparesOneSnapshotForAllTilesAndOnlyDrawsCompleteFramesOnTheRegion() throws Exception {
    var pack = sample("default");
    pack.begin(portal);
    pack.begin(portal);
    assertEquals(1, background.size());
    tile.setX(99);
    background.removeFirst().run();
    verifyNoInteractions(world);
    assertEquals(1, region.size());
    region.removeFirst().run();
    verify(world, times(100))
        .spawnParticle(
            eq(Particle.DUST),
            eq(2.5),
            eq(64.5),
            eq(-8.5),
            eq(3),
            eq(0.5),
            eq(0.5),
            eq(0.5),
            any(Particle.DustOptions.class));
    pack.begin(portal);
    assertTrue(background.isEmpty());
    verify(world, times(200))
        .spawnParticle(
            eq(Particle.DUST),
            eq(2.5),
            eq(64.5),
            eq(-8.5),
            eq(3),
            eq(0.5),
            eq(0.5),
            eq(0.5),
            any(Particle.DustOptions.class));
  }

  @Test
  void removalAndReignitionRejectOldWorkersAndRegionCallbacks() throws Exception {
    var pack = sample("timer1");
    pack.begin(portal);
    pack.remove(portal);
    pack.begin(portal);
    background.removeFirst().run();
    assertTrue(region.isEmpty());
    background.removeFirst().run();
    pack.remove(portal);
    region.removeFirst().run();
    verifyNoInteractions(world);
  }

  @Test
  void firstCallPlaysTheWholeSpiralWithoutWaitingForAnotherTick() throws Exception {
    var pack = sample("spiral");
    pack.begin(portal);
    background.removeFirst().run();
    region.removeFirst().run();
    verify(world, times(80))
        .spawnParticle(
            eq(Particle.DUST),
            anyDouble(),
            anyDouble(),
            anyDouble(),
            eq(3),
            eq(0d),
            eq(0d),
            eq(0d),
            any(Particle.DustOptions.class));
    verifyNoInteractions(logger);
    verify(portal, never()).getPortalEntities();
  }

  @Test
  void malformedLinesWarnOnlyOnceAndKeepTheRestOfThePack() {
    var yaml = new YamlConfiguration();
    yaml.set(
        "portal.play",
        List.of("play UNKNOWN", "play FLAME bad", "play CRIT locX locY locZ 1 0 0 0"));
    var pack = new ParticlePack("mixed", yaml);
    pack.begin(portal);
    background.removeFirst().run();
    region.removeFirst().run();
    verify(logger).warning(contains("mixed"));
    verify(world).spawnParticle(Particle.CRIT, 3d, 64d, -9d, 1, 0d, 0d, 0d, null);
  }

  @Test
  void extraCommandsCannotPublishAPartialFrame() throws Exception {
    var pack = sample("timer3");
    pack.begin(portal);
    pack.run("portal", portal, tile);
    pack.begin(portal);
    verifyNoInteractions(world);
    background.removeFirst().run();
    region.removeFirst().run();
    verify(world).spawnParticle(Particle.LARGE_SMOKE, 3d, 64d, -9d, 20, 0d, 1d, 0d, null);
    verify(world).spawnParticle(Particle.LARGE_SMOKE, 2d, 64d, -9d, 20, 0d, 1d, 0d, null);
  }

  @Test
  void countdownBurstsPlayOnTheCurrentTickWithoutCachingARepeatingFrame() throws Exception {
    var pack = sample("timer1");
    pack.playOnce(portal, () -> false);
    verifyNoInteractions(world);
    pack.playOnce(portal, () -> true);
    verify(world).spawnParticle(Particle.CRIT, 3d, 64d, -9d, 100, 0.5, 0.5, 0.5, null);
    assertTrue(background.isEmpty());
    pack.begin(portal);
    assertEquals(1, background.size());
    pack.playOnce(portal, () -> true);
    verify(world, times(2)).spawnParticle(Particle.CRIT, 3d, 64d, -9d, 100, 0.5, 0.5, 0.5, null);
    background.removeFirst().run();
    region.removeFirst().run();
    verify(world, times(3)).spawnParticle(Particle.CRIT, 3d, 64d, -9d, 100, 0.5, 0.5, 0.5, null);
  }

  @Test
  void aComplexCountdownEffectIsDiscardedOnExpiryAtEitherQueue() throws Exception {
    var pack = sample("spiral");
    var active = new AtomicBoolean(true);
    pack.playOnce(portal, active::get);
    active.set(false);
    background.removeFirst().run();
    assertTrue(region.isEmpty());
    active.set(true);
    pack.playOnce(portal, active::get);
    background.removeFirst().run();
    active.set(false);
    region.removeFirst().run();
    verifyNoInteractions(world);
  }

  @Test
  void schedulerRejectionDoesNotPermanentlyFreezeThePack() throws Exception {
    var pack = sample("timer2");
    scheduler
        .when(() -> DimensionsScheduler.runAsync(same(plugin), any()))
        .thenThrow(new IllegalStateException("disabled"))
        .thenAnswer(
            i -> {
              background.add(i.getArgument(1));
              return null;
            });
    assertThrows(IllegalStateException.class, () -> pack.begin(portal));
    pack.begin(portal);
    background.removeFirst().run();
    region.removeFirst().run();
    verify(world).spawnParticle(Particle.CRIT, 3d, 64d, -9d, 500, 0.5, 0.5, 0.5, null);
    verify(world)
        .spawnParticle(Particle.FALLING_DRIPSTONE_WATER, 3d, 64d, -9d, 250, 0.5, 0d, 0.5, null);
  }
}

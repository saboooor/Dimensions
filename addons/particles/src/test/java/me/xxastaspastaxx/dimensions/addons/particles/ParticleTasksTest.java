package me.xxastaspastaxx.dimensions.addons.particles;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.util.ArrayList;
import java.util.List;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsScheduler;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortalManager;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalDestroyCause;
import me.xxastaspastaxx.dimensions.events.CustomPortalBreakEvent;
import me.xxastaspastaxx.dimensions.events.CustomPortalIgniteEvent;
import org.bukkit.Location;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

class ParticleTasksTest {
  private record Timer(Runnable callback, ScheduledTask task, long period) {}

  private final List<Timer> timers = new ArrayList<>();
  private final CompletePortalManager manager = mock(CompletePortalManager.class);
  private final CompletePortal portal = mock(CompletePortal.class);
  private final CustomPortal type = mock(CustomPortal.class);
  private final Location center = new Location(null, 0, 64, 0);
  private final DimensionsParticles addon = new DimensionsParticles();
  private final CustomPortalIgniteEvent ignite =
      new CustomPortalIgniteEvent(portal, null, null, null);
  private final CustomPortalBreakEvent broken =
      new CustomPortalBreakEvent(portal, CustomPortalDestroyCause.PLUGIN, null);
  private ParticlePack pack;
  private MockedStatic<Dimensions> dimensions;
  private MockedStatic<DimensionsScheduler> scheduler;
  private int rejectAfter = Integer.MAX_VALUE;

  @BeforeEach
  void setup() {
    when(portal.getCenter()).thenReturn(center);
    when(portal.getCustomPortal()).thenReturn(type);
    when(manager.isRegistered(portal)).thenReturn(true);
    dimensions = mockStatic(Dimensions.class);
    dimensions.when(Dimensions::getCompletePortalManager).thenReturn(manager);
    scheduler = mockStatic(DimensionsScheduler.class);
    scheduler
        .when(
            () ->
                DimensionsScheduler.runAtFixedRate(
                    isNull(Plugin.class), same(center), any(), eq(1L), anyLong()))
        .thenAnswer(
            call -> {
              if (timers.size() >= rejectAfter) throw new IllegalStateException("disabled");
              ScheduledTask task = mock(ScheduledTask.class);
              timers.add(new Timer(call.getArgument(2), task, call.getArgument(4)));
              return task;
            });
    var config = new YamlConfiguration();
    config.set("start", List.of("frequency = 7"));
    config.set("portal.play", List.of("play CRIT 1 2 3 1 0 0 0"));
    pack = spy(new ParticlePack("test", config));
    doNothing().when(pack).begin(portal);
    DimensionsAddon.setOption(type, "particlePacks", new ArrayList<>(List.of(pack)));
  }

  @AfterEach
  void cleanup() {
    scheduler.close();
    dimensions.close();
    DimensionsAddon.resetOptions();
    ParticlePack.unloadAll();
  }

  @Test
  void repeatedIgnitionBreakAndDisableStopOnlyOwnedTasks() {
    addon.postDestroyPortal(broken);
    addon.postIgnitePortal(ignite);
    assertEquals(7L, timers.getFirst().period());
    addon.postIgnitePortal(ignite);
    timers.getFirst().callback().run();
    verify(pack, never()).begin(portal);
    timers.getLast().callback().run();
    verify(pack).begin(portal);
    DimensionsAddon.resetOptions();
    addon.postDestroyPortal(broken);
    addon.postDestroyPortal(broken);
    addon.onDisable();
    timers.forEach(
        timer -> {
          verify(timer.task()).cancel();
          timer.callback().run();
        });
    verify(pack).begin(portal);
    verify(pack, times(2)).remove(portal);
    verify(portal, never()).setTag(eq("hidePortalParticles"), any());
  }

  @Test
  void rejectedRegistrationAndShutdownCannotLeaveTimersOnUnlistedPortals() {
    addon.postIgnitePortal(ignite);
    when(manager.isRegistered(portal)).thenReturn(false);
    timers.getFirst().callback().run();
    verify(timers.getFirst().task()).cancel();
    verify(pack, never()).begin(portal);
    addon.postIgnitePortal(ignite);
    addon.onDisable();
    verify(timers.getLast().task()).cancel();
    timers.getLast().callback().run();
    verify(pack, never()).begin(portal);
    verify(manager, never()).getCompletePortals();
    verify(portal, times(2)).setCustomParticlesActive(false);
  }

  @Test
  void worldUnloadReleasesPlaybackEvenWhenItsRegionNeverTicksAgain() {
    addon.postIgnitePortal(ignite);
    addon.onPortalUnload(portal, null);
    verify(timers.getFirst().task()).cancel();
    verify(pack).remove(portal);
    timers.getFirst().callback().run();
    verify(pack, never()).begin(portal);
  }

  @Test
  void schedulerFailureReleasesEarlierPacksAndRestoresDefaultRendering() {
    DimensionsAddon.setOption(type, "particlePacks", new ArrayList<>(List.of(pack, pack)));
    rejectAfter = 1;
    assertThrows(IllegalStateException.class, () -> addon.postIgnitePortal(ignite));
    verify(timers.getFirst().task()).cancel();
    timers.getFirst().callback().run();
    verify(pack, never()).begin(portal);
    verify(portal, never()).setCustomParticlesActive(true);
  }

  @Test
  void missingOrEmptyPacksDoNotHideTheDefaultEffect() {
    var yaml = new YamlConfiguration();
    yaml.set("Addon.Particles", List.of("definitely-missing-pack"));
    addon.registerPortal(yaml, type);
    addon.postIgnitePortal(ignite);
    assertTrue(timers.isEmpty());
    verify(portal, never()).setCustomParticlesActive(true);
  }
}

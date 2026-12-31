package me.xxastaspastaxx.dimensions.addons.timedportals;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsScheduler;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddonManager;
import me.xxastaspastaxx.dimensions.addons.particles.ParticlePack;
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
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

class CountdownTest {
  private record Timer(long ticks, Runnable callback, ScheduledTask task) {}

  private final List<Timer> timers = new ArrayList<>();
  private final DimensionsTimedPortals addon = new DimensionsTimedPortals();
  private final CustomPortal type = mock(CustomPortal.class);
  private final CompletePortal portal = mock(CompletePortal.class);
  private final CompletePortalManager manager = mock(CompletePortalManager.class);
  private final CustomPortalIgniteEvent ignite =
      new CustomPortalIgniteEvent(portal, null, null, null);
  private final DimensionsAddonManager addons = mock(DimensionsAddonManager.class);
  private MockedStatic<DimensionsScheduler> scheduler;
  private MockedStatic<Dimensions> dimensions;

  @BeforeEach
  void setup() {
    var center = new Location(null, 0, 64, 0);
    when(portal.getCenter()).thenReturn(center);
    when(portal.getCustomPortal()).thenReturn(type);
    dimensions = mockStatic(Dimensions.class);
    dimensions.when(Dimensions::getCompletePortalManager).thenReturn(manager);
    dimensions.when(Dimensions::getAddonManager).thenReturn(addons);
    when(addons.getAddonByName("DimensionsParticlesAddon")).thenReturn(mock(DimensionsAddon.class));
    scheduler = mockStatic(DimensionsScheduler.class);
    scheduler
        .when(
            () ->
                DimensionsScheduler.runDelayed(
                    isNull(Plugin.class), same(center), any(Runnable.class), anyLong()))
        .thenAnswer(
            i -> {
              var task = mock(ScheduledTask.class);
              timers.add(new Timer(i.getArgument(3), i.getArgument(2), task));
              return task;
            });
  }

  @AfterEach
  void cleanup() {
    scheduler.close();
    dimensions.close();
    DimensionsAddon.resetOptions();
  }

  @Test
  void invalidActionsCannotSilentlyDisableOrChangeExpiry() {
    var config = new YamlConfiguration();
    config.set("Addon.TimedPortals.DestroyAfterMillis", 2000);
    for (Object value :
        List.of("Open", "Destroy{explode%101}", "Destroyer", true, List.of("Close"))) {
      config.set("Addon.TimedPortals.Action", value);
      var error =
          assertThrows(IllegalArgumentException.class, () -> addon.registerPortal(config, type));
      assertTrue(error.getMessage().contains("Addon.TimedPortals.Action"));
      assertNull(DimensionsAddon.getOption(type, "timedPortalsDestroyAfter"));
    }
    config.set("Addon.TimedPortals.Action", "Close {explode%15}");
    addon.registerPortal(config, type);
    assertEquals("Close {explode%15}", DimensionsAddon.getOption(type, "timedPortalsAction"));
  }

  @Test
  void quotedDelaysAndLongTickDurationsNeverExpireEarly() {
    var config = new YamlConfiguration();
    config.set("Addon.TimedPortals.DestroyAfter", "50000000");
    addon.registerPortal(config, type);
    addon.postPortalIgnite(ignite);
    config.set("Addon.TimedPortals.DestroyAfterMillis", "101");
    addon.registerPortal(config, type);
    addon.postPortalIgnite(ignite);
    assertEquals(List.of(50000000L, 3L), timers.stream().map(Timer::ticks).toList());
    config.set("Addon.TimedPortals.DestroyAfterMillis", 2.5);
    assertThrows(IllegalArgumentException.class, () -> addon.registerPortal(config, type));
  }

  @Test
  void portablePortalWithEmptyOrMalformedEffectsStillExpires() {
    DimensionsAddon.setOption(portal, "timedPortalsDestroyAfter", 24);
    DimensionsAddon.setOption(portal, "timedPortalsAction", "Close");
    DimensionsAddon.setOption(
        portal,
        "timedPortalsEffects",
        List.of("", "later->x", "3->", "30->late", "-1->x", "2->flash"));
    addon.postPortalIgnite(ignite);
    assertEquals(List.of(1L, 1L), timers.stream().map(Timer::ticks).toList());
    timers.getLast().callback().run();
    verify(manager).removePortal(portal, CustomPortalDestroyCause.PLUGIN, null);
    verify(timers.getFirst().task()).cancel();
    timers.getLast().callback().run();
    verifyNoMoreInteractions(manager);
  }

  @Test
  void reIgnitionBreakAndShutdownInvalidateQueuedCallbacks() {
    var config = new YamlConfiguration();
    config.set("Addon.TimedPortals.DestroyAfterMillis", 1000);
    addon.registerPortal(config, type);
    addon.postPortalIgnite(ignite);
    addon.postPortalIgnite(ignite);
    timers.getFirst().callback().run();
    addon.postPortalDestroy(
        new CustomPortalBreakEvent(portal, CustomPortalDestroyCause.PLUGIN, null));
    addon.postPortalIgnite(ignite);
    addon.onDisable();
    assertEquals(3, timers.size());
    for (Timer timer : timers) {
      assertEquals(20, timer.ticks());
      verify(timer.task()).cancel();
      timer.callback().run();
    }
    verifyNoInteractions(manager);
  }

  @Test
  void worldUnloadCancelsExpiryAndWarningWithoutBreakingTheFrame() {
    DimensionsAddon.setOption(portal, "timedPortalsDestroyAfter", 2000);
    DimensionsAddon.setOption(portal, "timedPortalsAction", "Destroy");
    DimensionsAddon.setOption(portal, "timedPortalsEffects", List.of("500->timer1"));
    addon.postPortalIgnite(ignite);
    assertEquals(2, timers.size());
    addon.onPortalUnload(portal, null);
    for (Timer timer : timers) {
      verify(timer.task()).cancel();
      timer.callback().run();
    }
    verifyNoInteractions(manager);
  }

  @Test
  void absentParticlesAddonSkipsEffectsButKeepsTheExpiry() {
    when(addons.getAddonByName("DimensionsParticlesAddon")).thenReturn(null);
    DimensionsAddon.setOption(portal, "timedPortalsDestroyAfter", 2000);
    DimensionsAddon.setOption(portal, "timedPortalsAction", "Close");
    DimensionsAddon.setOption(
        portal, "timedPortalsEffects", List.of("500->timer1", "1000->timer2"));
    addon.postPortalIgnite(ignite);
    assertEquals(List.of(40L), timers.stream().map(Timer::ticks).toList());
    timers.getFirst().callback().run();
    verify(manager).removePortal(portal, CustomPortalDestroyCause.PLUGIN, null);
  }

  @Test
  void countdownEffectsExpireWithTheirOriginalTimer() {
    DimensionsAddon.setOption(portal, "timedPortalsDestroyAfter", 2000);
    DimensionsAddon.setOption(portal, "timedPortalsEffects", List.of("500->timer1"));
    var pack = mock(ParticlePack.class);
    try (var packs = mockStatic(ParticlePack.class)) {
      packs.when(() -> ParticlePack.get("timer1")).thenReturn(pack);
      addon.postPortalIgnite(ignite);
      timers.getFirst().callback().run();
      var current = ArgumentCaptor.forClass(BooleanSupplier.class);
      verify(pack).playOnce(same(portal), current.capture());
      assertTrue(current.getValue().getAsBoolean());
      addon.postPortalIgnite(ignite);
      assertFalse(current.getValue().getAsBoolean());
      timers.getFirst().callback().run();
      verifyNoMoreInteractions(pack);
    }
  }

  @Test
  void documentedTickCountWorksAndExplicitMillisecondsTakePriority() {
    var config = new YamlConfiguration();
    config.set("Addon.TimedPortals.DestroyAfter", 200);
    addon.registerPortal(config, type);
    addon.postPortalIgnite(ignite);
    config.set("Addon.TimedPortals.DestroyAfterMillis", 100);
    addon.registerPortal(config, type);
    addon.postPortalIgnite(ignite);
    assertEquals(List.of(200L, 2L), timers.stream().map(Timer::ticks).toList());
    DimensionsAddon.resetOptions();
    config.set("Addon.TimedPortals.DestroyAfterMillis", 0);
    addon.registerPortal(config, type);
    addon.postPortalIgnite(ignite);
    assertEquals(2, timers.size());
  }
}

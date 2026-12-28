package me.xxastaspastaxx.dimensions.addons.daylight;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalIgniteCause;
import me.xxastaspastaxx.dimensions.events.CustomPortalIgniteEvent;
import me.xxastaspastaxx.dimensions.events.CustomPortalUseEvent;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class DaylightTest {
  private final DimensionsDaylight addon = new DimensionsDaylight();
  private final World world = mock(World.class);
  private final Player player = mock(Player.class);
  private final CustomPortal type = mock(CustomPortal.class);
  private final CompletePortal portal = new CompletePortal(type, world, null);

  private void hours(Object start, Object end) {
    var config = new YamlConfiguration();
    config.set("Addon.DayLightSensor.StartAllow", start);
    config.set("Addon.DayLightSensor.StopAllow", end);
    config.set("Addon.DayLightSensor.DenyMessage", "&cClosed");
    addon.registerPortal(config, type);
  }

  private boolean ignite(CustomPortalIgniteCause cause) {
    var event = new CustomPortalIgniteEvent(portal, cause, player, null);
    addon.onPortalIgnite(event);
    return !event.isCancelled();
  }

  private boolean use() {
    var event = new CustomPortalUseEvent(portal, player, null);
    addon.onPortalUse(event);
    return !event.isCancelled();
  }

  @AfterEach
  void reset() {
    DimensionsAddon.resetOptions();
  }

  @Test
  void aClosedWindowDoesNotBlockRestoringAnExistingPortal() {
    hours(1000, 6000);
    when(world.getTime()).thenReturn(13000L);
    assertTrue(ignite(CustomPortalIgniteCause.LOAD_PORTAL));
    assertTrue(ignite(CustomPortalIgniteCause.EXIT_PORTAL));
    assertFalse(ignite(CustomPortalIgniteCause.PLAYER));
    assertFalse(use());
    verify(player, times(2)).sendMessage("§cClosed");
    when(world.getTime()).thenReturn(1000L);
    assertTrue(use());
  }

  @Test
  void quotedTimesInTheGuideSupportMidnightAndInclusiveEndpoints() {
    hours(" 20000 ", "6000");
    when(world.getTime()).thenReturn(20000L, 23999L, 0L, 6000L, 6001L, 19999L);
    for (int i = 0; i < 4; i++) assertTrue(use());
    assertFalse(use());
    assertFalse(use());
  }

  @Test
  void equalTimesDisableAnExistingRule() {
    hours(6000, 12000);
    assertFalse(use());
    hours(4000, 4000);
    assertTrue(use());
    assertTrue(addon.isOk(portal, 5000));
  }

  @Test
  void malformedHoursDoNotBecomeMidnight() {
    for (Object invalid : new Object[] {"noon", 1.5, -1, 24001, Long.MAX_VALUE, Double.NaN})
      assertThrows(IllegalArgumentException.class, () -> hours(invalid, 100));
    hours(0, 24000);
    assertTrue(addon.isOk(portal, 23999));
  }
}

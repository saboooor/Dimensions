package me.xxastaspastaxx.dimensions.addons.weather;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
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

class WeatherTest {
  private final DimensionsWeather addon = new DimensionsWeather();
  private final World world = mock(World.class);
  private final CustomPortal type = mock(CustomPortal.class);
  private final CompletePortal portal = new CompletePortal(type, world, null);
  private final Player player = mock(Player.class);

  private void configure(Object disabled) {
    var config = new YamlConfiguration();
    config.set("Addon.Weather.Disabled", disabled);
    config.set("Addon.Weather.DenyMessage", "&cClosed");
    addon.registerPortal(config, type);
  }

  private boolean canUse() {
    var event = new CustomPortalUseEvent(portal, player, null);
    addon.onPortalUse(event);
    return !event.isCancelled();
  }

  private boolean canIgnite(CustomPortalIgniteCause cause) {
    var event = new CustomPortalIgniteEvent(portal, cause, player, null);
    addon.onPortalIgnite(event);
    return !event.isCancelled();
  }

  @AfterEach
  void reset() {
    DimensionsAddon.resetOptions();
  }

  @Test
  void lowercaseRainAppliesToBothManualIgnitionAndUseButThunderIsSeparate() {
    configure("rain");
    assertTrue(canUse());
    when(world.hasStorm()).thenReturn(true);
    assertFalse(canIgnite(CustomPortalIgniteCause.PLAYER));
    assertFalse(canUse());
    verify(player, times(2)).sendMessage("§cClosed");
    when(world.isThundering()).thenReturn(true);
    assertTrue(canUse());
  }

  @Test
  void changingWeatherAfterAReloadReopensTheRestoredPortal() {
    configure("CLEAR");
    assertTrue(canIgnite(CustomPortalIgniteCause.LOAD_PORTAL));
    assertFalse(canUse());
    when(world.hasStorm()).thenReturn(true);
    assertTrue(canUse());
    verify(player).sendMessage("§cClosed");
  }

  @Test
  void listsAndCommaSeparatedConditionsAgree() {
    for (Object choices : List.of(" Clear,THUNDER ", List.of("Clear", "thunder"))) {
      configure(choices);
      when(world.hasStorm()).thenReturn(false);
      when(world.isThundering()).thenReturn(false);
      assertFalse(canUse());
      when(world.hasStorm()).thenReturn(true);
      assertTrue(canUse());
      when(world.isThundering()).thenReturn(true);
      assertFalse(canUse());
    }
  }

  @Test
  void noneClearsPriorRulesWithoutReadingWorldWeather() {
    configure("CLEAR");
    configure("none");
    assertTrue(canUse());
    verifyNoInteractions(world);
  }

  @Test
  void unknownConditionsCannotSilentlyMatchSubstrings() {
    for (Object invalid : List.of("BRAIN", "rainy", "THUNDER,typo", List.of(1)))
      assertThrows(IllegalArgumentException.class, () -> configure(invalid));
  }
}

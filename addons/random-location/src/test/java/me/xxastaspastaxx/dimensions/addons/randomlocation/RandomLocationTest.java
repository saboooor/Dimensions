package me.xxastaspastaxx.dimensions.addons.randomlocation;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.ArrayList;
import me.xxastaspastaxx.dimensions.DimensionsUtils;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.events.CustomPortalUseEvent;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class RandomLocationTest {
  private final CustomPortal type = mock(CustomPortal.class);
  private final CompletePortal origin = mock(CompletePortal.class);
  private final CompletePortal linked = mock(CompletePortal.class);
  private final DimensionsRandomLocation addon = new DimensionsRandomLocation();
  private final YamlConfiguration config = new YamlConfiguration();

  private CustomPortalUseEvent use(int radius) {
    when(origin.getCustomPortal()).thenReturn(type);
    config.set("Addon.RandomLocation.Range", radius);
    addon.registerPortal(config, type);
    var event = new CustomPortalUseEvent(origin, null, linked, new ArrayList<>());
    addon.onPortalUse(event);
    return event;
  }

  @Test
  void quotedRangesWorkAndHugeOnesCannotWrapAround() {
    config.set("Addon.RandomLocation.Range", "500");
    addon.registerPortal(config, type);
    assertEquals(500, DimensionsAddon.getOption(type, "randomTPRange"));
    config.set("Addon.RandomLocation.Range", 4294967297L);
    assertThrows(IllegalArgumentException.class, () -> addon.registerPortal(config, type));
  }

  @Test
  void explicitQuotedSwitchTakesPriorityOverAnObsoleteLegacyValue() {
    config.set("Addon.RandomLocation.AllowLink", "unused");
    config.set("Addon.RandomLocation.AllowLinkTp", "true");
    when(origin.getLinkedPortal()).thenReturn(linked);
    assertSame(linked, use(30).getDestinationPortal());
    verify(origin, never()).getCenter();
  }

  @Test
  void redirectedTravelNeverBuildsOrDetachesTheLinkedPortalDuringDispatch() {
    var center = new Location(mock(World.class), 12.5, 70, -1);
    var target = new Location(mock(World.class), 4, 20, 18);
    when(origin.getCenter()).thenReturn(center);
    when(origin.getLinkedPortal()).thenReturn(linked);
    when(origin.getDestinationLocation(center.clone().add(-60, 0, 60), null)).thenReturn(target);
    config.set("Addon.RandomLocation.AllowLink", true);
    config.set("Addon.RandomLocation.AllowLinkTp", false);
    try (var random = mockStatic(DimensionsUtils.class)) {
      random.when(() -> DimensionsUtils.getRandom(-60, 60)).thenReturn(-60, 60);
      var event = use(60);
      assertNull(event.getDestinationPortal());
      assertFalse(event.shouldLinkDestination());
      assertEquals(target, event.getDestinationOverride());
      target.setX(1);
      event.getDestinationOverride().setX(2);
      assertEquals(4, event.getDestinationOverride().getX());
      event.setDestinationPortal(linked);
      assertNull(event.getDestinationOverride());
      assertEquals(12.5, center.getX());
      verify(origin, never()).unlinkPortal();
      verify(origin, never()).getDestinationPortal(anyBoolean(), any(), any());
    }
  }

  @Test
  void legacyAllowLinkRetainsAnExistingPairButAllowsANewRandomPair() {
    config.set("Addon.RandomLocation.AllowLink", true);
    when(origin.getLinkedPortal()).thenReturn(linked);
    assertSame(linked, use(20).getDestinationPortal());
    verify(origin, never()).getCenter();
    var target = new Location(mock(World.class), 1, 60, 4);
    when(origin.getLinkedPortal()).thenReturn(null);
    when(origin.getCenter()).thenReturn(target);
    when(origin.getDestinationLocation(any(), isNull())).thenReturn(target);
    var event = use(20);
    assertEquals(target, event.getDestinationOverride());
    assertTrue(event.shouldLinkDestination());
  }

  @Test
  void aNegativeRangeIsDisabled() {
    assertSame(linked, use(-1).getDestinationPortal());
    verify(origin, never()).getCenter();
  }
}

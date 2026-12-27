package me.xxastaspastaxx.dimensions.addons.portalbleportals;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.completePortal.PortalGeometry;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalIgniteCause;
import me.xxastaspastaxx.dimensions.events.CustomPortalIgniteEvent;
import me.xxastaspastaxx.dimensions.events.CustomPortalUseEvent;
import me.xxastaspastaxx.dimensions.settings.DimensionsSettings;
import me.xxastaspastaxx.dimensions.settings.WorldConfiguration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

class PortableDestinationTest {
  private final DimensionsPortablePortals addon = new DimensionsPortablePortals();
  private final World source = mock(World.class);
  private final World target = mock(World.class);
  private final CustomPortal type = mock(CustomPortal.class);
  private final PortalGeometry geometry =
      PortalGeometry.nullGeometry().createGeometry(new Vector(0, 62, 0), new Vector(3, 66, 0));
  private final CompletePortal portal = new CompletePortal(type, source, geometry);

  private CustomPortalIgniteEvent ignite(CompletePortal portal) {
    var event =
        new CustomPortalIgniteEvent(portal, CustomPortalIgniteCause.LOAD_PORTAL, null, null);
    addon.onPortalIgnite(event);
    return event;
  }

  private static void border(World world) {
    WorldBorder border = mock(WorldBorder.class);
    when(world.getWorldBorder()).thenReturn(border);
    when(border.isInside(any())).thenReturn(true);
  }

  @Test
  void forcedCoordinatesSurviveJsonAndRepeatedLookupsInTheNamedWorld() {
    border(target);
    portal.setTag("portableForceWorld", "moon");
    portal.setTag("portableForceLocation", List.of(32.5, 75, -83));
    var json = new Gson();
    var reloaded = new CompletePortal(type, source, geometry);
    reloaded.setTags(
        json.fromJson(
            json.toJson(portal.getTags()), new TypeToken<HashMap<String, Object>>() {}.getType()));
    try (var bukkit = mockStatic(Bukkit.class)) {
      bukkit.when(() -> Bukkit.getWorld("moon")).thenReturn(target);
      assertFalse(ignite(reloaded).isCancelled());
      Location expected = new Location(target, 32.5, 75, -83);
      var first = reloaded.getDestinationLocation(null, null);
      assertEquals(expected, first);
      first.add(100, 100, 100);
      assertEquals(expected, reloaded.getDestinationLocation(null, null));
    }
  }

  @Test
  void forcingOnlyTheWorldKeepsNormalRatiosAndDropsAMismatchedLink() {
    border(target);
    var stale = new CompletePortal(type, source, geometry, portal);
    when(source.getName()).thenReturn("old");
    portal.setTag("portableForceWorld", "moon");
    try (var bukkit = mockStatic(Bukkit.class);
        var settings = mockStatic(DimensionsSettings.class)) {
      bukkit.when(() -> Bukkit.getWorld("moon")).thenReturn(target);
      settings
          .when(() -> DimensionsSettings.getWorldConfiguration(source))
          .thenReturn(new WorldConfiguration(0, 256, 2));
      settings
          .when(() -> DimensionsSettings.getWorldConfiguration(target))
          .thenReturn(new WorldConfiguration(0, 128, 1));
      assertFalse(ignite(portal).isCancelled());
      assertNull(portal.getLinkedPortal());
      assertNull(stale.getLinkedPortal());
      var destination = portal.getDestinationLocation(null, null);
      assertSame(target, destination.getWorld());
      assertEquals(portal.getCenter().toVector().multiply(0.5), destination.toVector());
    }
  }

  @Test
  void legacyLocationIsConvertedToNumbersAndKeepsTheDefaultWorld() {
    border(target);
    when(type.getWorld()).thenReturn(target);
    var location = new Location(source, 14, 72, 80);
    portal.setTag("portableForceLocation", location);
    assertFalse(ignite(portal).isCancelled());
    assertEquals(List.of(14.0, 72.0, 80.0), portal.getTag("portableForceLocation"));
    assertEquals(new Location(target, 14, 72, 80), portal.getDestinationLocation(null, null));
    assertSame(source, location.getWorld());
  }

  @Test
  void missingWorldOrWrongOwnerCancelsWithoutBuildingAnExit() {
    var player = mock(Player.class);
    when(player.getUniqueId()).thenReturn(UUID.randomUUID());
    portal.setTag("portableForceWorld", "moon");
    assertFalse(ignite(portal).isCancelled());
    try (var bukkit = mockStatic(Bukkit.class)) {
      assertNull(portal.getDestinationPortal(true, null, null));
      var event = new CustomPortalUseEvent(portal, player, null);
      addon.onPortalUse(event);
      assertTrue(event.isCancelled());
      bukkit.when(() -> Bukkit.getWorld("moon")).thenReturn(target);
      event.setCancelled(false);
      addon.onPortalUse(event);
      assertFalse(event.isCancelled());
      portal.setTag("soloUse", UUID.randomUUID().toString());
      addon.onPortalUse(event);
      assertTrue(event.isCancelled());
      assertNull(event.getDestinationPortal());
    }
  }

  @Test
  void malformedCoordinatesCannotFallThroughToTheDefaultExit() {
    for (Object position : List.of(List.of(1, 2), List.of(2, Double.NaN, 8), "bad")) {
      portal.setTag("portableForceLocation", position);
      assertTrue(ignite(portal).isCancelled());
    }
  }
}

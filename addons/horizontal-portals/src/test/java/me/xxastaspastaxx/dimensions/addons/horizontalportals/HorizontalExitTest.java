package me.xxastaspastaxx.dimensions.addons.horizontalportals;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.ArrayList;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.events.CustomPortalUseEvent;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

class HorizontalExitTest {
  private final HorizontalPortalGeometry geometry =
      new HorizontalPortalGeometry(new Vector(-2, 64, 3), new Vector(2, 64, 10));
  private final CustomPortal type = mock(CustomPortal.class);
  private final CompletePortal portal = mock(CompletePortal.class);
  private final DimensionsHorizontalPortals addon = new DimensionsHorizontalPortals();

  @Test
  void aMixedPortalRecreatesThePlaneSentByTheOtherServer() {
    var min = new Vector(10, 61, -4);
    for (var max : new Vector[] {new Vector(13, 65, -4), new Vector(10, 65, -1)}) {
      var rebuilt = geometry.createGeometry(min, max);
      assertFalse(rebuilt instanceof HorizontalPortalGeometry);
      assertEquals(62, rebuilt.getInsideMin().getBlockY());
      assertEquals(64, rebuilt.getInsideMax().getBlockY());
      assertEquals(max.getX() == min.getX(), rebuilt.iszAxis());
      assertTrue(rebuilt.isInside(rebuilt.getCenter().toLocation(null), false, false));
    }
    var flat = geometry.createGeometry(min, new Vector(13, 61, 2));
    assertInstanceOf(HorizontalPortalGeometry.class, flat);
    assertEquals(new Vector(11, 61, -3), flat.getInsideMin());
    assertEquals(new Vector(12, 61, 1), flat.getInsideMax());
  }

  @Test
  void rectangularExitKeepsBothDimensionsAndTheFullInteriorHasVolume() {
    when(type.getFixedExitPortalWidth()).thenReturn(-1);
    assertEquals(new Vector(4, 0, 7), geometry.getExitSpan(type));
    assertTrue(geometry.getBoundingBox().contains(1.5, 64.5, 9.5));
    assertFalse(geometry.getBoundingBox().contains(2, 64, 10));
    when(type.getFixedExitPortalWidth()).thenReturn(3);
    assertEquals(new Vector(3, 0, 3), geometry.getExitSpan(type));
  }

  @Test
  void aManagedUseDoesNotBuildBeforeOtherListenersCanCancel() {
    var event = new CustomPortalUseEvent(portal, null, null, new ArrayList<>());
    addon.postPortalUse(event);
    event.setCancelled(true);
    verifyNoInteractions(portal);
  }

  @Test
  void externalEventsRetainSynchronousExitSelectionOnTheOwnedRegion() {
    var location = new Location(mock(World.class), 10, 72, 5);
    var exit = mock(CompletePortal.class);
    when(portal.getPortalGeometry()).thenReturn(geometry);
    when(portal.getCustomPortal()).thenReturn(type);
    when(type.canBuildExitPortal()).thenReturn(true);
    when(portal.getDestinationLocation(null, null)).thenReturn(location);
    when(portal.getDestinationPortal(true, null, null)).thenReturn(exit);
    try (var bukkit = mockStatic(Bukkit.class)) {
      var denied = new CustomPortalUseEvent(portal, null, null);
      addon.postPortalUse(denied);
      assertTrue(denied.isCancelled());
      verify(portal, never()).getDestinationPortal(true, null, null);
      bukkit.when(() -> Bukkit.isOwnedByCurrentRegion(location)).thenReturn(true);
      var owned = new CustomPortalUseEvent(portal, null, null);
      addon.postPortalUse(owned);
      assertSame(exit, owned.getDestinationPortal());
    }
  }
}

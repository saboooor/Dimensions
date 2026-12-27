package me.xxastaspastaxx.dimensions.addons.commandsonuse;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.ArrayList;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.events.CustomPortalUseEvent;
import org.bukkit.entity.Entity;
import org.junit.jupiter.api.Test;

class CommandPortalTest {
  @Test
  void aCancelledCommandUseCannotSuppressTheNextPlayer() {
    var portal = mock(CompletePortal.class);
    var addon = new DimensionsCommandsOnUse();
    DimensionsAddon.setOption(portal, "disableTp", true);
    var first = new CustomPortalUseEvent(portal, mock(Entity.class), portal, new ArrayList<>());
    addon.onPortalUse(first);
    assertTrue(first.isTeleportDisabled());
    assertNull(first.getDestinationPortal());
    assertFalse(first.isCancelled());
    first.setCancelled(true);
    DimensionsAddon.setOption(portal, "disableTp", null);
    var next = new CustomPortalUseEvent(portal, mock(Entity.class), portal, new ArrayList<>());
    addon.onPortalUse(next);
    addon.postPortalUse(next);
    assertFalse(next.isTeleportDisabled());
    assertSame(portal, next.getDestinationPortal());
    verify(portal, never()).pushToHold(any());
    verify(portal, never()).setTag(any(), any());
    verify(portal, never()).getDestinationLocation(any(), any());
  }
}

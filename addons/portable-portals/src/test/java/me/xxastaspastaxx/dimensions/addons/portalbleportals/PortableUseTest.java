package me.xxastaspastaxx.dimensions.addons.portalbleportals;

import static org.mockito.Mockito.*;

import java.util.ArrayList;
import java.util.function.Consumer;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortalManager;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalDestroyCause;
import me.xxastaspastaxx.dimensions.events.CustomPortalUseEvent;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

class PortableUseTest {
  @Test
  void soloPortalStaysOpenUntilTravelSucceeds() {
    var addon = new DimensionsPortablePortals();
    var portal = mock(CompletePortal.class);
    var player = mock(Player.class);
    var manager = mock(CompletePortalManager.class);
    when(portal.getTag("soloUse")).thenReturn("owner");
    try (var dimensions = mockStatic(Dimensions.class)) {
      dimensions.when(Dimensions::getCompletePortalManager).thenReturn(manager);
      var results = new ArrayList<Consumer<Boolean>>();
      addon.postPortalUse(new CustomPortalUseEvent(portal, player, null, results));
      verifyNoInteractions(manager);
      results.removeFirst().accept(false);
      verifyNoInteractions(manager);
      addon.postPortalUse(new CustomPortalUseEvent(portal, player, null, results));
      results.removeFirst().accept(true);
      verify(manager).removePortal(portal, CustomPortalDestroyCause.PLUGIN, null);
    }
  }

  @Test
  void soloPortalClosesOnAnUncancelledHandoffOnlyWhileStillOpen() {
    var addon = new DimensionsPortablePortals();
    var portal = mock(CompletePortal.class);
    var player = mock(Player.class);
    var manager = mock(CompletePortalManager.class);
    when(portal.getTag("soloUse")).thenReturn("owner");
    try (var dimensions = mockStatic(Dimensions.class)) {
      dimensions.when(Dimensions::getCompletePortalManager).thenReturn(manager);
      var results = new ArrayList<Consumer<Boolean>>();
      var cancelled = new CustomPortalUseEvent(portal, player, null, results);
      cancelled.disableTeleport();
      addon.postPortalUse(cancelled);
      cancelled.setCancelled(true);
      results.removeFirst().accept(false);
      verifyNoInteractions(manager);

      var proxy = new CustomPortalUseEvent(portal, player, null, results);
      addon.postPortalUse(proxy);
      proxy.disableTeleport();
      results.removeFirst().accept(false);
      verify(manager).removePortal(portal, CustomPortalDestroyCause.PLUGIN, null);

      // A Limited Uses listener can close the entrance before the solo listener runs.
      var command = new CustomPortalUseEvent(portal, player, null, results);
      command.disableTeleport();
      addon.postPortalUse(command);
      when(portal.isBroken()).thenReturn(true);
      results.removeFirst().accept(false);
      verifyNoMoreInteractions(manager);
    }
  }
}

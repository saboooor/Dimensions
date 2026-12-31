package me.xxastaspastaxx.dimensions.addons.limiteduses;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.ArrayList;
import java.util.function.Consumer;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortalManager;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalDestroyCause;
import me.xxastaspastaxx.dimensions.events.CustomPortalUseEvent;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.junit.jupiter.api.Test;

class LimitedUsesTest {
  @Test
  void destroyingFramesAndExplodingRequiresAnExplicitAction() {
    var addon = new DimensionsLimitedUses();
    var config = new YamlConfiguration();
    var type = mock(CustomPortal.class);
    config.set("Addon.LimitedUses.MaxUses", 3);
    addon.registerPortal(config, type);
    assertEquals("Close", DimensionsAddon.getOption(type, "limitedUsesAction"));
    config.set("Addon.LimitedUses.Action", "Destroy{explode%100}");
    addon.registerPortal(config, type);
    assertEquals("Destroy{explode%100}", DimensionsAddon.getOption(type, "limitedUsesAction"));
    config.set("Addon.LimitedUses.Action", "DestroyNothing");
    assertThrows(IllegalArgumentException.class, () -> addon.registerPortal(config, type));
  }

  @Test
  void quotedLimitsDoNotBecomeUnlimitedOrRoundDown() {
    var addon = new DimensionsLimitedUses();
    var type = mock(CustomPortal.class);
    var config = new YamlConfiguration();
    config.set("Addon.LimitedUses.Action", "Close");
    config.set("Addon.LimitedUses.MaxUses", "3");
    addon.registerPortal(config, type);
    assertEquals(3, DimensionsAddon.getOption(type, "limitedUses"));
    config.set("Addon.LimitedUses.MaxUses", 1.5);
    assertThrows(IllegalArgumentException.class, () -> addon.registerPortal(config, type));
  }

  @Test
  void lastUseIsReservedUntilCompletionAndReleasedOnFailure() {
    var addon = new DimensionsLimitedUses();
    var portal = new CompletePortal(mock(CustomPortal.class), mock(World.class), null);
    var user = mock(Entity.class);
    var manager = mock(CompletePortalManager.class);
    DimensionsAddon.setOption(portal, "limitedUses", 3);
    DimensionsAddon.setOption(portal, "limitedUsesAction", "Close");
    portal.setTag("portalUses", 2.0); // JSON numbers load as doubles.
    try (var dimensions = mockStatic(Dimensions.class)) {
      dimensions.when(Dimensions::getCompletePortalManager).thenReturn(manager);
      var results = new ArrayList<Consumer<Boolean>>();
      var first = new CustomPortalUseEvent(portal, user, null, results);
      addon.postPortalUse(first);
      assertFalse(first.isCancelled());
      var other = new CustomPortalUseEvent(portal, mock(Entity.class), null, results);
      addon.postPortalUse(other);
      assertTrue(other.isCancelled());
      assertEquals(1, results.size());
      results.removeFirst().accept(false);
      assertEquals(2.0, portal.getTag("portalUses"));
      verifyNoInteractions(manager);

      var retry = new CustomPortalUseEvent(portal, user, null, results);
      addon.postPortalUse(retry);
      assertFalse(retry.isCancelled());
      verifyNoInteractions(manager);
      results.removeFirst().accept(true);
      assertEquals(3, portal.getTag("portalUses"));
      verify(manager).removePortal(portal, CustomPortalDestroyCause.PLUGIN, user);

      // A protection plugin can reject expiry, leaving the exhausted portal registered.
      var exhausted = new CustomPortalUseEvent(portal, user, null, results);
      addon.postPortalUse(exhausted);
      assertTrue(exhausted.isCancelled());
      assertTrue(results.isEmpty());
    }
  }

  @Test
  void uncancelledCommandAndProxyUsesConsumeSlotsWithoutLocalTravel() {
    var addon = new DimensionsLimitedUses();
    var portal = new CompletePortal(mock(CustomPortal.class), mock(World.class), null);
    var user = mock(Entity.class);
    var manager = mock(CompletePortalManager.class);
    DimensionsAddon.setOption(portal, "limitedUses", 2);
    DimensionsAddon.setOption(portal, "limitedUsesAction", "Close");
    try (var dimensions = mockStatic(Dimensions.class)) {
      dimensions.when(Dimensions::getCompletePortalManager).thenReturn(manager);
      var results = new ArrayList<Consumer<Boolean>>();
      var cancelled = new CustomPortalUseEvent(portal, user, null, results);
      cancelled.disableTeleport();
      addon.postPortalUse(cancelled);
      cancelled.setCancelled(true);
      results.removeFirst().accept(false);
      assertNull(portal.getTag("portalUses"));

      var command = new CustomPortalUseEvent(portal, user, null, results);
      command.disableTeleport(); // Commands On Use disables travel before the reservation.
      addon.postPortalUse(command);
      results.removeFirst().accept(false);
      assertEquals(1, portal.getTag("portalUses"));
      verifyNoInteractions(manager);

      var proxy = new CustomPortalUseEvent(portal, user, null, results);
      addon.postPortalUse(proxy);
      proxy.disableTeleport(); // Proxy hands off after the reservation, at MONITOR.
      results.removeFirst().accept(false);
      assertEquals(2, portal.getTag("portalUses"));
      verify(manager).removePortal(portal, CustomPortalDestroyCause.PLUGIN, user);

      var exhausted = new CustomPortalUseEvent(portal, user, null, results);
      exhausted.disableTeleport();
      addon.postPortalUse(exhausted);
      assertTrue(exhausted.isCancelled());
      assertTrue(results.isEmpty());
    }
  }

  @Test
  void alreadyRemovedEntranceCannotExpireAgain() {
    var portal = mock(CompletePortal.class);
    DimensionsAddon.setOption(portal, "limitedUses", 1);
    var results = new ArrayList<Consumer<Boolean>>();
    var event = new CustomPortalUseEvent(portal, mock(Entity.class), null, results);
    new DimensionsLimitedUses().postPortalUse(event);
    when(portal.isBroken()).thenReturn(true);
    results.removeFirst().accept(true);
    verify(portal, never()).setTag(anyString(), any());
  }
}

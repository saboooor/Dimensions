package me.xxastaspastaxx.dimensions.completePortal;

import static me.xxastaspastaxx.dimensions.customportal.CustomPortalDestroyCause.PLUGIN;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalIgniteCause;
import me.xxastaspastaxx.dimensions.events.CustomPortalBreakEvent;
import org.bukkit.Bukkit;
import org.bukkit.plugin.PluginManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

class PortalRemovalTest {
  private final PluginManager events = mock(PluginManager.class);
  private final CompletePortal portal = mock(CompletePortal.class);
  private CompletePortalManager manager;
  private MockedStatic<Bukkit> bukkit;

  @BeforeEach
  void register() {
    try (var loader = mockConstruction(CompletePortalLoader.class)) {
      manager = new CompletePortalManager(null);
    }
    bukkit = mockStatic(Bukkit.class);
    bukkit.when(Bukkit::getPluginManager).thenReturn(events);
    var type = mock(CustomPortal.class);
    when(type.isEnabled()).thenReturn(true);
    when(portal.getCustomPortal()).thenReturn(type);
    when(portal.getPortalGeometry()).thenReturn(mock(PortalGeometry.class));
    manager.createNew(portal, null, CustomPortalIgniteCause.LOAD_PORTAL, null);
  }

  @AfterEach
  void close() {
    bukkit.close();
  }

  @Test
  void lateExpiryCannotFireAnotherBreakOrDestroyANewLink() {
    var previous = mock(CompletePortal.class);
    when(portal.getLinkedPortal()).thenReturn(previous);
    when(previous.getLinkedPortal()).thenReturn(mock(CompletePortal.class));
    assertTrue(manager.removePortal(portal, PLUGIN, null));
    assertFalse(manager.removePortal(portal, PLUGIN, null));
    verify(events).callEvent(any(CustomPortalBreakEvent.class));
    verify(portal).destroy(null);
    verify(previous, never()).unlinkPortal();
  }

  @Test
  void cancellingAReentrantBreakAllowsAnotherAttempt() {
    var peer = mock(CompletePortal.class);
    when(portal.getLinkedPortal()).thenReturn(peer);
    when(peer.getLinkedPortal()).thenReturn(portal);
    doAnswer(
            call -> {
              CustomPortalBreakEvent event = call.getArgument(0);
              assertFalse(manager.removePortal(portal, PLUGIN, null));
              event.setCancelled(true);
              return null;
            })
        .doNothing()
        .when(events)
        .callEvent(any(CustomPortalBreakEvent.class));
    assertFalse(manager.removePortal(portal, PLUGIN, null));
    assertTrue(manager.getCompletePortals().contains(portal));
    verify(portal, never()).destroy(null);
    verify(peer, never()).unlinkPortal();
    assertTrue(manager.removePortal(portal, PLUGIN, null));
    verify(peer).unlinkPortal();
    verify(portal).destroy(null);
  }
}

package me.xxastaspastaxx.dimensions.completePortal;

import static me.xxastaspastaxx.dimensions.customportal.CustomPortalIgniteCause.LOAD_PORTAL;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalIgniteCause;
import me.xxastaspastaxx.dimensions.events.CustomPortalIgniteEvent;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.plugin.PluginManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

class PortalRegistrationTest {
  private final PluginManager events = mock(PluginManager.class);
  private final CompletePortal portal = mock(CompletePortal.class);
  private CompletePortalManager manager;
  private MockedStatic<Bukkit> bukkit;

  @BeforeEach
  void setUp() {
    try (var loader = mockConstruction(CompletePortalLoader.class)) {
      manager = new CompletePortalManager(null);
    }
    bukkit = mockStatic(Bukkit.class);
    bukkit.when(Bukkit::getPluginManager).thenReturn(events);
    var type = mock(CustomPortal.class);
    when(type.isEnabled()).thenReturn(true);
    when(portal.getCustomPortal()).thenReturn(type);
    when(portal.getPortalGeometry()).thenReturn(mock(PortalGeometry.class));
  }

  @AfterEach
  void close() {
    DimensionsAddon.resetOptions();
    bukkit.close();
  }

  private CompletePortal register() {
    return manager.createNew(portal, null, LOAD_PORTAL, null);
  }

  @Test
  void ignitionUsesTheSelectedEntrancesOwnSound() {
    var world = mock(World.class);
    var location = new Location(world, 1, 64, 2);
    when(portal.getCenter()).thenReturn(location);
    DimensionsAddon.setOption(portal.getCustomPortal(), "igniteSound", "none");
    DimensionsAddon.setOption(portal, "igniteSound", "example:portal.splash");
    assertSame(portal, manager.createNew(portal, null, CustomPortalIgniteCause.PLUGIN, null));
    verify(world).playSound(location, "example:portal.splash", 1f, 1f);
  }

  @Test
  void recursiveAndRepeatedIgnitionsRegisterAndFillOnce() {
    doAnswer(
            invocation -> {
              assertNull(register());
              return null;
            })
        .doNothing()
        .when(events)
        .callEvent(any(CustomPortalIgniteEvent.class));
    assertSame(portal, register());
    assertNull(register());
    assertEquals(List.of(portal), manager.getCompletePortals());
    verify(events).callEvent(any(CustomPortalIgniteEvent.class));
    verify(portal).fill(null);
  }

  @Test
  void invalidAndCancelledReplacementsLeaveTheOriginalAvailableForRetry() {
    var incomplete = mock(CompletePortal.class);
    var type = portal.getCustomPortal();
    when(incomplete.getCustomPortal()).thenReturn(type);
    doAnswer(
            i -> {
              i.<CustomPortalIgniteEvent>getArgument(0).replaceCompletePortal(null);
              return null;
            })
        .doAnswer(
            i -> {
              i.<CustomPortalIgniteEvent>getArgument(0).replaceCompletePortal(incomplete);
              return null;
            })
        .doAnswer(
            i -> {
              i.<CustomPortalIgniteEvent>getArgument(0).setCancelled(true);
              return null;
            })
        .doNothing()
        .when(events)
        .callEvent(any(CustomPortalIgniteEvent.class));
    assertNull(register());
    assertNull(register());
    assertNull(register());
    assertTrue(manager.getCompletePortals().isEmpty());
    assertSame(portal, register());
    verify(incomplete, never()).fill(null);
  }

  @Test
  void failedFillDoesNotLeaveAnExtraCopyBesideAPendingRestore() {
    var failure = new IllegalStateException("could not schedule");
    var cleanup = new IllegalStateException("could not destroy");
    doThrow(failure).when(portal).fill(null);
    doThrow(cleanup).when(portal).destroy(null);
    assertSame(failure, assertThrows(IllegalStateException.class, this::register));
    assertTrue(manager.getCompletePortals().isEmpty());
    assertArrayEquals(new Throwable[] {cleanup}, failure.getSuppressed());
  }
}

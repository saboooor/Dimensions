package me.xxastaspastaxx.dimensions.listener;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortalManager;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.plugin.PluginManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

class PortalListenerTest {
  private final Player player = mock(Player.class);
  private final CompletePortalManager manager = mock(CompletePortalManager.class);
  private final CompletePortal portal = mock(CompletePortal.class);
  private final Location location = new Location(mock(World.class), 2, 65, 1);
  private MockedStatic<Bukkit> bukkit;
  private MockedStatic<Dimensions> dimensions;
  private PortalListener listener;

  @BeforeEach
  void setUp() {
    bukkit = mockStatic(Bukkit.class);
    dimensions = mockStatic(Dimensions.class);
    dimensions.when(Dimensions::getCompletePortalManager).thenReturn(manager);
    var plugin = mock(Dimensions.class);
    when(plugin.getLogger()).thenReturn(mock(Logger.class));
    bukkit.when(Bukkit::getPluginManager).thenReturn(mock(PluginManager.class));
    listener = new PortalListener(plugin);
  }

  @AfterEach
  void tearDown() {
    dimensions.close();
    bukkit.close();
  }

  @Test
  void quitReleasesTheOriginAndAnyPendingDestination() {
    var exit = mock(CompletePortal.class);
    when(manager.getCompletePortals()).thenReturn(new ArrayList<>(List.of(portal, exit)));
    listener.clicked.put(player, System.currentTimeMillis());
    var event = mock(PlayerQuitEvent.class);
    when(event.getPlayer()).thenReturn(player);
    listener.onQuit(event);
    verify(portal).removeFromHold(player);
    verify(exit).removeFromHold(player);
    assertTrue(listener.clicked.isEmpty());
  }

  @Test
  void deathCancelsTravelAndRespawnHoldsOnlyTheNewPortal() {
    var exit = mock(CompletePortal.class);
    when(manager.getCompletePortals()).thenReturn(new ArrayList<>(List.of(portal)));
    var death = mock(PlayerDeathEvent.class);
    when(death.getEntity()).thenReturn(player);
    listener.onDeath(death);
    verify(portal).removeFromHold(player);
    var respawn = mock(PlayerRespawnEvent.class);
    when(respawn.getPlayer()).thenReturn(player);
    when(respawn.getRespawnLocation()).thenReturn(location);
    when(manager.getCompletePortal(location, false, false)).thenReturn(exit);
    listener.onRespawn(respawn);
    verify(exit).pushToHold(player);
    verify(portal, never()).pushToHold(player);
  }

  @Test
  void cancelledMovementDoesNotStartOrReleaseTravel() throws ReflectiveOperationException {
    var walk = PortalListener.class.getMethod("onPlayerWalk", PlayerMoveEvent.class);
    var teleport = PortalListener.class.getMethod("onPortalTeleport", PlayerTeleportEvent.class);
    for (var method : List.of(walk, teleport)) {
      var handler = method.getAnnotation(EventHandler.class);
      assertTrue(handler.ignoreCancelled());
      assertEquals(EventPriority.MONITOR, handler.priority());
    }
  }
}

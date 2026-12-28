package me.xxastaspastaxx.dimensions.addons.proxy;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.ArrayList;
import java.util.function.Consumer;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsScheduler;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortalManager;
import me.xxastaspastaxx.dimensions.completePortal.PortalGeometry;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.events.CustomPortalUseEvent;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.messaging.Messenger;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

class ProxyArrivalTest {
  private final DimensionsProxy addon = new DimensionsProxy();
  private final CompletePortal origin = mock(CompletePortal.class);
  private final CompletePortal exit = mock(CompletePortal.class);
  private final Player player = mock(Player.class);
  private final World world = mock(World.class);
  private final Location target = new Location(world, 2, 80, -3);
  private final ArrayList<Consumer<Boolean>> results = new ArrayList<>();
  private static final String REMOTE = "hub, overworld, 8, 60, 4";

  private CustomPortalUseEvent arrival() {
    DimensionsAddon.setOption(origin, "bungeeServer", true);
    when(origin.getTag("bungeeTemp")).thenReturn(REMOTE);
    when(origin.getDestinationLocation(null, null)).thenReturn(target);
    var event = new CustomPortalUseEvent(origin, player, null, results);
    addon.onPortalUse(event);
    addon.postPortalUse(event);
    return event;
  }

  @Test
  void quotedProxyFlagsDoNotTurnRemotePortalsIntoLocalOnes() {
    var type = mock(CustomPortal.class);
    var config = new YamlConfiguration();
    config.set("Addon.Bungee.Enable", "TrUe");
    config.set("Addon.Bungee.DestWorld", "lobby");
    addon.registerPortal(config, type);
    assertEquals(true, DimensionsAddon.getOption(type, "bungeeServer"));
    assertEquals("lobby", DimensionsAddon.getOption(type, "bungeeTPWorld"));
  }

  @Test
  void failedArrivalDoesNotBuildSynchronouslyOrPublishALink() {
    var event = arrival();
    assertEquals(target, event.getDestinationOverride());
    assertFalse(event.shouldLinkDestination());
    event.setDestinationPortal(exit);
    results.getFirst().accept(false);
    verify(origin, never()).getDestinationPortal(anyBoolean(), any(), any());
    verifyNoInteractions(exit, player);
  }

  @Test
  void publishesTheResolvedExitOnThePlayerSchedulerOnlyAfterSuccess() {
    try (var bukkit = mockStatic(Bukkit.class);
        var dimensions = mockStatic(Dimensions.class);
        var scheduler = mockStatic(DimensionsScheduler.class)) {
      var server = mock(Server.class);
      bukkit.when(Bukkit::getServer).thenReturn(server);
      bukkit.when(Bukkit::getPluginManager).thenReturn(mock(PluginManager.class));
      when(server.getMessenger()).thenReturn(mock(Messenger.class));
      var plugin = mock(Dimensions.class);
      addon.onEnable(plugin);
      var manager = mock(CompletePortalManager.class);
      dimensions.when(Dimensions::getCompletePortalManager).thenReturn(manager);
      when(manager.getCompletePortal(target, false, false)).thenReturn(exit);
      when(exit.getCenter()).thenReturn(target);
      when(exit.getWorld()).thenReturn(world);
      when(world.getName()).thenReturn("end");
      var geometry = mock(PortalGeometry.class);
      when(geometry.getCenter()).thenReturn(new Vector(2, 80, -3));
      when(exit.getPortalGeometry()).thenReturn(geometry);
      when(player.isOnline()).thenReturn(true);
      var scheduled = new ArrayList<Runnable>();
      scheduler
          .when(
              () ->
                  DimensionsScheduler.runEntityDelayed(
                      eq(player), eq(plugin), any(), any(), eq(1L)))
          .thenAnswer(
              i -> {
                scheduled.add(i.getArgument(2));
                return null;
              });
      var event = arrival();
      event.setDestinationPortal(exit);
      results.getFirst().accept(true);
      verify(exit, never()).setTag(any(), any());
      scheduled.getFirst().run();
      verify(player).sendPluginMessage(eq(plugin), eq("dimensions:addons"), any());
      verify(exit).setTag("bungeeLink", REMOTE);
      verify(exit).setLinkedPortal(exit);
    }
  }
}

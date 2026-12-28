package me.xxastaspastaxx.dimensions.addons.dimensionsbungee;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.google.common.io.ByteStreams;
import java.util.List;
import java.util.UUID;
import me.xxastaspastaxx.dimensions.addons.routing.PortalRoutes;
import net.md_5.bungee.api.Callback;
import net.md_5.bungee.api.ProxyServer;
import net.md_5.bungee.api.config.ServerInfo;
import net.md_5.bungee.api.connection.ProxiedPlayer;
import net.md_5.bungee.api.connection.Server;
import net.md_5.bungee.api.event.PlayerDisconnectEvent;
import net.md_5.bungee.api.event.PluginMessageEvent;
import net.md_5.bungee.api.event.ServerSwitchEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class BungeeTransferTest {
  private final DimensionsBungee plugin = mock(DimensionsBungee.class);
  private final PortalManager listener =
      new PortalManager(
          plugin, PortalRoutes.parse("main", List.of("gate->nether"), message -> fail(message)));
  private final Server source = mock(Server.class);
  private final Server target = mock(Server.class);
  private final ProxiedPlayer player = mock(ProxiedPlayer.class);
  private final ServerInfo from = mock(ServerInfo.class);
  private final ServerInfo to = mock(ServerInfo.class);
  private Callback<Boolean> callback;

  @BeforeEach
  void setUp() {
    var proxy = mock(ProxyServer.class);
    when(plugin.getProxy()).thenReturn(proxy);
    when(proxy.getServerInfo("nether")).thenReturn(to);
    when(from.getName()).thenReturn("main");
    when(to.getName()).thenReturn("nether");
    when(source.getInfo()).thenReturn(from);
    when(target.getInfo()).thenReturn(to);
    when(player.getUniqueId()).thenReturn(UUID.randomUUID());
    when(player.getServer()).thenReturn(target);
    doAnswer(
            i -> {
              callback = i.getArgument(1);
              return null;
            })
        .when(player)
        .connect(eq(to), org.mockito.ArgumentMatchers.<Callback<Boolean>>any());
  }

  private void use() {
    var data = ByteStreams.newDataOutput();
    for (var field :
        List.of(
            "UsePortal",
            player.getUniqueId().toString(),
            "gate",
            "null",
            "fill, world, 1, 2, 3",
            "0,1,3",
            "4,6,3")) data.writeUTF(field);
    var event = new PluginMessageEvent(source, player, "dimensions:addons", data.toByteArray());
    listener.onPluginMessage(event);
    assertTrue(event.isCancelled());
  }

  @Test
  void sendOnlyOnceOnTheActualServerSwitch() {
    use();
    callback.done(true, null);
    verify(target, never()).sendData(any(), any());
    listener.onServerSwitch(new ServerSwitchEvent(player, from));
    listener.onServerSwitch(new ServerSwitchEvent(player, from));
    verify(target).sendData(eq("dimensions:addons"), any());
  }

  @Test
  void failureDisconnectAndRedirectDiscardThePendingTrip() {
    use();
    callback.done(null, new IllegalStateException("offline"));
    listener.onServerSwitch(new ServerSwitchEvent(player, from));
    use();
    listener.onDisconnect(new PlayerDisconnectEvent(player));
    listener.onServerSwitch(new ServerSwitchEvent(player, from));
    use();
    when(player.getServer()).thenReturn(source);
    listener.onServerSwitch(new ServerSwitchEvent(player, from));
    verify(source, never()).sendData(any(), any());
    verify(target, never()).sendData(any(), any());
  }
}

package me.xxastaspastaxx.dimensions.addons.dimensionsvelocity;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.google.common.io.ByteStreams;
import com.velocitypowered.api.event.connection.PluginMessageEvent;
import com.velocitypowered.api.proxy.ConnectionRequestBuilder;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.ServerConnection;
import com.velocitypowered.api.proxy.server.RegisteredServer;
import com.velocitypowered.api.proxy.server.ServerInfo;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import me.xxastaspastaxx.dimensions.addons.routing.PortalRoutes;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.slf4j.Logger;

class VelocityTransferTest {
  private final ProxyServer proxy = mock(ProxyServer.class);
  private final DimensionsVelocity plugin =
      new DimensionsVelocity(proxy, mock(Logger.class), Path.of("."));
  private final PortalManager listener =
      new PortalManager(
          plugin, PortalRoutes.parse("lobby", List.of("gate->nether"), message -> fail(message)));
  private final ServerConnection source = mock(ServerConnection.class);
  private final ServerConnection current = mock(ServerConnection.class);
  private final Player player = mock(Player.class);
  private final RegisteredServer target = mock(RegisteredServer.class);
  private final ConnectionRequestBuilder request = mock(ConnectionRequestBuilder.class);
  private final CompletableFuture<ConnectionRequestBuilder.Result> transfer =
      new CompletableFuture<>();
  private final UUID id = UUID.randomUUID();

  @BeforeEach
  void setUp() {
    var info = mock(ServerInfo.class);
    when(info.getName()).thenReturn("lobby");
    when(source.getServerInfo()).thenReturn(info);
    when(source.getPlayer()).thenReturn(player);
    when(player.getUniqueId()).thenReturn(id);
    when(proxy.getServer("nether")).thenReturn(Optional.of(target));
    when(player.createConnectionRequest(target)).thenReturn(request);
    when(request.connect()).thenReturn(transfer);
    when(player.getCurrentServer()).thenReturn(Optional.of(current));
    when(current.getServer()).thenReturn(target);
  }

  private void send(String... fields) {
    var out = ByteStreams.newDataOutput();
    for (String field : fields) out.writeUTF(field);
    var event = new PluginMessageEvent(source, player, plugin.identifier, out.toByteArray());
    listener.onPluginMessage(event);
    assertFalse(event.getResult().isAllowed());
  }

  private void use() {
    send(
        "UsePortal", id.toString(), "gate", "null", "fill, world, 3, 66, -8", "1,64,-8", "5,69,-8");
  }

  @Test
  void aRejectedConnectionNeverQueuesAnArrival() {
    use();
    transfer.complete(mock(ConnectionRequestBuilder.Result.class));
    verify(player, never()).getCurrentServer();
    verify(target, never()).sendPluginMessage(any(), any());
  }

  @Test
  void aFailedConnectionDoesNotSendToTheTarget() {
    use();
    transfer.completeExceptionally(new IllegalStateException("offline"));
    verify(current, never()).sendPluginMessage(any(), any());
    verify(target, never()).sendPluginMessage(any(), any());
  }

  @Test
  void aSuccessfulTransferKeepsTheWireFormatAndRoutesThroughTheConnectedPlayer() {
    use();
    verify(current, never()).sendPluginMessage(any(), any());
    var accepted = mock(ConnectionRequestBuilder.Result.class);
    when(accepted.isSuccessful()).thenReturn(true);
    transfer.complete(accepted);
    var bytes = ArgumentCaptor.forClass(byte[].class);
    verify(current).sendPluginMessage(eq(plugin.identifier), bytes.capture());
    var response = ByteStreams.newDataInput(bytes.getValue());
    for (String field :
        List.of(
            "UsePortalSpigot",
            id.toString(),
            "gate",
            "null",
            "lobby, world, 3, 66, -8",
            "1,64,-8",
            "5,69,-8")) assertEquals(field, response.readUTF());
  }

  @Test
  void aTruncatedMessageOrMissingLinkCannotStartATransfer() {
    send("UsePortal", id.toString(), "gate", "null", "fill, world, 3, 66, -8", "1,64,-8");
    send(
        "UsePortal",
        id.toString(),
        "gate",
        "null",
        "fill, world, NaN, 66, -8",
        "1,64,-8",
        "5,69,-8");
    send("LinkPortal", "missing, world, 1, 64, 1", "fill, world, 2, 64, 2");
    verify(player, never()).createConnectionRequest(any());
  }
}

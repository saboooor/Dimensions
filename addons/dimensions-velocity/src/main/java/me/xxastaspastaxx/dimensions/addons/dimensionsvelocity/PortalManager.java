package me.xxastaspastaxx.dimensions.addons.dimensionsvelocity;

import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.PluginMessageEvent;
import com.velocitypowered.api.proxy.ServerConnection;
import java.util.HashMap;
import me.xxastaspastaxx.dimensions.addons.routing.PortalMessage;
import me.xxastaspastaxx.dimensions.addons.routing.PortalRoutes;

public class PortalManager {

  private final PortalRoutes routes;
  private final DimensionsVelocity main;

  PortalManager(DimensionsVelocity main, PortalRoutes routes) {
    this.main = main;
    this.routes = routes;
  }

  public PortalManager(
      DimensionsVelocity main,
      String fallbackServer,
      HashMap<String, String> portals,
      HashMap<String, HashMap<String, String>> overridenPortals) {
    this(main, new PortalRoutes(fallbackServer, portals, overridenPortals));
  }

  @Subscribe
  public void onPluginMessage(PluginMessageEvent event) {
    if (!main.identifier.equals(event.getIdentifier())) return;
    event.setResult(PluginMessageEvent.ForwardResult.handled());
    if (!(event.getSource() instanceof ServerConnection connection)) return;
    var player = connection.getPlayer();
    var message =
        PortalMessage.read(
            event.getData(), connection.getServerInfo().getName(), player.getUniqueId(), routes);
    if (message == null) return;
    if (message.action() == PortalMessage.Action.UNLINK) {
      for (var server : main.server.getAllServers())
        server.sendPluginMessage(main.identifier, message.payload());
      return;
    }
    var target = main.server.getServer(message.destination()).orElse(null);
    if (target == null) return;
    if (message.action() == PortalMessage.Action.LINK) {
      target.sendPluginMessage(main.identifier, message.payload());
      return;
    }
    player
        .createConnectionRequest(target)
        .connect()
        .whenComplete(
            (result, error) -> {
              if (error != null || result == null || !result.isSuccessful()) return;
              player
                  .getCurrentServer()
                  .filter(current -> current.getServer().equals(target))
                  .ifPresent(
                      current -> current.sendPluginMessage(main.identifier, message.payload()));
            });
  }
}

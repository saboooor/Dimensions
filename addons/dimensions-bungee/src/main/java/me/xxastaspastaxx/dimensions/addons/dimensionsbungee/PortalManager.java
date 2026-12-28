package me.xxastaspastaxx.dimensions.addons.dimensionsbungee;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import java.util.HashMap;
import java.util.concurrent.TimeUnit;
import me.xxastaspastaxx.dimensions.addons.routing.PortalMessage;
import me.xxastaspastaxx.dimensions.addons.routing.PortalRoutes;
import net.md_5.bungee.api.connection.ProxiedPlayer;
import net.md_5.bungee.api.connection.Server;
import net.md_5.bungee.api.event.PlayerDisconnectEvent;
import net.md_5.bungee.api.event.PluginMessageEvent;
import net.md_5.bungee.api.event.ServerSwitchEvent;
import net.md_5.bungee.api.plugin.Listener;
import net.md_5.bungee.event.EventHandler;

public class PortalManager implements Listener {

  private static final String CHANNEL = "dimensions:addons";
  private final Cache<ProxiedPlayer, PortalMessage> pending =
      CacheBuilder.newBuilder().expireAfterWrite(30, TimeUnit.SECONDS).build();
  private final PortalRoutes routes;
  private final DimensionsBungee main;

  PortalManager(DimensionsBungee main, PortalRoutes routes) {
    this.main = main;
    this.routes = routes;
  }

  public PortalManager(
      DimensionsBungee main,
      String fallbackServer,
      HashMap<String, String> portals,
      HashMap<String, HashMap<String, String>> overridenPortals) {
    this(main, new PortalRoutes(fallbackServer, portals, overridenPortals));
  }

  @EventHandler
  public void onPluginMessage(PluginMessageEvent event) {
    if (!CHANNEL.equalsIgnoreCase(event.getTag()) || event.isCancelled()) return;
    event.setCancelled(true);
    if (!(event.getSender() instanceof Server source)
        || !(event.getReceiver() instanceof ProxiedPlayer player)) return;
    var message =
        PortalMessage.read(
            event.getData(), source.getInfo().getName(), player.getUniqueId(), routes);
    if (message == null) return;
    if (message.action() == PortalMessage.Action.UNLINK) {
      for (var server : main.getProxy().getServers().values())
        server.sendData(CHANNEL, message.payload(), true);
      return;
    }
    var target = main.getProxy().getServerInfo(message.destination());
    if (target == null) return;
    if (message.action() == PortalMessage.Action.LINK) {
      target.sendData(CHANNEL, message.payload(), true);
      return;
    }
    // A successful socket connection can precede the backend switch. Send only through the
    // player's actual server connection once Bungee has switched it.
    if (pending.asMap().putIfAbsent(player, message) != null) return;
    try {
      player.connect(
          target,
          (result, error) -> {
            if (error != null || !Boolean.TRUE.equals(result))
              pending.asMap().remove(player, message);
          });
    } catch (RuntimeException failure) {
      pending.asMap().remove(player, message);
      throw failure;
    }
  }

  @EventHandler
  public void onServerSwitch(ServerSwitchEvent event) {
    var player = event.getPlayer();
    var message = pending.asMap().remove(player);
    Server current = player.getServer();
    if (message != null
        && current != null
        && message.destination().equalsIgnoreCase(current.getInfo().getName())) {
      current.sendData(CHANNEL, message.payload());
    }
  }

  @EventHandler
  public void onDisconnect(PlayerDisconnectEvent event) {
    pending.invalidate(event.getPlayer());
  }
}

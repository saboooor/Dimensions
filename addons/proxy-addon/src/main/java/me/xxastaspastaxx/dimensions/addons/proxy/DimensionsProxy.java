package me.xxastaspastaxx.dimensions.addons.proxy;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.google.common.io.ByteArrayDataOutput;
import com.google.common.io.ByteStreams;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsDebbuger;
import me.xxastaspastaxx.dimensions.DimensionsScheduler;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddonPriority;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.completePortal.PortalFrame;
import me.xxastaspastaxx.dimensions.completePortal.PortalGeometry;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalIgniteCause;
import me.xxastaspastaxx.dimensions.customportal.PortalConfiguration;
import me.xxastaspastaxx.dimensions.events.CustomPortalBreakEvent;
import me.xxastaspastaxx.dimensions.events.CustomPortalIgniteEvent;
import me.xxastaspastaxx.dimensions.events.CustomPortalUseEvent;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.messaging.PluginMessageListener;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

public class DimensionsProxy extends DimensionsAddon implements PluginMessageListener, Listener {

  private Plugin pl;
  private volatile boolean active;
  private final Cache<UUID, CompletePortal> queue =
      CacheBuilder.newBuilder().expireAfterWrite(30, TimeUnit.SECONDS).build();

  public DimensionsProxy() {
    super("DimensionsProxyAddon", "4.0.0", "Bungee portals", DimensionsAddonPriority.NORMAL);
  }

  @Override
  public void onEnable(Dimensions pl) {
    this.pl = pl;
    active = true;

    Bukkit.getServer().getMessenger().registerOutgoingPluginChannel(pl, "dimensions:addons");
    Bukkit.getServer().getMessenger().registerIncomingPluginChannel(pl, "dimensions:addons", this);

    Bukkit.getPluginManager().registerEvents(this, pl);
  }

  @Override
  public void onDisable() {
    active = false;
    queue.invalidateAll();
    Bukkit.getServer().getMessenger().unregisterOutgoingPluginChannel(pl, "dimensions:addons");
    Bukkit.getServer()
        .getMessenger()
        .unregisterIncomingPluginChannel(pl, "dimensions:addons", this);
  }

  @EventHandler
  public void onPlayerJoin(PlayerJoinEvent e) {
    deliver(e.getPlayer());
  }

  private void deliver(Player player) {
    CompletePortal portal = queue.asMap().remove(player.getUniqueId());
    if (portal != null && Bukkit.getWorld(portal.getWorld().getName()) == portal.getWorld())
      portal.handleEntityImmediately(player);
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
  public void onPortalIgnite(CustomPortalIgniteEvent e) {
    if (e.getCause() == CustomPortalIgniteCause.LOAD_PORTAL
        && e.getCompletePortal().getTag("bungeeLink") != null)
      e.getCompletePortal().setLinkedPortal(e.getCompletePortal()); // bungee fix
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
  public void onPortalDestroy(CustomPortalBreakEvent e) {
    if (!(e.getDestroyer() instanceof Player)) return;
    CompletePortal complete = e.getCompletePortal();
    CustomPortal portal = complete.getCustomPortal();
    if (getOption(complete, "bungeeServer") == null)
      return; // If the portal does not have the addon enable, we skip

    ByteArrayDataOutput out = ByteStreams.newDataOutput();
    out.writeUTF("UnlinkPortal");
    out.writeUTF(portal.getPortalId()); // portal name
    out.writeUTF(
        (new BungeeLocation(
                "fill", complete.getWorld().getName(), complete.getPortalGeometry().getCenter()))
            .toString());

    ((Player) e.getDestroyer()).sendPluginMessage(pl, "dimensions:addons", out.toByteArray());
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
  public void onPortalUse(CustomPortalUseEvent e) {
    if (!(e.getEntity() instanceof Player player) || e.isTeleportDisabled()) return;
    CompletePortal origin = e.getCompletePortal();
    if (getOption(origin, "bungeeServer") == null) return;
    if (!(origin.getTag("bungeeTemp") instanceof String remote)) {
      e.setDestinationPortal(origin);
      return;
    }

    // An incoming portal exists for one trip only. Never bind a real portal to it.
    if (e.getDestinationPortal() != null) origin.setLinkedPortal(e.getDestinationPortal());
    else e.setDestinationLocation(origin.getDestinationLocation(null, null), false);

    e.onTeleportResult(
        success -> {
          CompletePortal exit = e.getDestinationPortal();
          if (!success || exit == null || !active || exit.getTag("bungeeLink") != null) return;
          DimensionsScheduler.runEntityDelayed(
              player, pl, () -> linkArrival(player, exit, remote), () -> {}, 1);
        });
  }

  private void linkArrival(Player player, CompletePortal exit, String remote) {
    if (!active
        || !player.isOnline()
        || exit.getTag("bungeeLink") != null
        || Dimensions.getCompletePortalManager().getCompletePortal(exit.getCenter(), false, false)
            != exit) return;
    ByteArrayDataOutput out = ByteStreams.newDataOutput();
    out.writeUTF("LinkPortal");
    out.writeUTF(remote);
    out.writeUTF(
        new BungeeLocation("fill", exit.getWorld().getName(), exit.getPortalGeometry().getCenter())
            .toString());
    player.sendPluginMessage(pl, "dimensions:addons", out.toByteArray());
    exit.setTag("bungeeLink", remote);
    if (exit.getLinkedPortal() == null) exit.setLinkedPortal(exit);
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
  public void postPortalUse(CustomPortalUseEvent e) {
    if (!(e.getEntity() instanceof Player player) || e.isTeleportDisabled()) return;
    CompletePortal complete = e.getCompletePortal();
    if (getOption(complete, "bungeeServer") == null || complete.getTag("bungeeTemp") != null)
      return;
    CustomPortal portal = complete.getCustomPortal();

    // If the portal has a tag telling it in what server to travel, travel there, if not, go to the
    // destination server.
    BungeeLocation link = null;
    Object destOBJ2 = complete.getTag("bungeeLink");
    if (destOBJ2 instanceof String encoded) {
      try {
        link = BungeeLocation.parseBungeeLocation(encoded);
      } catch (IllegalArgumentException malformed) {
        DimensionsDebbuger.DEBUG.print("Ignoring invalid saved proxy link", complete.getCenter());
      }
    }

    // Tell the bungee plugin to figure the destination server and send the player at the portal
    // position.
    ByteArrayDataOutput out = ByteStreams.newDataOutput();
    out.writeUTF("UsePortal");
    PortalGeometry v = complete.getPortalGeometry();
    out.writeUTF(player.getUniqueId().toString()); // player uuid
    out.writeUTF(portal.getPortalId()); // portal name
    out.writeUTF(link + ""); // Overwrite destination server
    out.writeUTF(
        (new BungeeLocation("fill", complete.getWorld().getName(), v.getCenter())).toString());

    // We send the portal geometry data
    out.writeUTF(v.getMin().toString());
    out.writeUTF(v.getMax().toString());
    // portal geometry data ^^

    player.sendPluginMessage(pl, "dimensions:addons", out.toByteArray());
    e.disableTeleport();
    if (!player.hasPotionEffect(PotionEffectType.BLINDNESS))
      PotionEffectType.BLINDNESS.createEffect(5, 1).apply(player);
  }

  @Override
  public void onPluginMessageReceived(String channel, Player player, byte[] message) {
    if (!"dimensions:addons".equals(channel)) return;
    try (var in = new DataInputStream(new ByteArrayInputStream(message))) {
      switch (in.readUTF()) {
        case "UsePortalSpigot" -> receiveTrip(in);
        case "UnlinkPortal" -> {
          CustomPortal type = Dimensions.getCustomPortalManager().getCustomPortal(in.readUTF());
          if (type == null || getOption(type, "bungeeServer") == null) return;
          String location = in.readUTF();
          for (CompletePortal portal :
              Dimensions.getCompletePortalManager().getCompletePortals(type)) {
            if (!location.equals(portal.getTag("bungeeLink"))) continue;
            portal.setTag("bungeeLink", null);
            if (portal.getLinkedPortal() == portal) portal.unlinkPortal();
          }
        }
        case "LinkPortal" -> {
          BungeeLocation source = BungeeLocation.parseBungeeLocation(in.readUTF());
          BungeeLocation destination = BungeeLocation.parseBungeeLocation(in.readUTF());
          World world = Bukkit.getWorld(source.getWorld());
          if (world == null) return;
          var portal =
              Dimensions.getCompletePortalManager()
                  .getCompletePortal(source.toLocation(world), true, true);
          if (portal != null && getOption(portal, "bungeeServer") != null) {
            portal.setTag("bungeeLink", destination.toString());
            if (portal.getLinkedPortal() == null) portal.setLinkedPortal(portal);
          }
        }
      }
    } catch (IOException | IllegalArgumentException malformed) {
      DimensionsDebbuger.DEBUG.print(
          "Ignoring invalid proxy portal message", malformed.getMessage());
    }
  }

  private void receiveTrip(DataInputStream in) throws IOException {
    UUID id = UUID.fromString(in.readUTF());
    CustomPortal type = Dimensions.getCustomPortalManager().getCustomPortal(in.readUTF());
    if (type == null || !type.isEnabled() || getOption(type, "bungeeServer") == null) return;
    String override = in.readUTF();
    BungeeLocation force =
        "null".equals(override) ? null : BungeeLocation.parseBungeeLocation(override);
    BungeeLocation source = BungeeLocation.parseBungeeLocation(in.readUTF());
    Vector min = corner(in.readUTF());
    Vector max = corner(in.readUTF());
    if (!validFrame(type, min, max)) return;
    String worldName = force == null ? (String) getOption(type, "bungeeTPWorld") : force.getWorld();
    if (worldName == null) return;
    World world = Bukkit.getWorld(worldName);
    if (world == null) return;
    PortalGeometry geometry = PortalGeometry.getPortalGeometry(type).createGeometry(min, max);
    var arrival = new CompletePortal(type, world, geometry);
    arrival.setTag("bungeeTemp", source.toString());
    Location forced = force == null ? null : force.toLocation(world);
    arrival.setDestinationOverride(world.getName(), forced == null ? null : forced.toVector());
    if (forced != null) {
      var linked = Dimensions.getCompletePortalManager().getCompletePortal(forced, true, true);
      if (linked != null && linked.getCustomPortal() == type) arrival.setLinkedPortal(linked);
    }

    // Publish first, then recheck the player. Either the join event or this call wins removal.
    queue.put(id, arrival);
    Player player = Bukkit.getPlayer(id);
    if (player != null && player.isOnline()) deliver(player);
  }

  private static Vector corner(String value) {
    String[] parts = value.split(",", -1);
    if (parts.length != 3) throw new IllegalArgumentException("Invalid portal corner");
    Vector result =
        new Vector(
            Double.parseDouble(parts[0]),
            Double.parseDouble(parts[1]),
            Double.parseDouble(parts[2]));
    if (result.getX() != result.getBlockX()
        || result.getY() != result.getBlockY()
        || result.getZ() != result.getBlockZ())
      throw new IllegalArgumentException("Expected block coordinates");
    return result;
  }

  static boolean validFrame(CustomPortal type, Vector min, Vector max) {
    if (!PortalFrame.fits(type, max.clone().subtract(min))) return false;
    Object orientation = getOption(type, "horizontalPortal");
    boolean flat = min.getY() == max.getY();
    return "both".equals(orientation) || flat == "true".equals(orientation);
  }

  @Override
  public void registerPortal(YamlConfiguration portalConfig, CustomPortal portal) {

    if (!PortalConfiguration.flag(portalConfig, "Addon.Bungee.Enable", false)) return;

    setOption(portal, "bungeeServer", true);
    setOption(portal, "bungeeTPWorld", portalConfig.getString("Addon.Bungee.DestWorld", "world"));

    return;
  }
}

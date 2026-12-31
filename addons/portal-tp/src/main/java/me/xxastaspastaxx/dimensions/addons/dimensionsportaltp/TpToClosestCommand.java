package me.xxastaspastaxx.dimensions.addons.dimensionsportaltp;

import java.util.logging.Level;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsScheduler;
import me.xxastaspastaxx.dimensions.commands.DimensionsCommand;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortalManager;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class TpToClosestCommand extends DimensionsCommand {

  DimensionsPortalTp main;

  public TpToClosestCommand(
      String command,
      String args,
      String[] aliases,
      String description,
      String permission,
      boolean adminCommand,
      DimensionsPortalTp main) {
    super(command, args, aliases, description, permission, adminCommand);
    this.main = main;
  }

  @Override
  public void execute(CommandSender sender, String[] args) {
    if (args.length < 2 || args.length > 3) {
      sender.sendMessage("§7[§cDimensions§7] §cPlease use /dim TpToClosest <portalName> [player]");
      return;
    }
    CustomPortal customPortal = Dimensions.getCustomPortalManager().getCustomPortal(args[1]);
    if (customPortal == null) {
      sender.sendMessage("§7[§cDimensions§7] §cCould not find specified portal");
      return;
    }

    Player targetPlayer =
        args.length == 3
            ? Bukkit.getPlayerExact(args[2])
            : (sender instanceof Player ? (Player) sender : null);
    if (targetPlayer == null) {
      sender.sendMessage("§7[§cDimensions§7] §cCould not find player");
      return;
    }

    var trip =
        new Trip(
            Dimensions.getInstance(), Dimensions.getCompletePortalManager(), sender, targetPlayer);
    trip.onTarget(() -> trip.start(customPortal));
  }

  private record Trip(
      Dimensions plugin, CompletePortalManager manager, CommandSender sender, Player player) {
    private void start(CustomPortal type) {
      CompletePortal portal = manager.getNearestPortal(player.getLocation(), type);
      if (portal == null) {
        report("Could not find a portal.");
        return;
      }
      load(portal, 0);
    }

    private boolean available(CompletePortal portal) {
      if (manager == Dimensions.getCompletePortalManager()
          && manager.isRegistered(portal)
          && !portal.isBroken()
          && Bukkit.getWorld(portal.getWorld().getName()) == portal.getWorld()) return true;
      report("The portal is no longer available.");
      return false;
    }

    private void load(CompletePortal portal, int attempt) {
      if (!available(portal)) return;
      Location column = PortalLanding.column(portal, attempt);
      if (column == null) {
        report("Could not find a clear landing next to the portal.");
        return;
      }
      if (!column.getWorld().getWorldBorder().isInside(column)) {
        load(portal, attempt + 1);
        return;
      }
      column
          .getWorld()
          .getChunkAtAsync(column, false)
          .thenAccept(
              chunk -> {
                if (!available(portal)) return;
                if (chunk == null) {
                  load(portal, attempt + 1);
                  return;
                }
                DimensionsScheduler.run(
                    plugin, column, () -> checked(() -> inspect(portal, column, attempt)));
              })
          .exceptionally(this::failed);
    }

    private void inspect(CompletePortal portal, Location column, int attempt) {
      if (!available(portal)) return;
      Location landing = PortalLanding.find(column, manager);
      if (landing == null) load(portal, attempt + 1);
      else onTarget(() -> teleport(portal, landing));
    }

    private void teleport(CompletePortal portal, Location landing) {
      if (!available(portal)) return;
      if (player.getWorld() != landing.getWorld()) {
        report("The player has changed worlds.");
        return;
      }
      if (!landing.getWorld().getWorldBorder().isInside(landing)) {
        report("The landing is now outside the world border.");
        return;
      }
      Location current = player.getLocation();
      landing.setYaw(current.getYaw());
      landing.setPitch(current.getPitch());
      player
          .teleportAsync(landing)
          .thenAccept(
              success -> {
                if (!Boolean.TRUE.equals(success)) report("Teleport cancelled.");
              })
          .exceptionally(this::failed);
    }

    private void onTarget(Runnable task) {
      Runnable offline = () -> report("The player is no longer online.");
      Runnable run =
          () ->
              checked(
                  () -> {
                    if (player.isOnline()) task.run();
                    else offline.run();
                  });
      if (Bukkit.isOwnedByCurrentRegion(player)) run.run();
      else if (DimensionsScheduler.runEntityDelayed(player, plugin, run, offline, 1) == null)
        offline.run();
    }

    private void checked(Runnable task) {
      try {
        task.run();
      } catch (RuntimeException error) {
        failed(error);
      }
    }

    private Void failed(Throwable error) {
      plugin.getLogger().log(Level.WARNING, "Could not teleport to the nearest portal", error);
      report("Teleport failed. Check the server log.");
      return null;
    }

    private void report(String text) {
      Runnable send = () -> sender.sendMessage("§7[§cDimensions§7] §c" + text);
      if (sender instanceof Player admin) DimensionsScheduler.runOnEntity(admin, plugin, send);
      else send.run();
    }
  }
}

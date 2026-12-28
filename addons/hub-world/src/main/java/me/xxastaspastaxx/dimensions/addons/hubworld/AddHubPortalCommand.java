package me.xxastaspastaxx.dimensions.addons.hubworld;

import java.util.List;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsUtils;
import me.xxastaspastaxx.dimensions.commands.DimensionsCommand;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class AddHubPortalCommand extends DimensionsCommand {

  DimensionsHubWorld main;

  public AddHubPortalCommand(
      String command,
      String args,
      String[] aliases,
      String description,
      String permission,
      boolean adminCommand,
      DimensionsHubWorld main) {
    super(command, args, aliases, description, permission, adminCommand);
    this.main = main;
  }

  @Override
  public void execute(CommandSender sender, String[] args) {

    if (!(sender instanceof Player)) return;

    CompletePortal compl = null;
    List<Block> los = ((Player) sender).getLineOfSight(null, 5);
    for (Block block : los) {
      if ((compl =
              Dimensions.getCompletePortalManager()
                  .getCompletePortal(block.getLocation(), false, false))
          != null) break;
    }
    if (compl == null) {
      sender.sendMessage("§7[§cDimensions§7]§a No portal found");
      return;
    }

    String location = DimensionsUtils.locationToString(compl.getCenter(), ",");
    if (editPortalConfiguration(
        sender,
        main.getPortalConfig(compl.getCustomPortal()),
        config -> {
          String path = "Addon.Hub.Portals.List";
          List<String> hubs = config.getStringList(path);
          if (!hubs.contains(location)) hubs.add(location);
          config.set(path, hubs);
        })) {
      sender.sendMessage(
          "§7[§cDimensions§7] §aHub location saved. Use /dim reload to apply changes.");
    }
  }
}

package me.xxastaspastaxx.dimensions.commands;

import java.util.List;
import me.xxastaspastaxx.dimensions.Dimensions;
import org.bukkit.command.CommandSender;

public class PermissionsCommand extends DimensionsCommand {

  public PermissionsCommand(
      String command,
      String args,
      String[] aliases,
      String description,
      String permission,
      boolean adminCommand) {
    super(command, args, aliases, description, permission, adminCommand);
  }

  @Override
  public void execute(CommandSender sender, String[] args) {
    CommandListing.send(sender, args, Dimensions.getCommandManager().getCommands(), true);
  }

  @Override
  public List<String> onTabComplete(CommandSender sender, String[] args) {
    return CommandListing.complete(args, Dimensions.getCommandManager().getCommands(), true);
  }
}

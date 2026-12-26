package me.xxastaspastaxx.dimensions.commands;

import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.settings.DimensionsSettings;
import net.kyori.adventure.text.Component;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class InfoCommand extends DimensionsCommand {

  public InfoCommand(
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

    if (DimensionsSettings.showPortalsToPlayers && sender instanceof Player player) {
      Dimensions.getCreatePortalManager().handle(player);
    } else {
      sender.sendMessage(
          DimensionsSettings.getPrefix()
              .append(
                  Component.text(
                      "Version " + Dimensions.getInstance().getPluginMeta().getVersion())));
    }
  }
}

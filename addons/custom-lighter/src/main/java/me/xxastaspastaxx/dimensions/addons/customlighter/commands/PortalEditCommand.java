package me.xxastaspastaxx.dimensions.addons.customlighter.commands;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.addons.customlighter.DimensionsCustomLighter;
import me.xxastaspastaxx.dimensions.commands.DimensionsCommand;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

abstract class PortalEditCommand extends DimensionsCommand {
  final DimensionsCustomLighter main;

  PortalEditCommand(
      String command,
      String args,
      String[] aliases,
      String description,
      String permission,
      boolean adminCommand,
      DimensionsCustomLighter main) {
    super(command, args, aliases, description, permission, adminCommand);
    this.main = main;
  }

  @Override
  public void execute(CommandSender sender, String[] args) {
    if (!(sender instanceof Player player)) {
      sender.sendMessage("§7[§cDimensions§7] §cOnly players can use this command.");
      return;
    }
    if (args.length != 2) {
      player.sendMessage("§7[§cDimensions§7] §cUse /dim " + getCommand() + " <portal>.");
      return;
    }
    var portal = Dimensions.getCustomPortalManager().getCustomPortal(args[1]);
    if (portal == null) {
      player.sendMessage("§7[§cDimensions§7] §cNo portal found.");
      return;
    }
    var edit = prepare(player);
    if (edit != null && editPortalConfiguration(player, main.getPortalConfig(portal), edit)) {
      player.sendMessage(
          "§7[§cDimensions§7] §aSaved "
              + portal.getPortalId()
              + ". Use /dim reload to apply changes.");
    }
  }

  abstract Consumer<YamlConfiguration> prepare(Player player);

  static Consumer<YamlConfiguration> block(Player player, String key) {
    var block = player.getTargetBlockExact(5);
    if (block == null || block.getType().isAir()) {
      player.sendMessage("§7[§cDimensions§7] §cLook at a block within five blocks.");
      return null;
    }
    String data = block.getBlockData().getAsString();
    return config -> config.set(key, data);
  }

  @Override
  public List<String> onTabComplete(CommandSender sender, String[] args) {
    var result = new ArrayList<String>();
    if (args.length == 2)
      Dimensions.getCustomPortalManager()
          .getCustomPortals()
          .forEach(p -> result.add(p.getPortalId()));
    return result;
  }
}

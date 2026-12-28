package me.xxastaspastaxx.dimensions.addons.forcelink;

import java.util.ArrayList;
import java.util.List;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.commands.DimensionsCommand;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.completePortal.PortalLinks;
import me.xxastaspastaxx.dimensions.settings.DimensionsSettings;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class LinkPortalsCommand extends DimensionsCommand {

  private final DimensionsForceLink main;

  public LinkPortalsCommand(
      String command,
      String args,
      String[] aliases,
      String description,
      String permission,
      boolean adminCommand,
      DimensionsForceLink main) {
    super(command, args, aliases, description, permission, adminCommand);
    this.main = main;
  }

  @Override
  public void execute(CommandSender sender, String[] args) {

    if (!(sender instanceof Player player)) {
      error(sender, "Only players can select a portal.");
      return;
    }
    if (args.length != 2
        || (!args[1].equalsIgnoreCase("select") && !args[1].equalsIgnoreCase("set"))) {
      error(sender, "Look at a portal and use /dim forceLink select or /dim forceLink set.");
      return;
    }
    boolean select = args[1].equalsIgnoreCase("select");
    var id = player.getUniqueId();
    var selected = main.selections.get(id);
    if (!select && selected == null) {
      error(sender, "Select the first portal with /dim forceLink select.");
      return;
    }

    var manager = Dimensions.getCompletePortalManager();
    CompletePortal target = null;
    for (Block block : player.getLineOfSight(null, 5)) {
      target = manager.getCompletePortal(block.getLocation(), false, false);
      if (target != null) break;
    }
    if (target == null) {
      error(sender, "No portal found.");
      return;
    }
    if (select) {
      main.selections.put(id, target);
      sender.sendMessage(
          DimensionsSettings.getPrefix()
              .append(Component.text("Selected portal!", NamedTextColor.GREEN)));
      return;
    }
    if (selected == target) {
      error(sender, "Select a different portal for the other end.");
      return;
    }
    if (!main.selections.remove(id, selected)
        || !manager.getCompletePortals().contains(selected)
        || !PortalLinks.replace(selected, target)) {
      error(sender, "A portal is no longer available. Select the first portal again.");
      return;
    }
    sender.sendMessage(
        DimensionsSettings.getPrefix()
            .append(Component.text("Portals have been linked.", NamedTextColor.GREEN)));
  }

  private static void error(CommandSender sender, String text) {
    sender.sendMessage(
        DimensionsSettings.getPrefix().append(Component.text(text, NamedTextColor.RED)));
  }

  @Override
  public List<String> onTabComplete(CommandSender sender, String[] args) {
    ArrayList<String> res = new ArrayList<String>();

    if (args.length != 2) return res;

    res.add("select");
    res.add("set");

    return res;
  }
}

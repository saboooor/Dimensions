package me.xxastaspastaxx.dimensions.addons.forcelink;

import java.util.List;
import java.util.Locale;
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

  private static final List<String> ACTIONS = List.of("select", "set", "cancel");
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
    String action = args.length == 2 ? args[1].toLowerCase(Locale.ROOT) : "";
    if (!ACTIONS.contains(action)) {
      error(sender, "Use /dim forceLink " + getArgs() + ".");
      return;
    }
    var id = player.getUniqueId();
    if (action.equals("cancel")) {
      if (main.selections.remove(id) == null) error(sender, "You have no portal selected.");
      else success(sender, "Portal selection cleared.");
      return;
    }
    boolean select = action.equals("select");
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
      success(
          sender,
          "Portal selected. Use /dim forceLink set at the other end or /dim forceLink cancel.");
      return;
    }
    if (selected == target) {
      error(sender, "Select a different portal for the other end.");
      return;
    }
    if (!main.selections.remove(id, selected)
        || !manager.isRegistered(selected)
        || !PortalLinks.replace(selected, target)) {
      error(sender, "A portal is no longer available. Select the first portal again.");
      return;
    }
    success(sender, "Portals have been linked.");
  }

  private static void success(CommandSender sender, String text) {
    sender.sendMessage(
        DimensionsSettings.getPrefix().append(Component.text(text, NamedTextColor.GREEN)));
  }

  private static void error(CommandSender sender, String text) {
    sender.sendMessage(
        DimensionsSettings.getPrefix().append(Component.text(text, NamedTextColor.RED)));
  }

  @Override
  public List<String> onTabComplete(CommandSender sender, String[] args) {
    if (args.length != 2) return List.of();
    String prefix = args[1].toLowerCase(Locale.ROOT);
    return ACTIONS.stream().filter(action -> action.startsWith(prefix)).toList();
  }
}

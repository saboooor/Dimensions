package me.xxastaspastaxx.dimensions.addons.forcelink;

import java.util.List;
import java.util.Locale;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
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

  private static final List<String> ACTIONS = List.of("select", "set", "cancel", "unlink");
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
    if (action.equals("set") && selected == null) {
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
    CompletePortal targetPeer = target.getLinkedPortal();
    if (managed(target, targetPeer)) {
      error(sender, "This link is managed by the proxy or Better Portals.");
      return;
    }
    if (action.equals("unlink")) {
      if (targetPeer == null) {
        error(sender, "This portal has no link.");
      } else if (PortalLinks.disconnectIfLinked(target, targetPeer)) {
        success(sender, "Portal link removed. Both portals are still built.");
      } else {
        error(sender, "The link changed. Check the portal and try again.");
      }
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
    CompletePortal selectedPeer = selected.getLinkedPortal();
    if (managed(selected, selectedPeer)) {
      error(sender, "The selected link is managed by the proxy or Better Portals.");
      return;
    }
    if (!main.selections.remove(id, selected)
        || !manager.isRegistered(selected)
        || !PortalLinks.replaceIfUnchanged(selected, target, selectedPeer, targetPeer)) {
      error(sender, "A portal is no longer available. Select the first portal again.");
      return;
    }
    success(sender, "Portals have been linked.");
  }

  private static boolean managed(CompletePortal portal, CompletePortal peer) {
    if (peer == portal || managedEndpoint(portal)) return true;
    if (peer == null) return false;
    // A view may be between claiming both links and publishing its renderer tags.
    return managedEndpoint(peer)
        || (DimensionsAddon.getOption(portal, "betterPortal") != null
            && DimensionsAddon.getOption(peer, "betterPortal") != null);
  }

  private static boolean managedEndpoint(CompletePortal portal) {
    return portal.getTag("bungeeLink") != null
        || portal.getTag("betterPortal") != null
        || DimensionsAddon.getOption(portal, "bungeeServer") != null;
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

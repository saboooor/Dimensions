package me.xxastaspastaxx.dimensions.commands;

import java.util.ArrayList;
import java.util.List;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsUtils;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.settings.DimensionsSettings;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class PortalCommand extends DimensionsCommand {

  public PortalCommand(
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

    if (args.length == 1) {
      if (!(sender instanceof Player)) {
        sender.sendMessage(
            DimensionsSettings.getPrefix()
                .append(
                    Component.text(
                        "This command without arguments can only be used from players.")));
        return;
      }
      List<Block> los = ((Player) sender).getLineOfSight(null, 5);
      for (Block block : los) {
        if (!DimensionsUtils.isAir(block)) break;
        CompletePortal compl =
            Dimensions.getCompletePortalManager()
                .getCompletePortal(block.getLocation(), false, false);
        if (compl != null) {
          sender.sendMessage(describe(compl.getCustomPortal(), compl));
          return;
        }
      }

      sender.sendMessage(
          DimensionsSettings.getPrefix()
              .append(Component.text("Could not find a portal where you look at.")));
    } else if (args.length == 2) {
      CustomPortal portal = Dimensions.getCustomPortalManager().getCustomPortal(args[1]);
      if (portal != null) {
        sender.sendMessage(describe(portal, null));
      } else {
        sender.sendMessage(
            DimensionsSettings.getPrefix()
                .append(Component.text("Could not find specified portal.")));
      }
    } else {
      sender.sendMessage(
          DimensionsSettings.getPrefix()
              .append(
                  Component.text(
                      "Missing argument. Please use /dim "
                          + this.getCommand()
                          + " "
                          + this.getArgs())));
    }
  }

  static Component describe(CustomPortal portal, CompletePortal built) {
    String lighter =
        portal.getLighterMaterial() == null ? "custom item" : portal.getLighterMaterial().name();
    String name = portal.getDisplayName();
    if (!portal.getPortalId().equals(name)) name += " (" + portal.getPortalId() + ")";
    boolean enabled = portal.isEnabled();
    int delay = portal.getTeleportDelay();
    var details =
        DimensionsSettings.getPrefix()
            .append(Component.text(name, NamedTextColor.GOLD))
            .append(
                Component.text(
                    enabled ? " · Enabled" : " · Disabled",
                    enabled ? NamedTextColor.GREEN : NamedTextColor.RED))
            .append(Component.newline())
            .append(
                Component.text(
                    "Frame " + portal.getOutsideMaterial().name() + " · Lighter " + lighter,
                    NamedTextColor.GRAY))
            .append(Component.newline())
            .append(
                Component.text(
                    "Delay "
                        + (delay <= 0 ? "immediate" : delay + "s")
                        + " · Auto-build exit "
                        + (portal.canBuildExitPortal() ? "on" : "off"),
                    NamedTextColor.GRAY))
            .append(Component.newline())
            .append(
                Component.text("Configured world " + portal.getWorldName(), NamedTextColor.WHITE));
    if (built == null) return details;
    // Inspect the current link without triggering an exit search or building a portal.
    CompletePortal linked = built.getLinkedPortal();
    String status =
        linked == null || linked.isBroken()
            ? "Unlinked"
            : "Linked world " + linked.getWorld().getName();
    return details.append(Component.text(" · " + status, NamedTextColor.AQUA));
  }

  @Override
  public List<String> onTabComplete(CommandSender sender, String[] args) {
    ArrayList<String> res = new ArrayList<String>();

    if (args.length != 2) return res;

    Dimensions.getCustomPortalManager().getCustomPortals().forEach(p -> res.add(p.getPortalId()));

    return res;
  }
}

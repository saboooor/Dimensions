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
    CompletePortal linked = built == null ? null : built.getLinkedPortal();
    String destination = linked == null ? portal.getWorldName() : linked.getWorld().getName();
    String lighter =
        portal.getLighterMaterial() == null ? "a custom item" : portal.getLighterMaterial().name();
    return DimensionsSettings.getPrefix()
        .append(Component.text(portal.getDisplayName()))
        .append(Component.text(":"))
        .append(Component.text(" Is built from ", NamedTextColor.GRAY))
        .append(Component.text(portal.getOutsideMaterial().name(), NamedTextColor.RED))
        .append(Component.text(", is ignited using ", NamedTextColor.GRAY))
        .append(Component.text(lighter, NamedTextColor.RED))
        .append(
            Component.text(
                built == null ? " and goes to " : " and this specific portal goes to ",
                NamedTextColor.GRAY))
        .append(Component.text(destination, NamedTextColor.RED))
        .append(Component.text(".", NamedTextColor.GRAY));
  }

  @Override
  public List<String> onTabComplete(CommandSender sender, String[] args) {
    ArrayList<String> res = new ArrayList<String>();

    if (args.length != 2) return res;

    Dimensions.getCustomPortalManager().getCustomPortals().forEach(p -> res.add(p.getPortalId()));

    return res;
  }
}

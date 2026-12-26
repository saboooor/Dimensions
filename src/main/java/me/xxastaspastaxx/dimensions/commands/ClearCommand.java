package me.xxastaspastaxx.dimensions.commands;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalDestroyCause;
import me.xxastaspastaxx.dimensions.settings.DimensionsSettings;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;

public class ClearCommand extends DimensionsCommand {
  private static final String DRY_RUN = "--dry-run";

  public ClearCommand(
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

    boolean preview = args.length == 3 && DRY_RUN.equalsIgnoreCase(args[2]);
    if ((!preview && args.length != 2) || args[1].isBlank() || args[1].startsWith("--")) {
      sender.sendMessage(
          DimensionsSettings.getPrefix()
              .append(
                  Component.text(
                      "Usage: /dim " + getCommand() + " " + getArgs(), NamedTextColor.RED)));
      return;
    }

    var manager = Dimensions.getCompletePortalManager();
    String target = args[1];
    int matched = 0;
    int removed = 0;
    for (CompletePortal portal : manager.getCompletePortals()) {
      if (!target.equalsIgnoreCase("all")
          && !target.equalsIgnoreCase(portal.getWorld().getName())
          && !target.equalsIgnoreCase(portal.getCustomPortal().getPortalId())) continue;
      matched++;
      if (!preview && manager.removePortal(portal, CustomPortalDestroyCause.PLUGIN, null)) {
        removed++;
      }
    }

    String message =
        preview
            ? "Dry run for " + target + " matched " + matched + ". No portals were removed."
            : "Removed " + removed + " of " + matched + " matching portals.";
    sender.sendMessage(
        DimensionsSettings.getPrefix()
            .append(
                Component.text(
                    message,
                    preview || removed < matched ? NamedTextColor.YELLOW : NamedTextColor.GREEN)));
  }

  @Override
  public List<String> onTabComplete(CommandSender sender, String[] args) {
    ArrayList<String> res = new ArrayList<String>();
    if (args.length == 3 && DRY_RUN.startsWith(args[2].toLowerCase(Locale.ROOT))) {
      res.add(DRY_RUN);
    }
    if (args.length != 2) return res;

    res.add("all");
    Bukkit.getWorlds().forEach(w -> res.add(w.getName()));
    Dimensions.getCustomPortalManager().getCustomPortals().forEach(w -> res.add(w.getPortalId()));

    return res;
  }
}

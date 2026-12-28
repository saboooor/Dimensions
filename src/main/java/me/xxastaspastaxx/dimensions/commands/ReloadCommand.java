package me.xxastaspastaxx.dimensions.commands;

import java.util.stream.Collectors;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalLoader.LoadReport;
import me.xxastaspastaxx.dimensions.settings.DimensionsSettings;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.CommandSender;

public class ReloadCommand extends DimensionsCommand {

  public ReloadCommand(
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

    try {
      Dimensions.getInstance().reload();
      sender.sendMessage(
          DimensionsSettings.getPrefix()
              .append(summary(Dimensions.getCustomPortalManager().getLoadReport())));
    } catch (Exception e) {
      sender.sendMessage(
          DimensionsSettings.getPrefix()
              .append(
                  Component.text(
                      "There was a problem while trying to reload Dimensions. Please check console"
                          + " for more information",
                      NamedTextColor.RED)));
      e.printStackTrace();
    }
  }

  private static Component summary(LoadReport report) {
    if (!report.directoryAvailable())
      return Component.text(
          "Could not read the portal directory. Check the console.", NamedTextColor.RED);
    String counts = report.enabled() + " enabled, " + report.disabled() + " disabled";
    var skipped = report.skippedFiles();
    if (skipped.isEmpty())
      return Component.text(
          "Reload complete. Portal types (" + counts + ").", NamedTextColor.GREEN);
    String names = skipped.stream().limit(3).collect(Collectors.joining(", "));
    if (skipped.size() > 3) names += " and " + (skipped.size() - 3) + " more";
    return Component.text(
        "Reload finished with "
            + skipped.size()
            + (skipped.size() == 1 ? " skipped file" : " skipped files")
            + " ("
            + names
            + "). Portal types ("
            + counts
            + "). Check the console for details.",
        NamedTextColor.YELLOW);
  }
}

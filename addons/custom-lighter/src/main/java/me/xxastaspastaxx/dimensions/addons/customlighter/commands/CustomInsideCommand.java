package me.xxastaspastaxx.dimensions.addons.customlighter.commands;

import java.util.function.Consumer;
import me.xxastaspastaxx.dimensions.addons.customlighter.DimensionsCustomLighter;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

public class CustomInsideCommand extends PortalEditCommand {
  public CustomInsideCommand(
      String command,
      String args,
      String[] aliases,
      String description,
      String permission,
      boolean adminCommand,
      DimensionsCustomLighter main) {
    super(command, args, aliases, description, permission, adminCommand, main);
  }

  @Override
  Consumer<YamlConfiguration> prepare(Player player) {
    return block(player, "Addon.CustomLighter.InsideBlock");
  }
}

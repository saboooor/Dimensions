package me.xxastaspastaxx.dimensions.addons.customlighter.commands;

import java.util.function.Consumer;
import me.xxastaspastaxx.dimensions.addons.customlighter.DimensionsCustomLighter;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

public class CustomLighterCommand extends PortalEditCommand {
  public CustomLighterCommand(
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
    var item = player.getInventory().getItemInMainHand();
    if (item == null || item.getType().isAir()) {
      player.sendMessage("§7[§cDimensions§7] §cHold a lighter item in your main hand.");
      return null;
    }
    return config -> {
      var serialized = new YamlConfiguration();
      serialized.set("item", item);
      String value = "MINECRAFT:" + serialized.saveToString();
      String key = "Addon.CustomLighter.Item";
      var items = config.getStringList(key);
      if (!items.contains(value)) items.add(value);
      config.set(key, items);
      config.set("Portal.LighterMaterial", "null");
    };
  }
}

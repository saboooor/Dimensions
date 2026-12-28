package me.xxastaspastaxx.dimensions.addons.messageonuse;

import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsScheduler;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddonPriority;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.events.CustomPortalUseEvent;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

public class DimensionsMessageOnUse extends DimensionsAddon implements Listener {

  private Dimensions plugin;

  public DimensionsMessageOnUse() {
    super(
        "DimensionsMessageOnUseAddon",
        "4.0.0",
        "Send a message when players use portals",
        DimensionsAddonPriority.NORMAL);
  }

  @Override
  public void onEnable(Dimensions pl) {
    plugin = pl;

    Bukkit.getPluginManager().registerEvents(this, pl);
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
  public void postPortalUse(CustomPortalUseEvent e) {
    if (!(e.getEntity() instanceof Player player)) return;
    if (!(getOption(e.getCompletePortal(), "messageOnUse") instanceof String message)) return;
    e.onUseResult(
        success -> {
          if (success)
            DimensionsScheduler.runOnEntity(player, plugin, () -> player.sendMessage(message));
        });
  }

  @Override
  public void registerPortal(YamlConfiguration portalConfig, CustomPortal portal) {
    String message = portalConfig.getString("Addon.MessageOnUse", "none");
    setOption(
        portal,
        "messageOnUse",
        message.isBlank() || message.trim().equalsIgnoreCase("none")
            ? null
            : message.replace("&", "§"));
  }
}

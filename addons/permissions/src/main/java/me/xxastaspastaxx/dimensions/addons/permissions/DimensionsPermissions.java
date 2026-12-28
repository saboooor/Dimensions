package me.xxastaspastaxx.dimensions.addons.permissions;

import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddonPriority;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.events.CustomPortalIgniteEvent;
import me.xxastaspastaxx.dimensions.events.CustomPortalUseEvent;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

public class DimensionsPermissions extends DimensionsAddon implements Listener {

  public DimensionsPermissions() {
    super(
        "DimensionsPermissionsAddon",
        "4.0.0",
        "Require permissions to use a portal",
        DimensionsAddonPriority.NORMAL);
  }

  @Override
  public void onEnable(Dimensions pl) {
    Bukkit.getPluginManager().registerEvents(this, pl);
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.NORMAL)
  public void onPortalIgnite(CustomPortalIgniteEvent e) {
    checkPermission(e.getCompletePortal(), e.getEntity(), e);
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.NORMAL)
  public void onPortalUse(CustomPortalUseEvent e) {
    checkPermission(e.getCompletePortal(), e.getEntity(), e);
  }

  private void checkPermission(CompletePortal portal, Entity entity, Cancellable event) {
    if (!(entity instanceof Player player)) return;
    Object node = getOption(portal, "permissionNode");
    if (node == null || (node instanceof String permission && player.hasPermission(permission)))
      return;

    event.setCancelled(true);
    if (getOption(portal, "permissionDenyMessage") instanceof String message && !message.isBlank())
      player.sendMessage(message);
  }

  @Override
  public void registerPortal(YamlConfiguration portalConfig, CustomPortal portal) {
    String node = portalConfig.getString("Addon.Permission.Node", "none").trim();
    if (node.isEmpty())
      throw new IllegalArgumentException(
          "Addon.Permission.Node requires a permission name or 'none'");
    boolean disabled = node.equalsIgnoreCase("none");
    setOption(portal, "permissionNode", disabled ? null : node);
    setOption(
        portal,
        "permissionDenyMessage",
        disabled
            ? null
            : portalConfig
                .getString(
                    "Addon.Permission.DenyMessage", "You have no permission to use this portal.")
                .replace("&", "§"));
  }
}

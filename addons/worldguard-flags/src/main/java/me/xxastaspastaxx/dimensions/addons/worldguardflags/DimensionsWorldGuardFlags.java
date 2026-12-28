package me.xxastaspastaxx.dimensions.addons.worldguardflags;

import com.sk89q.worldguard.protection.flags.StateFlag;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddonPriority;
import me.xxastaspastaxx.dimensions.events.CustomPortalBreakEvent;
import me.xxastaspastaxx.dimensions.events.CustomPortalIgniteEvent;
import me.xxastaspastaxx.dimensions.events.CustomPortalUseEvent;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.plugin.Plugin;

public class DimensionsWorldGuardFlags extends DimensionsAddon implements Listener {

  private WorldGuardFlags worldGuardFlags;

  public DimensionsWorldGuardFlags() {
    super(
        "DimensionsWorldGuardFlagsAddon",
        "4.0.0",
        "Add world guard flags for Dimensions portals",
        DimensionsAddonPriority.NORMAL);
  }

  @Override
  public boolean onLoad(Dimensions main) {
    Plugin worldGuardPlugin = Bukkit.getPluginManager().getPlugin("WorldGuard");
    if (worldGuardPlugin != null) {
      worldGuardFlags = new WorldGuardFlags();
      return true;
    }

    return false;
  }

  @Override
  public void onEnable(Dimensions main) {
    // WorldGuard loads before Dimensions. Activate the checks before the first event.
    worldGuardFlags.enablePlatform();
    Bukkit.getPluginManager().registerEvents(this, main);
  }

  @Override
  public void onDisable() {
    WorldGuardFlags.enabled = false;
    WorldGuardFlags.worldGuard = null;
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.NORMAL)
  public void onPortalIgnite(CustomPortalIgniteEvent e) {
    if (testWorldGuard(
        e.getEntity(), e.getCompletePortal().getCenter(), WorldGuardFlags.IgniteCustomPortal)) {
      e.setCancelled(true);
    }
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.NORMAL)
  public void onPortalDestroy(CustomPortalBreakEvent e) {
    if (testWorldGuard(
        e.getDestroyer(), e.getCompletePortal().getCenter(), WorldGuardFlags.DestroyCustomPortal)) {
      e.setCancelled(true);
    }
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.NORMAL)
  public void onPortalUse(CustomPortalUseEvent e) {
    if (testWorldGuard(
        e.getEntity(), e.getCompletePortal().getCenter(), WorldGuardFlags.UseCustomPortal)) {
      e.setCancelled(true);
    }
  }

  private boolean testWorldGuard(Entity entity, Location center, StateFlag flag) {
    if (!(entity instanceof Player)) return false;

    return !worldGuardFlags.testState((Player) entity, center, flag);
  }
}

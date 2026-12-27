package me.xxastaspastaxx.dimensions.addons.pastedportals.skyblock;

import java.util.function.Predicate;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsScheduler;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalDestroyCause;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;

final class IslandPortals {
  private IslandPortals() {}

  // Island boundaries are horizontal. A sphere can miss high portals and reach adjacent islands.
  static void remove(World world, Predicate<Location> belongsToIsland) {
    if (world == null) return;
    var manager = Dimensions.getCompletePortalManager();
    for (var portal : manager.getCompletePortals(world)) {
      Location center = portal.getCenter();
      if (!belongsToIsland.test(center)) continue;
      Runnable remove =
          () -> {
            if (manager == Dimensions.getCompletePortalManager()) {
              manager.removePortal(portal, CustomPortalDestroyCause.PLUGIN, null);
            }
          };
      if (Bukkit.isOwnedByCurrentRegion(center)) remove.run();
      else DimensionsScheduler.run(Dimensions.getInstance(), center, remove);
    }
  }
}

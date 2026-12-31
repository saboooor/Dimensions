package me.xxastaspastaxx.dimensions.addons;

import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Pattern;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortalManager;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalDestroyCause;
import org.bukkit.Material;
import org.bukkit.block.TileState;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;

/** Shared Close and Destroy actions for portals with a time or usage limit. */
public final class PortalExpiry {
  private static final Pattern ACTION =
      Pattern.compile("(Close|Destroy)(?:\\h*\\{explode%(100|0?\\d{1,2})\\})?");

  private PortalExpiry() {}

  /** Only an explicit, complete action may remove frame blocks or cause an explosion. */
  public static String configuredAction(YamlConfiguration config, String path) {
    Object raw = config.get(path);
    if (raw == null) return "Close";
    if (raw instanceof String text && ACTION.matcher(text.trim()).matches()) return text.trim();
    throw new IllegalArgumentException(
        path + " must be Close or Destroy with an optional {explode%0} to {explode%100}");
  }

  /** The caller controls when the optional explosion runs relative to the teleport. */
  public static void expire(CompletePortal portal, Entity actor, String action, Runnable explode) {
    if (action == null || !ACTION.matcher(action).matches()) return;
    var manager = Dimensions.getCompletePortalManager();
    if (!manager.removePortal(portal, CustomPortalDestroyCause.PLUGIN, actor)
        || manager != Dimensions.getCompletePortalManager()) return;

    if (action.startsWith("Destroy")) removeFrame(manager, portal);
    if (shouldExplode(action, ThreadLocalRandom.current().nextInt(100))) explode.run();
  }

  static boolean shouldExplode(String action, int roll) {
    var match = ACTION.matcher(action);
    return match.matches() && match.group(2) != null && roll < Integer.parseInt(match.group(2));
  }

  private static void removeFrame(CompletePortalManager manager, CompletePortal portal) {
    var geometry = portal.getPortalGeometry();
    var min = geometry.getMin();
    var max = geometry.getMax();
    int x0 = min.getBlockX(), x1 = max.getBlockX();
    int y0 = min.getBlockY(), y1 = max.getBlockY();
    int z0 = min.getBlockZ(), z1 = max.getBlockZ();
    // Vertical frames have a fixed X or Z. Horizontal frames have a fixed Y.
    if (x0 != x1 && y0 != y1 && z0 != z1) return;
    for (int x = x0; x <= x1; x++) {
      for (int y = y0; y <= y1; y++) {
        for (int z = z0; z <= z1; z++) {
          int edges = 0;
          if (x0 != x1 && (x == x0 || x == x1)) edges++;
          if (y0 != y1 && (y == y0 || y == y1)) edges++;
          if (z0 != z1 && (z == z0 || z == z1)) edges++;
          if (edges == 0) continue;
          var block = portal.getWorld().getBlockAt(x, y, z);
          // A listener may have changed an edge. A neighboring entrance may
          // still use it, and deleting a tile could lose an inventory.
          if (!geometry.isFrameBlock(portal.getCustomPortal(), block)
              || manager.getCompletePortal(block.getLocation(), true, true) != null
              || block.getState(false) instanceof TileState) continue;
          block.setType(Material.AIR);
        }
      }
    }
  }
}

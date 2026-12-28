package me.xxastaspastaxx.dimensions.addons.dimensionsportaltp;

import me.xxastaspastaxx.dimensions.DimensionsUtils;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortalManager;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockSupport;

/** Non-destructive landing checks for the administrator teleport command. */
final class PortalLanding {
  private PortalLanding() {}

  // Start on the usual side, then try the reverse side and closer positions.
  private static final int[] OFFSETS = {5, -5, 2, -2};
  private static final int[] HEIGHTS = {0, -1, 1, -2, 2, -3, 3};

  static Location column(CompletePortal portal, int attempt) {
    if (attempt >= OFFSETS.length) return null;
    var frame = portal.getPortalGeometry();
    var edge = OFFSETS[attempt] > 0 ? frame.getMax() : frame.getMin();
    var point = portal.getCenter().toBlockLocation().add(0.5, 0, 0.5);
    // Measure from the edge, including for horizontal portals wider than the offset.
    if (frame.iszAxis()) point.setX(edge.getBlockX() + OFFSETS[attempt] + 0.5);
    else point.setZ(edge.getBlockZ() + OFFSETS[attempt] + 0.5);
    point.setY(frame.getMin().getBlockY() + 1);
    return point;
  }

  /** Inspect only the loaded column on its owning region. Never carve or place blocks. */
  static Location find(Location column, CompletePortalManager manager) {
    var world = column.getWorld();
    if (!world.isChunkLoaded(column.getBlockX() >> 4, column.getBlockZ() >> 4)
        || !world.getWorldBorder().isInside(column)) return null;
    for (int offset : HEIGHTS) {
      int y = column.getBlockY() + offset;
      if (y <= world.getMinHeight() || y + 1 >= world.getMaxHeight()) continue;
      var point = column.clone();
      point.setY(y);
      var feet = point.getBlock();
      if (!DimensionsUtils.isAir(feet) || !DimensionsUtils.isAir(feet.getRelative(BlockFace.UP)))
        continue;
      var floor = feet.getRelative(BlockFace.DOWN);
      if (floor.getType() == Material.MAGMA_BLOCK
          || !floor.getBlockData().isFaceSturdy(BlockFace.UP, BlockSupport.FULL)) continue;
      if (manager.getCompletePortal(point, false, false) == null) return point;
    }
    return null;
  }
}

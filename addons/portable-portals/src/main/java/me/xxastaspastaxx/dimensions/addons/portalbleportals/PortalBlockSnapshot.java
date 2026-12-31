package me.xxastaspastaxx.dimensions.addons.portalbleportals;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortalManager;
import me.xxastaspastaxx.dimensions.completePortal.PortalFrame;
import me.xxastaspastaxx.dimensions.completePortal.PortalGeometry;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.TileState;
import org.bukkit.block.data.BlockData;
import org.bukkit.util.Vector;

/** Block handles are needed only while building. Portal tags must survive a JSON round trip. */
final class PortalBlockSnapshot {
  private final Map<Block, BlockData> originals = new LinkedHashMap<>();

  static PortalBlockSnapshot capture(World world, PortalGeometry geometry) {
    PortalBlockSnapshot snapshot = new PortalBlockSnapshot();
    Vector min = geometry.getMin();
    int x = min.getBlockX();
    int y = min.getBlockY();
    int z = min.getBlockZ();
    boolean flat = geometry.getInsideMin().getBlockY() == y;
    boolean alongZ = geometry.iszAxis();
    // Check raw corner distances before the signed byte getters can wrap.
    Vector max = geometry.getMax();
    int width = alongZ ? max.getBlockZ() - z : max.getBlockX() - x;
    int height = flat ? max.getBlockZ() - z : max.getBlockY() - y;

    if (width < 2
        || height < 2
        || width >= PortalFrame.MAX_SIZE
        || height >= PortalFrame.MAX_SIZE
        || y - (flat ? 1 : 0) < world.getMinHeight()
        || y + (flat ? 0 : height) >= world.getMaxHeight()) return null;

    for (int side = 0; side <= width; side++) {
      for (int row = 0; row <= height; row++) {
        int bx = x + (flat || !alongZ ? side : 0);
        int by = y + (flat ? 0 : row);
        int bz = z + (flat ? row : alongZ ? side : 0);
        if (!snapshot.capture(world.getBlockAt(bx, by, bz))) return null;
        if (flat) {
          if (side > 0 && side < width && row > 0 && row < height) {
            Block below = world.getBlockAt(bx, by - 1, bz);
            if (!below.getType().isSolid() && !snapshot.capture(below)) return null;
          }
        } else if (row == 0) {
          // Custom frame builders can also place solid supports and corner platforms.
          boolean custom = geometry.getClass() != PortalGeometry.class;
          if (!custom && (side == 0 || side == width)) continue;
          for (int offset : new int[] {-1, 1}) {
            Block support =
                world.getBlockAt(bx + (alongZ ? offset : 0), by, bz + (alongZ ? 0 : offset));
            if ((custom || !support.getType().isSolid()) && !snapshot.capture(support)) return null;
          }
        }
      }
    }
    return snapshot;
  }

  private boolean capture(Block block) {
    // BlockData cannot restore inventories, sign text or other tile data.
    if (block.getState(false) instanceof TileState) return false;
    originals.put(block, block.getBlockData());
    return true;
  }

  boolean overlapsPortal(CompletePortalManager manager) {
    for (Block block : originals.keySet()) {
      if (manager.getCompletePortal(block.getLocation(), true, true) != null) return true;
    }
    return false;
  }

  List<Map<String, Object>> changes() {
    List<Map<String, Object>> changes = new ArrayList<>();
    originals.forEach(
        (block, data) -> {
          String before = data.getAsString();
          String placed = block.getBlockData().getAsString();
          if (!before.equals(placed)) {
            changes.add(
                Map.of(
                    "x",
                    block.getX(),
                    "y",
                    block.getY(),
                    "z",
                    block.getZ(),
                    "before",
                    before,
                    "placed",
                    placed));
          }
        });
    return changes;
  }

  static void restore(World world, List<?> changes, CompletePortalManager manager) {
    for (Object entry : changes) {
      if (!(entry instanceof Map<?, ?> change)
          || !(change.get("x") instanceof Number x)
          || !(change.get("y") instanceof Number y)
          || !(change.get("z") instanceof Number z)
          || !(change.get("before") instanceof String before)
          || !(change.get("placed") instanceof String placed)
          || x.doubleValue() != x.intValue()
          || y.doubleValue() != y.intValue()
          || z.doubleValue() != z.intValue()
          || y.intValue() < world.getMinHeight()
          || y.intValue() >= world.getMaxHeight()) continue;
      Block block = world.getBlockAt(x.intValue(), y.intValue(), z.intValue());
      // An unchanged material can now hold an inventory or support a new entrance.
      if (!block.getBlockData().getAsString().equals(placed)
          || block.getState(false) instanceof TileState
          || manager.getCompletePortal(block.getLocation(), true, true) != null) continue;
      try {
        block.setBlockData(Bukkit.createBlockData(before), false);
      } catch (IllegalArgumentException ignored) {
        // A server upgrade may have removed a saved block or property.
      }
    }
  }
}

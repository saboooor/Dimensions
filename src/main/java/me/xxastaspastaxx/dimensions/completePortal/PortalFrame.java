package me.xxastaspastaxx.dimensions.completePortal;

import java.util.function.Predicate;
import me.xxastaspastaxx.dimensions.DimensionsUtils;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.util.Vector;

/** Bounds of a validated frame. The caller supplies the frame material or style predicate. */
public record PortalFrame(Vector min, Vector max) {
  // Geometry exposes the distance between the two outer corners as a signed byte.
  public static final int MAX_SIZE = Byte.MAX_VALUE + 1;

  static byte exitOffset(int fixed, byte original) {
    if (fixed == -1) return original;
    // A custom provider can supply values outside the range supported by the geometry.
    return fixed >= 2 && fixed < MAX_SIZE ? (byte) fixed : -1;
  }

  /** Check the proposed block offsets against the same outer sizes used to find a frame. */
  public static boolean fits(CustomPortal type, Vector span) {
    double x = span.getX(), y = span.getY(), z = span.getZ();
    int min = type.getMinimumWidth(), max = type.getMaximumWidth();
    if (y == 0) return sideFits(x, min, max) && sideFits(z, min, max);
    return (x == 0 || z == 0)
        && sideFits(x == 0 ? z : x, min, max)
        && sideFits(y, type.getMinimumHeight(), type.getMaximumHeight());
  }

  private static boolean sideFits(double offset, int minimum, int maximum) {
    return offset == Math.rint(offset)
        && offset >= 2
        && offset + 1 >= minimum
        && offset < Math.min(MAX_SIZE, maximum);
  }

  public static PortalFrame vertical(
      CustomPortal type, Location point, boolean alongZ, Predicate<Block> frame) {
    return new Scan(point, alongZ, false, frame).find(type);
  }

  public static PortalFrame horizontal(CustomPortal type, Location point) {
    return new Scan(point, false, true, type::isPortalBlock).find(type);
  }

  private static final class Scan {
    private final World world;
    private final int x, y, z, minY, maxY;
    private final boolean alongZ, flat;
    private final Predicate<Block> frame;

    Scan(Location point, boolean alongZ, boolean flat, Predicate<Block> frame) {
      world = point.getWorld();
      x = point.getBlockX();
      y = point.getBlockY();
      z = point.getBlockZ();
      minY = world.getMinHeight();
      maxY = world.getMaxHeight();
      this.alongZ = alongZ;
      this.flat = flat;
      this.frame = frame;
    }

    private Block block(int side, int row) {
      int by = flat ? y : y + row;
      if (by < minY || by >= maxY) return null;
      return world.getBlockAt(x + (alongZ ? 0 : side), by, z + (alongZ ? side : flat ? row : 0));
    }

    private Vector corner(int side, int row) {
      return new Vector(
          x + (alongZ ? 0 : side), flat ? y : y + row, z + (alongZ ? side : flat ? row : 0));
    }

    private int edge(int dx, int dy, int limit) {
      for (int step = 1; step <= limit; step++) {
        Block block = block(step * dx, step * dy);
        if (block == null) break;
        if (frame.test(block)) return step;
        if (!DimensionsUtils.isAir(block)) break;
      }
      return -1;
    }

    PortalFrame find(CustomPortal type) {
      Block center = block(0, 0);
      if (center == null || !DimensionsUtils.isAir(center) || frame.test(center)) return null;
      int width = Math.min(MAX_SIZE, type.getMaximumWidth());
      int height = flat ? width : Math.min(MAX_SIZE, type.getMaximumHeight());
      if (width < 3 || height < 3) return null;
      // Count both frame blocks in the limit. The first edge limits the opposite search.
      int down = edge(0, -1, height - 2);
      if (down < 0) return null;
      int up = edge(0, 1, height - 1 - down);
      if (up < 0 || down + up + 1 < (flat ? type.getMinimumWidth() : type.getMinimumHeight()))
        return null;
      int left = edge(-1, 0, width - 2);
      if (left < 0) return null;
      int right = edge(1, 0, width - 1 - left);
      if (right < 0 || left + right + 1 < type.getMinimumWidth()) return null;

      // The two axes through the starting block have already been checked. Corners are optional.
      for (int row = -down; row <= up; row++) {
        if (row == 0) continue;
        boolean end = row == -down || row == up;
        for (int side = -left; side <= right; side++) {
          if (side == 0) continue;
          boolean edge = side == -left || side == right;
          if (end && edge) continue;
          Block block = block(side, row);
          if (end || edge) {
            if (!frame.test(block)) return null;
          } else if (!DimensionsUtils.isAir(block)) return null;
        }
      }
      return new PortalFrame(corner(-left, -down), corner(right, up));
    }
  }
}

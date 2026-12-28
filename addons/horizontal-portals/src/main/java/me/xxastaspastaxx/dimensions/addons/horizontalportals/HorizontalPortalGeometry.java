package me.xxastaspastaxx.dimensions.addons.horizontalportals;

import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import me.xxastaspastaxx.dimensions.completePortal.PortalFrame;
import me.xxastaspastaxx.dimensions.completePortal.PortalGeometry;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

public class HorizontalPortalGeometry extends PortalGeometry {

  protected HorizontalPortalGeometry(Vector min, Vector max) {
    super(min, max);

    if (min == null) return;
    getInsideMin().copy(min).subtract(new Vector(-1, 0, -1));
    getInsideMax().copy(max).subtract(new Vector(1, 0, 1));

    getBoundingBox()
        .copy(BoundingBox.of(getInsideMin(), getInsideMax().clone().add(new Vector(1, 1, 1))));
  }

  @Override
  public PortalGeometry createGeometry(Vector min, Vector max) {
    // Mixed types can receive either vertical axis from another server.
    if (min != null && min.getY() != max.getY()) return super.createGeometry(min, max);
    return new HorizontalPortalGeometry(min, max);
  }

  public PortalGeometry getPortal(CustomPortal customPortal, Location loc) {

    if ("both".equals(DimensionsAddon.getOption(customPortal, "horizontalPortal"))) {
      PortalGeometry temp = super.getPortal(customPortal, loc);
      if (temp != null) return temp;
    }

    var frame = PortalFrame.horizontal(customPortal, loc);
    return frame == null ? null : new HorizontalPortalGeometry(frame.min(), frame.max());
  }

  public boolean isInside(Location location, boolean outside, boolean corner) {
    int x = location.getBlockX();
    int y = location.getBlockY();
    int z = location.getBlockZ();
    Vector min = outside ? getMin() : getInsideMin();
    Vector max = outside ? getMax() : getInsideMax();

    if (y != min.getBlockY()) return false;
    if (outside
        && !corner
        && (x == min.getX() || x == max.getX())
        && (z == min.getZ() || z == max.getZ())) return false;

    return x >= min.getX() && x <= max.getX() && z >= min.getZ() && z <= max.getZ();
  }

  @Override
  protected Vector getExitSpan(CustomPortal type) {
    int width = getPortalWidth(type);
    int depth =
        type.getFixedExitPortalWidth() == -1 ? getMax().getBlockZ() - getMin().getBlockZ() : width;
    return new Vector(width, 0, depth);
  }

  @Override
  public void buildPortal(Location newLocation, World destinationWorld, CustomPortal customPortal) {

    newLocation = newLocation.toBlockLocation();
    var span = getExitSpan(customPortal);
    double maxX = newLocation.getX() + span.getBlockX();
    double maxZ = newLocation.getZ() + span.getBlockZ();

    for (double x = newLocation.getX(); x <= maxX; x++) {
      for (double z = newLocation.getZ(); z <= maxZ; z++) {
        Block block = new Location(destinationWorld, x, newLocation.getY(), z).getBlock();
        if ((x == newLocation.getX() || x == maxX) || (z == newLocation.getZ() || z == maxZ)) {
          block.setBlockData(
              customPortal
                  .getAxisOrFace()
                  .getNewData(customPortal.getOutsideMaterial().createBlockData()));

        } else {
          block.setType(Material.AIR);

          // build platform
          if (!block.getRelative(BlockFace.DOWN).getType().isSolid()) {
            block
                .getRelative(BlockFace.DOWN)
                .setBlockData(
                    customPortal
                        .getAxisOrFace()
                        .getNewData(customPortal.getOutsideMaterial().createBlockData()));
          }
        }
      }
    }
  }
}

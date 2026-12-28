package me.xxastaspastaxx.dimensions.addons.customlighter;

import me.xxastaspastaxx.dimensions.addons.customlighter.framemanager.FrameManager;
import me.xxastaspastaxx.dimensions.completePortal.PortalFrame;
import me.xxastaspastaxx.dimensions.completePortal.PortalGeometry;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.util.Vector;

public class CustomPortalGeometry extends PortalGeometry {

  private FrameManager frameManager;

  CustomPortalGeometry(Vector min, Vector max, FrameManager frameManager) {
    super(min, max);
    this.frameManager = frameManager;
  }

  public PortalGeometry createGeometry(Vector min, Vector max) {
    return new CustomPortalGeometry(min, max, frameManager);
  }

  public PortalGeometry getPortal(CustomPortal customPortal, Location loc) {

    var frame = PortalFrame.vertical(customPortal, loc, false, frameManager::isAccepted);
    boolean alongZ = frame == null;
    if (alongZ) frame = PortalFrame.vertical(customPortal, loc, true, frameManager::isAccepted);
    if (frame == null) return null;
    return new CustomPortalGeometry(frame.min(), frame.max(), frameManager);
  }

  @Override
  protected void placeFrame(
      Location newLocation, World destinationWorld, CustomPortal customPortal, Vector span) {

    newLocation = newLocation.toBlockLocation();
    boolean zAxis = iszAxis();
    double maxY = newLocation.getY() + span.getBlockY();
    double maxSide =
        zAxis ? newLocation.getZ() + span.getBlockZ() : newLocation.getX() + span.getBlockX();

    for (double y = newLocation.getY(); y <= maxY; y++) {
      for (double side = (zAxis ? newLocation.getZ() : newLocation.getX());
          side <= maxSide;
          side++) {
        Block block =
            new Location(
                    destinationWorld,
                    zAxis ? newLocation.getX() : side,
                    y,
                    !zAxis ? newLocation.getZ() : side)
                .getBlock();
        if ((y == newLocation.getY() || y == maxY)
            || ((side == (zAxis ? newLocation.getZ() : newLocation.getX())) || side == maxSide)) {
          frameManager.placeBlock(block);

          if (y == newLocation.getY()
              && !((side == (zAxis ? newLocation.getZ() : newLocation.getX())) || side == maxSide)
              && !block.getRelative(BlockFace.DOWN).getType().isSolid()) {
            frameManager.placeBlock(block.getRelative(!zAxis ? BlockFace.NORTH : BlockFace.WEST));
            frameManager.placeBlock(block.getRelative(!zAxis ? BlockFace.SOUTH : BlockFace.EAST));
          }
          // block.setBlockData(customPortal.getAxisOrFace().getNewData(customPortal.getOutsideMaterial().createBlockData()));
        } else {
          block.setType(Material.AIR);
        }
      }
    }
  }
}

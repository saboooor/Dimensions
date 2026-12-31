package me.xxastaspastaxx.dimensions.addons.stylishportals;

import me.xxastaspastaxx.dimensions.addons.stylishportals.style.FrameStyle;
import me.xxastaspastaxx.dimensions.completePortal.PortalFrame;
import me.xxastaspastaxx.dimensions.completePortal.PortalGeometry;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.util.Vector;

public class CustomPortalGeometry extends PortalGeometry {
  FrameStyle frameManager;

  CustomPortalGeometry(Vector min, Vector max, FrameStyle frameManager) {
    super(min, max);
    this.frameManager = frameManager;
  }

  public PortalGeometry createGeometry(Vector min, Vector max) {
    return new CustomPortalGeometry(min, max, frameManager);
  }

  @Override
  public boolean isFrameBlock(CustomPortal type, Block block) {
    return frameManager.isPortalBlock(block);
  }

  public CustomPortalGeometry getPortal(CustomPortal customPortal, Location loc) {

    var frame = PortalFrame.vertical(customPortal, loc, false, frameManager::isPortalBlock);
    boolean alongZ = frame == null;
    if (alongZ) frame = PortalFrame.vertical(customPortal, loc, true, frameManager::isPortalBlock);
    if (frame == null) return null;
    if (!frameManager.isPortal(loc.getWorld(), frame.min(), frame.max(), alongZ)) return null;
    return new CustomPortalGeometry(frame.min(), frame.max(), frameManager);
  }

  @Override
  protected void placeFrame(
      Location newLocation, World destinationWorld, CustomPortal customPortal, Vector span) {

    frameManager.setPortal(
        newLocation.toBlockLocation(),
        destinationWorld,
        getMin(),
        getMin().clone().add(span),
        iszAxis());
  }
}

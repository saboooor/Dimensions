package me.xxastaspastaxx.dimensions.completePortal;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

/** The class contains all the info about the portal structure */
public class PortalGeometry {

  private static final Map<CustomPortal, PortalGeometry> customGeometry =
      Collections.synchronizedMap(new WeakHashMap<>());

  private Vector min;
  private Vector max;

  private Vector insideMin;
  private Vector insideMax;

  private Vector center;

  private byte portalWidth;
  private byte portalHeight;

  private boolean zAxis;

  private BoundingBox box;

  /** DO NOT USE */
  public static PortalGeometry instance;

  protected PortalGeometry(Vector min, Vector max) {
    if (min == null) return;
    this.min = min;
    this.max = max;
    this.zAxis = min.getX() == max.getX();
    this.center = min.getMidpoint(max).add(new Vector(0.5, 0.5, 0.5));
    this.insideMin = min.clone().subtract(new Vector(zAxis ? 0 : -1, -1, zAxis ? -1 : 0));
    this.insideMax = max.clone().subtract(new Vector(zAxis ? 0 : 1, 1, zAxis ? 1 : 0));
    this.portalWidth = (byte) (!zAxis ? max.getX() - min.getX() : max.getZ() - min.getZ());
    this.portalHeight = (byte) (max.getY() - min.getY());

    box = BoundingBox.of(min, max.clone().add(new Vector(zAxis ? 1 : 0, 0, zAxis ? 0 : 1)));
  }

  /** Get the bottom corner of the portal */
  public Vector getMin() {
    return min;
  }

  /** Get the top corner of the portal */
  public Vector getMax() {
    return max;
  }

  /** Get the bottom corner of the portal (inside the portal) */
  public Vector getInsideMin() {
    return insideMin;
  }

  /** Get the top corner of the portal (inside the portal) */
  public Vector getInsideMax() {
    return insideMax;
  }

  /** Check if the portal is built along the Z Axis */
  public boolean iszAxis() {
    return zAxis;
  }

  /** Compare physical frames, independently of any fixed destination settings. */
  boolean matchesFrame(PortalGeometry other, boolean sameAxis, boolean sameSize) {
    boolean flat = getMin().getY() == getMax().getY();
    boolean otherFlat = other.getMin().getY() == other.getMax().getY();
    if (flat != otherFlat) return false;
    if (sameAxis && iszAxis() != other.iszAxis()) return false;
    if (!sameSize) return true;
    if (getPortalWidth() != other.getPortalWidth()) return false;
    // Both horizontal frames have zero height. Compare the second edge along Z.
    return flat
        ? getMax().getZ() - getMin().getZ() == other.getMax().getZ() - other.getMin().getZ()
        : getPortalHeight() == other.getPortalHeight();
  }

  /** Get the center of the portal */
  public Vector getCenter() {
    return center;
  }

  /** Get the width of the portal */
  public byte getPortalWidth() {
    return portalWidth;
  }

  /** Horizontal corner offset, including any fixed exit width. */
  public byte getPortalWidth(CustomPortal customPortal) {
    return PortalFrame.exitOffset(customPortal.getFixedExitPortalWidth(), portalWidth);
  }

  /** Get the height of the portal */
  public byte getPortalHeight() {
    return portalHeight;
  }

  /** Vertical corner offset, including any fixed exit height. */
  public byte getPortalHeight(CustomPortal customPortal) {
    return PortalFrame.exitOffset(customPortal.getFixedExitPortalHeight(), portalHeight);
  }

  /**
   * Override the instance of the PortalGeometry
   *
   * @param portal the portal to override the geometry for
   * @param geom the new instance of the portal geometry
   */
  public static void setCustomGeometry(CustomPortal portal, PortalGeometry geom) {
    customGeometry.put(portal, geom);
  }

  /** Get the PortalGeometry instance for the portal */
  public static PortalGeometry getPortalGeometry(CustomPortal portal) {
    return customGeometry.getOrDefault(portal, instance);
  }

  /** Release templates installed by addons when the addons are unloaded. */
  public static void resetCustomGeometries() {
    customGeometry.clear();
  }

  /**
   * Create PortalGeometry for a portal
   *
   * @param min the bottom corner of the portal
   * @param max the top corner of the portal
   */
  public PortalGeometry createGeometry(Vector min, Vector max) {
    return new PortalGeometry(min, max);
  }

  /** Check if there is a portal structure at the location */
  public PortalGeometry getPortal(CustomPortal customPortal, Location loc) {
    PortalGeometry geom = getPortal(customPortal, loc, false);
    return geom != null ? geom : getPortal(customPortal, loc, true);
  }

  /** Check if there is a portal structure at the location */
  public PortalGeometry getPortal(CustomPortal customPortal, Location loc, boolean zAxis) {

    var frame =
        PortalFrame.vertical(customPortal, loc, zAxis, block -> isFrameBlock(customPortal, block));
    return frame == null ? null : new PortalGeometry(frame.min(), frame.max());
  }

  /** Check the live block against the material rules used to detect this frame. */
  public boolean isFrameBlock(CustomPortal type, Block block) {
    return type.isPortalBlock(block);
  }

  /**
   * Check if the location is inside the portal
   *
   * @param location the location
   * @param outside true to include the frame of the portal
   * @param corner true to include the corners of the portal
   */
  public boolean isInside(Location location, boolean outside, boolean corner) {
    int x = location.getBlockX();
    int y = location.getBlockY();
    int z = location.getBlockZ();
    Vector min = outside ? this.min : this.insideMin;
    Vector max = outside ? this.max : this.insideMax;

    if (zAxis ? x != min.getBlockX() : z != min.getBlockZ()) return false;
    int side = zAxis ? z : x;
    double start = zAxis ? min.getZ() : min.getX();
    double end = zAxis ? max.getZ() : max.getX();
    if (outside
        && !corner
        && (side == start || side == end)
        && (y == min.getY() || y == max.getY())) return false;

    return y >= min.getY() && y <= max.getY() && side >= start && side <= end;
  }

  /** Block offsets from the minimum to the maximum corner the exit builder will use. */
  protected Vector getExitSpan(CustomPortal type) {
    int width = getPortalWidth(type);
    int height = getPortalHeight(type);
    return iszAxis() ? new Vector(0, height, width) : new Vector(width, height, 0);
  }

  /**
   * Build a portal
   *
   * @param newLocation the location to build the portal
   * @param destinationWorld the world to build the portal at
   * @param customPortal
   */
  public void buildPortal(Location newLocation, World destinationWorld, CustomPortal customPortal) {
    placeFrame(newLocation, destinationWorld, customPortal, getExitSpan(customPortal));
  }

  /** Place this exact entrance. Fixed exit settings apply only to the destination. */
  public void buildEntrance(Location location, World world, CustomPortal type) {
    if (type.getFixedExitPortalWidth() == -1 && type.getFixedExitPortalHeight() == -1) {
      // Respect existing add-ons that customize the normal build method.
      buildPortal(location, world, type);
      return;
    }
    placeFrame(location, world, type, getMax().clone().subtract(getMin()));
  }

  /** Place the supplied block offsets using this provider's frame materials. */
  protected void placeFrame(
      Location newLocation, World destinationWorld, CustomPortal customPortal, Vector span) {

    newLocation = newLocation.getBlock().getLocation();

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
          block.setBlockData(
              customPortal
                  .getAxisOrFace()
                  .getNewData(customPortal.getOutsideMaterial().createBlockData()));

          // build platform
          if (y == newLocation.getY()
              && !((side == (zAxis ? newLocation.getZ() : newLocation.getX()))
                  || side == maxSide)) {
            Block platformBlock1 = block.getRelative(!zAxis ? BlockFace.NORTH : BlockFace.WEST);
            if (!platformBlock1.getType().isSolid()) {
              platformBlock1.setBlockData(
                  customPortal
                      .getAxisOrFace()
                      .getNewData(customPortal.getOutsideMaterial().createBlockData()));
            }
            Block platformBlock2 = block.getRelative(!zAxis ? BlockFace.SOUTH : BlockFace.EAST);
            if (!platformBlock2.getType().isSolid()) {
              platformBlock2.setBlockData(
                  customPortal
                      .getAxisOrFace()
                      .getNewData(customPortal.getOutsideMaterial().createBlockData()));
            }
          }
        } else {
          block.setType(Material.AIR);
        }
      }
    }
  }

  public static PortalGeometry nullGeometry() {
    return new PortalGeometry(null, null);
  }

  public BoundingBox getBoundingBox() {
    return box;
    //		if (zAxis) {
    //			return box.clone().expand(new Vector(0,1,-1));
    //		} else {
    //			return box.clone().expand(new Vector(1,1,0));
    //		}
  }
}

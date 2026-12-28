package me.xxastaspastaxx.dimensions;

import java.util.Locale;
import org.bukkit.Axis;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.Orientable;

/**
 * Is used to combine <a
 * href="https://hub.spigotmc.org/javadocs/spigot/org/bukkit/block/data/Orientable.html">Orientable</a>
 * & <a
 * href="https://hub.spigotmc.org/javadocs/spigot/org/bukkit/block/data/Directional.html">Directional</a>
 */
public class AxisOrFace {

  private Axis axis;
  private BlockFace face;

  /**
   * Stores the axis or the face if there is a value of the given string in any of these enums
   *
   * @param axisOrFace String value of <a
   *     href="https://hub.spigotmc.org/javadocs/spigot/org/bukkit/Axis.html">Axis</a> or <a
   *     href="https://hub.spigotmc.org/javadocs/spigot/org/bukkit/block/data/BlockData.html">BlockFace</a>
   */
  public AxisOrFace(String axisOrFace) {

    String name = axisOrFace.trim().toUpperCase(Locale.ROOT);
    if (name.equals("ALL")) return;
    try {
      axis = Axis.valueOf(name);
    } catch (IllegalArgumentException notAxis) {
      try {
        face = BlockFace.valueOf(name);
      } catch (IllegalArgumentException notFace) {
        // Retain unrestricted matching for legacy values that name neither enum.
      }
    }
  }

  /** Whether this block can be placed with the requested orientation. */
  public boolean supports(BlockData blockData) {
    if (axis != null) return blockData instanceof Orientable data && data.getAxes().contains(axis);
    if (face != null)
      return blockData instanceof Directional data && data.getFaces().contains(face);
    return true;
  }

  /** Apply a supported orientation, leaving other blocks unchanged. */
  public BlockData getNewData(BlockData blockData) {
    if (!supports(blockData)) return blockData;
    if (axis != null) ((Orientable) blockData).setAxis(axis);
    else if (face != null) ((Directional) blockData).setFacing(face);
    return blockData;
  }

  /** Match the actual orientation without assuming all materials are directional. */
  public boolean isData(BlockData blockData) {
    if (axis != null) return blockData instanceof Orientable data && data.getAxis() == axis;
    if (face != null) return blockData instanceof Directional data && data.getFacing() == face;
    return true;
  }
}

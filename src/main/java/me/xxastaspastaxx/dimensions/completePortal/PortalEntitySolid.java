package me.xxastaspastaxx.dimensions.completePortal;

import me.xxastaspastaxx.dimensions.DimensionsUtils;
import org.bukkit.Location;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;

/**
 * PortalEntity class for blocks that are not solid and dont have to be spawned as falling blocks
 */
public class PortalEntitySolid extends PortalEntity {

  private BlockData blockdata;
  private boolean isFallback;

  /**
   * Construct PortalEntity with the blockData to place
   *
   * @param location the location of the block
   * @param blockData the block data to place
   * @param isFallback whether the entity is a fallback for older clients
   */
  public PortalEntitySolid(Location location, BlockData blockData, boolean isFallback) {
    super(location);
    this.blockdata = blockData;
    this.isFallback = isFallback;
  }

  void removeForViewers(PortalRemoval removal) {
    removal.blocks(getLocation(), isFallback, null);
  }

  /** Send block change (block data) to the player */
  public void summon(Player p) {
    if (isFallback && DimensionsUtils.playerSupportsSprites(p)) return;
    p.sendBlockChange(getLocation(), blockdata);
  }

  /** Reveal the current world block after removing the client-only display. */
  public void destroy(Player p) {
    if (isFallback && DimensionsUtils.playerSupportsSprites(p)) return;
    p.sendBlockChange(getLocation(), getLocation().getBlock().getBlockData());
  }
}

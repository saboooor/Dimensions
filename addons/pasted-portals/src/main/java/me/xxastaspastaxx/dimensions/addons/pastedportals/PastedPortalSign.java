package me.xxastaspastaxx.dimensions.addons.pastedportals;

import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsUtils;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.completePortal.PortalGeometry;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalIgniteCause;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.Sign;
import org.bukkit.block.sign.Side;
import org.bukkit.entity.Player;

/** Reads a pasted portal marker on the thread that owns its block. */
public final class PastedPortalSign {
  private PastedPortalSign() {}

  public static boolean ignite(Block block, Player actor) {
    if (block.getType() != Material.OAK_WALL_SIGN || !(block.getState() instanceof Sign sign))
      return false;
    if (!"[DIMENSIONS]".equals(DimensionsUtils.getSignLine(sign, Side.FRONT, 0))) return false;
    var portal =
        Dimensions.getCustomPortalManager()
            .getCustomPortal(DimensionsUtils.getSignLine(sign, Side.FRONT, 1));
    if (portal == null || !portal.isEnabled() || !portal.isAllowedWorld(block.getWorld()))
      return false;

    var manager = Dimensions.getCompletePortalManager();
    var location = block.getLocation();
    if (manager.getCompletePortal(location, false, false) != null) return false;

    // The frame detector needs air at the ignition point. Restore the full sign snapshot on
    // failure, unless an event listener has already replaced the block.
    boolean lit = false;
    block.setType(Material.AIR, false);
    try {
      var geometry = PortalGeometry.getPortalGeometry(portal).getPortal(portal, location);
      if (geometry == null) return false;
      lit =
          manager.createNew(
                  new CompletePortal(portal, block.getWorld(), geometry),
                  actor,
                  CustomPortalIgniteCause.PLUGIN,
                  null)
              != null;
      return lit;
    } finally {
      if (!lit && block.getType() == Material.AIR) sign.update(true, false);
    }
  }
}

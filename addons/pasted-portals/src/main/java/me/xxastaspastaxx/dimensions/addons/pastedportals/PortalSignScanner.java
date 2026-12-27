package me.xxastaspastaxx.dimensions.addons.pastedportals;

import java.util.function.Predicate;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsScheduler;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.plugin.Plugin;

/** Find sign markers at any build height without loading chunks or taking block snapshots. */
public final class PortalSignScanner {
  private PortalSignScanner() {}

  /** Scan the loaded chunks intersecting an inclusive rectangle of block coordinates. */
  public static void scanArea(Plugin plugin, World world, int minX, int minZ, int maxX, int maxZ) {
    if (world == null || maxX < minX || maxZ < minZ) return;
    Predicate<Block> inside =
        block ->
            block.getX() >= minX
                && block.getX() <= maxX
                && block.getZ() >= minZ
                && block.getZ() <= maxZ;
    for (int x = minX >> 4; x <= maxX >> 4; x++) {
      for (int z = minZ >> 4; z <= maxZ >> 4; z++) {
        if (world.isChunkLoaded(x, z)) scanChunk(plugin, world, x, z, inside);
      }
    }
  }

  public static void scanChunk(Plugin plugin, World world, int x, int z, Predicate<Block> inside) {
    var manager = Dimensions.getCompletePortalManager();
    var anchor = new Location(world, x << 4, 0, z << 4);
    DimensionsScheduler.run(
        plugin,
        anchor,
        () -> {
          if (Dimensions.getCompletePortalManager() != manager || !world.isChunkLoaded(x, z))
            return;
          var chunk = world.getChunkAt(x, z);
          var signs =
              chunk.getTileEntities(
                  block -> block.getType() == Material.OAK_WALL_SIGN && inside.test(block), false);
          for (var state : signs) PastedPortalSign.ignite(state.getBlock(), null);
        });
  }
}

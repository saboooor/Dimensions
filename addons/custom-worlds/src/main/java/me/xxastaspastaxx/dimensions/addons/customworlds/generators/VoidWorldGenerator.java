package me.xxastaspastaxx.dimensions.addons.customworlds.generators;

import java.util.Random;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.generator.WorldInfo;

/** No vanilla generation stages. An optional spawn pad is confined to the origin chunk. */
public final class VoidWorldGenerator extends WorldGenerator {
  private static final int CENTER = 8;
  private final boolean platform;

  public VoidWorldGenerator(boolean platform) {
    this.platform = platform;
  }

  private static int spawnHeight(WorldInfo world) {
    return Math.clamp(64, world.getMinHeight() + 1, world.getMaxHeight() - 2);
  }

  @Override
  public Location getFixedSpawnLocation(World world, Random random) {
    // Avoid searching for a naturally generated surface in empty chunks.
    return new Location(world, CENTER + 0.5, spawnHeight(world), CENTER + 0.5);
  }

  @Override
  public void generateNoise(
      WorldInfo world, Random random, int chunkX, int chunkZ, ChunkData data) {
    if (!platform || chunkX != 0 || chunkZ != 0) return;
    int y = spawnHeight(world);
    data.setRegion(CENTER - 1, y - 1, CENTER - 1, CENTER + 2, y, CENTER + 2, Material.BEDROCK);
  }

  @Override
  public int getBaseHeight(WorldInfo world, Random random, int x, int z, HeightMap heightMap) {
    if (platform && x >= CENTER - 1 && x <= CENTER + 1 && z >= CENTER - 1 && z <= CENTER + 1)
      return spawnHeight(world);
    return world.getMinHeight();
  }
}

package me.xxastaspastaxx.dimensions.addons.customworlds.generators;

import java.util.List;
import java.util.Random;
import me.xxastaspastaxx.dimensions.addons.customworlds.FastNoiseLite;
import org.bukkit.Material;
import org.bukkit.generator.WorldInfo;

public class DefaultWorldGenerator extends WorldGenerator {
  private final FastNoiseLite terrainNoise = new FastNoiseLite();
  private final FastNoiseLite detailNoise = new FastNoiseLite();

  private static final List<Material> SURFACE =
      List.of(Material.DIRT, Material.COARSE_DIRT, Material.SAND, Material.GRAVEL);
  private static final List<Material> ORES =
      List.of(
          Material.COAL_ORE,
          Material.IRON_ORE,
          Material.REDSTONE_ORE,
          Material.LAPIS_ORE,
          Material.GOLD_ORE,
          Material.DIAMOND_ORE);

  public DefaultWorldGenerator() {
    // Set frequencies
    terrainNoise.SetFrequency(0.001f);
    detailNoise.SetFrequency(0.05f);

    // Add fractals
    terrainNoise.SetFractalType(FastNoiseLite.FractalType.FBm);
    terrainNoise.SetFractalOctaves(5);
  }

  @Override
  public void generateNoise(
      WorldInfo worldInfo, Random random, int chunkX, int chunkZ, ChunkData chunkData) {
    int minY = chunkData.getMinHeight();
    int endY = Math.min(chunkData.getMaxHeight(), 130);
    if (minY >= endY) return;
    int baseX = chunkX * 16, baseZ = chunkZ * 16;
    // The generator is shared across regions. Column scratch data belongs to this call.
    float[] heights = new float[256];
    if (endY > 1) {
      for (int x = 0; x < 16; x++) {
        for (int z = 0; z < 16; z++) {
          float noise =
              terrainNoise.GetNoise(baseX + x, baseZ + z) * 2
                  + detailNoise.GetNoise(baseX + x, baseZ + z) / 10;
          heights[x * 16 + z] = 65 + noise * 30;
        }
      }
    }

    // Keep the order of block visits and all random draws stable for existing worlds.
    for (int y = minY; y < endY; y++) {
      for (int x = 0; x < 16; x++) {
        for (int z = 0; z < 16; z++) {
          if (y < 1) {
            random.nextInt(1); // The original single-material bedrock layer consumed a draw.
            chunkData.setBlock(x, y, z, Material.BEDROCK);
            continue;
          }
          float surface = heights[x * 16 + z];
          if (y >= surface) {
            if (y < 62) chunkData.setBlock(x, y, z, Material.WATER);
            continue;
          }
          float depth = surface - y;
          double threshold = Math.min(.1 * Math.pow(depth, 2) - 1, -.3);
          if (detailNoise.GetNoise(baseX + x, y, baseZ + z) <= threshold) continue;
          Material material;
          if (depth < 1 && y > 63) material = Material.GRASS_BLOCK;
          else if (depth < 5) material = SURFACE.get(random.nextInt(SURFACE.size()));
          else material = stoneOrOre(chunkData, random, x, y, z);
          chunkData.setBlock(x, y, z, material);
        }
      }
    }
  }

  private static Material stoneOrOre(ChunkData data, Random random, int x, int y, int z) {
    Material block = Material.STONE;
    if (random.nextFloat() < 0.002) {
      block = ORES.get(Math.min(random.nextInt(ORES.size()), random.nextInt(ORES.size())));
    }
    block = spread(block, data.getType(Math.max(x - 1, 0), y, z), random);
    block = spread(block, data.getType(x, y - 1, z), random);
    return spread(block, data.getType(x, y, Math.max(z - 1, 0)), random);
  }

  private static Material spread(Material block, Material neighbour, Random random) {
    int ore = ORES.indexOf(neighbour);
    return ore >= 0 && random.nextFloat() < -0.01 * ore + 0.4 ? neighbour : block;
  }
}

package me.xxastaspastaxx.dimensions.addons.customworlds.generators;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.Random;
import org.bukkit.Material;
import org.bukkit.generator.ChunkGenerator.ChunkData;
import org.junit.jupiter.api.Test;

class DefaultWorldGeneratorTest {
  private static final DefaultWorldGenerator generator = new DefaultWorldGenerator();

  private static String generate(int x, int z, int min, int max, long seed) {
    Material[] blocks = new Material[(max - min) * 256];
    Arrays.fill(blocks, Material.AIR);
    ChunkData data =
        (ChunkData)
            Proxy.newProxyInstance(
                ChunkData.class.getClassLoader(),
                new Class<?>[] {ChunkData.class},
                (obj, method, args) -> {
                  if (method.getName().equals("getMinHeight")) return min;
                  if (method.getName().equals("getMaxHeight")) return max;
                  int index = ((int) args[1] - min) * 256 + (int) args[0] * 16 + (int) args[2];
                  switch (method.getName()) {
                    case "getType":
                      return index < 0 || index >= blocks.length ? Material.AIR : blocks[index];
                    case "setBlock":
                      blocks[index] = (Material) args[3];
                      return null;
                    default:
                      throw new UnsupportedOperationException(method.getName());
                  }
                });
    Random random = new Random(seed);
    generator.generateNoise(null, random, x, z, data);
    int hash = 1;
    for (Material block : blocks) hash = hash * 31 + block.name().hashCode();
    return hash + ":" + random.nextLong();
  }

  // Each signature covers every material in y/x/z order and the next PRNG value.
  // Captured from the original per-block generator before caching column heights.
  @Test
  void seededTerrainAndRandomStreamRemainStable() {
    assertEquals("1300157110:2457784425496416127", generate(0, 0, -64, 320, 0));
    assertEquals("-1096384099:-3941235587727814020", generate(-98, 151, 0, 128, 77));
    assertEquals("533443606:-2231911458238633299", generate(37, -5, -5, 60, 984351));
    assertEquals("1643135318:5804128311593835805", generate(1832, 1693, 1, 8, 9324));
    assertEquals("261095425:231561109978840233", generate(1, 1, -64, 0, 4));
  }
}

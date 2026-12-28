package me.xxastaspastaxx.dimensions.addons.customworlds.generators;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.Random;
import org.bukkit.HeightMap;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.generator.ChunkGenerator.ChunkData;
import org.junit.jupiter.api.Test;

class VoidWorldGeneratorTest {
  private final World world = mock(World.class);
  private final Random random = new Random(1234);
  private final ChunkData data = mock(ChunkData.class);

  @Test
  void plainVoidWritesNothingEvenAtSpawnAndSkipsVanillaStages() {
    var generator = WorldGenerator.valueOf("VOID");
    when(world.getMinHeight()).thenReturn(-64);
    when(world.getMaxHeight()).thenReturn(320);
    generator.generateNoise(world, random, 0, 0, data);
    generator.generateSurface(world, random, 0, 0, data);
    generator.generateCaves(world, random, 0, 0, data);
    verifyNoInteractions(data);
    assertFalse(generator.shouldGenerateNoise(world, random, 0, 0));
    assertFalse(generator.shouldGenerateSurface(world, random, 0, 0));
    assertFalse(generator.shouldGenerateDecorations(world, random, 0, 0));
    assertFalse(generator.shouldGenerateStructures(world, random, 0, 0));
    assertFalse(generator.shouldGenerateCaves(world, random, 0, 0));
    assertFalse(generator.shouldGenerateMobs(world, random, 0, 0));
    assertEquals(-64, generator.getBaseHeight(world, random, 8, 8, HeightMap.WORLD_SURFACE));
    var spawn = generator.getFixedSpawnLocation(world, random);
    assertEquals(64, spawn.getBlockY());
    assertEquals(8.5, spawn.getX());
    assertEquals(8.5, spawn.getZ());
  }

  @Test
  void aThreeByThreePadOnlyAffectsTheOriginChunkAndLeavesHeadroom() {
    var generator = new VoidWorldGenerator(true);
    when(world.getMinHeight()).thenReturn(-32);
    when(world.getMaxHeight()).thenReturn(48);
    generator.generateNoise(world, random, 0, -1, data);
    generator.generateNoise(world, random, 1, 0, data);
    verifyNoInteractions(data);
    generator.generateNoise(world, random, 0, 0, data);
    verify(data).setRegion(7, 45, 7, 10, 46, 10, Material.BEDROCK);
    verifyNoMoreInteractions(data);
    assertEquals(46, generator.getFixedSpawnLocation(world, random).getBlockY());
    for (int x = 6; x < 11; x++)
      for (int z = 6; z < 11; z++)
        assertEquals(
            x >= 7 && x <= 9 && z >= 7 && z <= 9 ? 46 : -32,
            generator.getBaseHeight(world, random, x, z, HeightMap.WORLD_SURFACE));
  }
}

package me.xxastaspastaxx.dimensions.customportal;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.LinkedHashMap;
import me.xxastaspastaxx.dimensions.DimensionsUtils;
import org.bukkit.entity.EntityType;
import org.junit.jupiter.api.Test;

class SpawnChanceTest {
  @Test
  void spawnChanceUsesExactlyOneHundredPossibleOutcomes() {
    var type = mock(CustomPortal.class);
    var chances = new LinkedHashMap<EntityType, Integer>();
    when(type.getEntitySpawnList()).thenReturn(chances);
    when(type.getNextSpawn()).thenCallRealMethod();
    try (var random = mockStatic(DimensionsUtils.class)) {
      random.when(() -> DimensionsUtils.getRandom(1, 100)).thenReturn(1, 100, 1);
      chances.put(EntityType.COW, 0);
      assertNull(type.getNextSpawn());
      chances.put(EntityType.COW, 99);
      assertNull(type.getNextSpawn());
      chances.put(EntityType.COW, 1);
      assertEquals(EntityType.COW, type.getNextSpawn());
      random.when(() -> DimensionsUtils.getRandom(1, 100)).thenReturn(100);
      chances.put(EntityType.COW, 100);
      assertEquals(EntityType.COW, type.getNextSpawn());
    }
  }
}

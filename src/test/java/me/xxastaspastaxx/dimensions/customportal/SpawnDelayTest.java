package me.xxastaspastaxx.dimensions.customportal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import org.bukkit.entity.EntityType;
import org.junit.jupiter.api.Test;

class SpawnDelayTest {
  private static CustomPortal portal(String delay) {
    var time = SpawnDelay.parse(delay);
    var entries = new HashMap<EntityType, Integer>();
    entries.put(EntityType.ZOMBIE, 10);
    return new CustomPortal(
        "test",
        "test",
        true,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        4,
        15,
        14,
        3,
        "world",
        false,
        -1,
        -1,
        List.of("all"),
        4,
        true,
        0,
        true,
        true,
        new HashMap<>(),
        time.minMillis(),
        time.maxMillis(),
        entries,
        1);
  }

  @Test
  void existingNumbersRemainMillisecondsAndExplicitUnitsAreEquivalent() {
    for (String input : List.of("5000", "5000ms", "5s", "100t", " 100 T ")) {
      var portal = portal(input);
      assertTrue(portal.canSpawnEntities());
      assertEquals(5000, portal.getMinSpawnTime());
      assertEquals(5000, portal.getMaxSpawnTime());
      assertEquals(100, portal.getSpawnDelay());
    }
    for (String input : List.of("5000-10000", "5s - 10s", "5-10s", "100t-10s", "10s-5s")) {
      var portal = portal(input);
      assertEquals(5000, portal.getSpawnDelayMin());
      assertEquals(10000, portal.getSpawnDelayMax());
      int ticks = portal.getSpawnDelay();
      assertTrue(ticks >= 100 && ticks <= 200);
    }
  }

  @Test
  void zeroDisablesSpawningAndShortOrExtremeRangesCannotScheduleZeroTicks() {
    var disabled = portal("0");
    assertFalse(disabled.canSpawnEntities());
    assertEquals(0, disabled.getSpawnDelay());
    assertEquals(1, portal("1ms").getSpawnDelay());
    assertEquals(1, portal("0-49").getSpawnDelay());
    assertEquals(Integer.MAX_VALUE / 50, portal("2147483647").getSpawnDelay());
    assertTrue(portal("0-2147483647").getSpawnDelay() > 0);
  }

  @Test
  void malformedDurationsAndOverflowAreRejectedBeforeScheduling() {
    for (String input : List.of("", "-5", "1t-", "1h", "1-2-3", "over 9000")) {
      assertThrows(IllegalArgumentException.class, () -> SpawnDelay.parse(input));
    }
    assertThrows(ArithmeticException.class, () -> SpawnDelay.parse("2147483647s"));
  }
}

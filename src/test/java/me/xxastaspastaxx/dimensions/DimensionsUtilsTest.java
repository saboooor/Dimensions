package me.xxastaspastaxx.dimensions;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.bukkit.Axis;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.data.Orientable;
import org.junit.jupiter.api.Test;

class DimensionsUtilsTest {
  @Test
  void randomBoundsIncludeSingletonsAndDoNotOverflowLargeRanges() {
    assertEquals(
        Integer.MAX_VALUE, DimensionsUtils.getRandom(Integer.MAX_VALUE, Integer.MAX_VALUE));
    assertEquals(-42, DimensionsUtils.getRandom(-42, -42));
    for (int i = 0; i < 100; i++) {
      assertTrue(DimensionsUtils.getRandom(Integer.MIN_VALUE, 0) <= 0);
    }
    assertThrows(IllegalArgumentException.class, () -> DimensionsUtils.getRandom(1, 0));
  }

  @Test
  void sendingAnEffectOnAnotherAxisCannotChangeAPreviousPacket() {
    try (var bukkit = mockStatic(Bukkit.class)) {
      bukkit
          .when(() -> Bukkit.createBlockData(Material.NETHER_PORTAL))
          .thenAnswer(invocation -> mock(Orientable.class));
      var x = (Orientable) DimensionsUtils.getNetherPortalEffect(false);
      var z = (Orientable) DimensionsUtils.getNetherPortalEffect(true);
      assertNotSame(x, z);
      verify(x, only()).setAxis(Axis.X);
      verify(z, only()).setAxis(Axis.Z);
    }
  }
}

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

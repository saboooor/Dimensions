package me.xxastaspastaxx.dimensions.customportal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mockStatic;

import java.util.HashMap;
import java.util.List;
import me.xxastaspastaxx.dimensions.DimensionsUtils;
import org.bukkit.Bukkit;
import org.junit.jupiter.api.Test;

class PortalDisplayTest {
  private static CustomPortal portal(int light, float opacity) {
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
        light,
        true,
        true,
        new HashMap<>(),
        0,
        0,
        new HashMap<>(),
        opacity);
  }

  @Test
  void fileAndAddonValuesCanAlwaysBePackedAsLightLevels() {
    try (var bukkit = mockStatic(Bukkit.class)) {
      for (int raw : new int[] {Integer.MIN_VALUE, -1, 0, 7, 15, 16, Integer.MAX_VALUE}) {
        int expected = Math.max(0, Math.min(15, raw));
        var portal = portal(raw, 1);
        assertEquals(expected, portal.getLightLevel());
        portal.setLightLevel(3);
        assertEquals(3, portal.getLightLevel());
        portal.setLightLevel(raw);
        assertEquals(
            (expected << 4) | (expected << 20),
            DimensionsUtils.packBrightness(portal.getLightLevel()));
      }
    }
  }

  @Test
  void opacityCannotWrapWhenConvertedToAByte() {
    assertEquals(0f, portal(0, -0.1f).getOpacity());
    assertEquals(0.5f, portal(0, 0.5f).getOpacity());
    assertEquals(1f, portal(0, 1.1f).getOpacity());
    assertEquals(1f, portal(0, Float.NaN).getOpacity());
    assertEquals(1f, portal(0, Float.POSITIVE_INFINITY).getOpacity());
  }
}

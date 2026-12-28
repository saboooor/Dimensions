package me.xxastaspastaxx.dimensions.settings;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.logging.Logger;
import me.xxastaspastaxx.dimensions.Dimensions;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SettingsReloadTest {
  private final Dimensions plugin = mock(Dimensions.class);
  private final YamlConfiguration config = new YamlConfiguration();
  private final Logger logger = mock(Logger.class);

  @BeforeEach
  void prepare() {
    when(plugin.getConfig()).thenReturn(config);
    when(plugin.getLogger()).thenReturn(logger);
  }

  @AfterEach
  void reset() {
    when(plugin.getConfig()).thenReturn(new YamlConfiguration());
    new DimensionsSettings(plugin);
    try (var bukkit = mockStatic(Bukkit.class)) {
      bukkit.when(Bukkit::getWorlds).thenReturn(List.of());
      DimensionsSettings.setDefaultWorld();
    }
  }

  @Test
  void invalidSettingsAreIsolatedAndRemovedKeysRevertToDefaults() {
    config.set("enablePortalLighting", false);
    config.set("updateEveryTick", 4);
    new DimensionsSettings(plugin);
    assertFalse(DimensionsSettings.enablePortalLighting);
    assertEquals(4L, DimensionsSettings.updateEveryTick);
    var next = new YamlConfiguration();
    next.set("searchRadius", "bad");
    next.set("updateEveryTick", 0);
    next.set("listenToEvents", List.of(17));
    next.set("enableEntitiesTeleport", true);
    next.set("prefix", "New prefix");
    when(plugin.getConfig()).thenReturn(next);
    new DimensionsSettings(plugin);
    assertTrue(DimensionsSettings.enablePortalLighting);
    assertEquals(128, DimensionsSettings.searchRadius);
    assertEquals(7L, DimensionsSettings.updateEveryTick);
    assertTrue(DimensionsSettings.listenToEvents.contains("PLUGIN"));
    assertTrue(DimensionsSettings.enableEntitiesTeleport);
    assertEquals("New prefix", DimensionsSettings.prefix);
    assertEquals("bad", next.get("searchRadius"));
    verify(logger).warning(contains("updateEveryTick"));
  }

  @Test
  void invalidRangesUseWorldBoundsAndUnloadedFallbackUsesTheFirstWorld() {
    World world = mock(World.class);
    WorldBorder border = mock(WorldBorder.class);
    when(world.getWorldBorder()).thenReturn(border);
    when(border.getSize()).thenReturn(3000d);
    when(world.getName()).thenReturn("home");
    when(world.getMinHeight()).thenReturn(-64);
    when(world.getMaxHeight()).thenReturn(320);
    config.set("fallbackWorld", "missing");
    config.set("Worlds.home.Size", 0);
    config.set("Worlds.home.MinHeight", 90);
    config.set("Worlds.home.MaxHeight", 90);
    new DimensionsSettings(plugin);
    try (var bukkit = mockStatic(Bukkit.class)) {
      bukkit.when(Bukkit::getWorlds).thenReturn(List.of(world));
      bukkit.when(() -> Bukkit.getWorld("home")).thenReturn(world);
      DimensionsSettings.setDefaultWorld();
      assertSame(world, DimensionsSettings.fallbackWorld);
      var loaded = DimensionsSettings.getWorldConfiguration(world);
      assertEquals(3000d, loaded.getSize());
      assertEquals(-64, loaded.getMinHeight());
      assertEquals(320, loaded.getMaxHeight());
      config.set("Worlds.home.Size", 42d);
      config.set("Worlds.home.MaxHeight", 160);
      DimensionsSettings.setDefaultWorld();
      loaded = DimensionsSettings.getWorldConfiguration(world);
      assertEquals(42d, loaded.getSize());
      assertEquals(90, loaded.getMinHeight());
      assertEquals(160, loaded.getMaxHeight());
    }
  }
}

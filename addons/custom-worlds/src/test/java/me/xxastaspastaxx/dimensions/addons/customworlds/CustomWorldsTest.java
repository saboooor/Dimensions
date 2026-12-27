package me.xxastaspastaxx.dimensions.addons.customworlds;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.logging.Logger;
import me.xxastaspastaxx.dimensions.addons.customworlds.generators.WorldGenerator;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import org.bukkit.Bukkit;
import org.bukkit.UnsafeValues;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class CustomWorldsTest {
  private final CustomPortal portal = mock(CustomPortal.class);
  private final DimensionsCustomWorlds addon = new DimensionsCustomWorlds();
  private final YamlConfiguration config = new YamlConfiguration();

  @Test
  void unconfiguredPortalsDoNotScheduleWorkOrCreateWorlds() {
    try (var bukkit = mockStatic(Bukkit.class)) {
      addon.registerPortal(config, portal);
      bukkit.verifyNoInteractions();
      verifyNoInteractions(portal);
    }
  }

  @Test
  @SuppressWarnings("deprecation")
  void normalIsTheDefaultAndAnExistingWorldIsReused() {
    var world = mock(World.class);
    when(portal.getWorldName()).thenReturn("new_world");
    config.set("Addon.WorldGenerator.Name", "default");
    config.set("Addon.WorldGenerator.Seed", 12345L);
    try (var bukkit = mockStatic(Bukkit.class)) {
      bukkit.when(Bukkit::getUnsafe).thenReturn(mock(UnsafeValues.class));
      bukkit.when(() -> Bukkit.getWorld("new_world")).thenReturn(null, world);
      bukkit.when(() -> Bukkit.createWorld(any(WorldCreator.class))).thenReturn(world);
      addon.registerPortal(config, portal);
      addon.registerPortal(config, portal);
      var creator = ArgumentCaptor.forClass(WorldCreator.class);
      bukkit.verify(() -> Bukkit.createWorld(creator.capture()));
      assertEquals("new_world", creator.getValue().name());
      assertEquals(World.Environment.NORMAL, creator.getValue().environment());
      assertSame(WorldGenerator.DEFAULT, creator.getValue().generator());
      assertEquals(12345L, creator.getValue().seed());
    }
  }

  @Test
  void anUnknownGeneratorCannotAccidentallyCreateVanillaTerrain() {
    when(portal.getWorldName()).thenReturn("another");
    config.set("Addon.WorldGenerator.Name", "unknown");
    try (var bukkit = mockStatic(Bukkit.class)) {
      bukkit.when(Bukkit::getLogger).thenReturn(mock(Logger.class));
      addon.registerPortal(config, portal);
      bukkit.verify(() -> Bukkit.createWorld(any(WorldCreator.class)), never());
    }
  }
}

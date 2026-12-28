package me.xxastaspastaxx.dimensions.customportal;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PortalConfigurationTest {
  @TempDir Path directory;

  @Test
  void updatesTheOriginalYamlAndPreservesNewerEdits() throws Exception {
    Path file = directory.resolve("lobby.yaml");
    Files.writeString(file, "DisplayName: First\n");
    var current = new PortalConfiguration(file);
    Files.writeString(file, "DisplayName: Updated\n");
    PortalConfiguration.update(
        current, config -> config.set("Addon.Hub.Portals.List", List.of("a,1,2,3")));
    assertEquals("Updated", current.getString("DisplayName"));
    var saved = new PortalConfiguration(file);
    assertEquals("Updated", saved.getString("DisplayName"));
    assertEquals(List.of("a,1,2,3"), saved.getStringList("Addon.Hub.Portals.List"));
    try (var entries = Files.list(directory)) {
      assertEquals(List.of(file), entries.toList());
    }
  }

  @Test
  void rejectsDamagedMissingAndUnsourcedDefinitionsWithoutChangingTheirData() throws Exception {
    Path file = directory.resolve("portal.yml");
    Files.writeString(file, "Value: 1\n");
    var config = new PortalConfiguration(file);
    String broken = "Value: [invalid";
    Files.writeString(file, broken);
    assertThrows(
        InvalidConfigurationException.class,
        () -> PortalConfiguration.update(config, c -> c.set("Value", 2)));
    assertEquals(broken, Files.readString(file));
    Files.delete(file);
    assertThrows(
        IOException.class, () -> PortalConfiguration.update(config, c -> c.set("Value", 3)));
    assertThrows(
        IOException.class,
        () -> PortalConfiguration.update(new YamlConfiguration(), c -> c.set("Value", 4)));
    assertEquals(1, config.getInt("Value"));
    assertTrue(Files.notExists(file));
  }

  @Test
  void concurrentCommandsPreserveBothChangesAndFailedEditsDoNotLeak() throws Exception {
    Path file = directory.resolve("portal.yml");
    Files.writeString(file, "Value: 1\n");
    var config = new PortalConfiguration(file);
    assertThrows(
        IllegalStateException.class,
        () ->
            PortalConfiguration.update(
                config,
                c -> {
                  c.set("Value", 2);
                  throw new IllegalStateException("invalid item");
                }));
    assertEquals(1, config.getInt("Value"));
    try (var tasks = Executors.newFixedThreadPool(2)) {
      var a =
          tasks.submit(
              () -> {
                PortalConfiguration.update(
                    config, c -> c.set("Addon.Hub.Portals.List", List.of("a,1,2,3")));
                return null;
              });
      var b =
          tasks.submit(
              () -> {
                PortalConfiguration.update(
                    config, c -> c.set("Addon.CustomLighter.FrameBlock", "minecraft:stone"));
                return null;
              });
      a.get(5, TimeUnit.SECONDS);
      b.get(5, TimeUnit.SECONDS);
    }
    var saved = new PortalConfiguration(file);
    assertEquals("minecraft:stone", saved.getString("Addon.CustomLighter.FrameBlock"));
    assertEquals(List.of("a,1,2,3"), saved.getStringList("Addon.Hub.Portals.List"));
    assertEquals(1, saved.getInt("Value"));
  }
}

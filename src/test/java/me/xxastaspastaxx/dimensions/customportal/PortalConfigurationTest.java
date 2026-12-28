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
  void existingExitAndLightingOptionsWinDuringMigration() throws Exception {
    Path file = directory.resolve("custom.yaml");
    Files.writeString(
        file,
        """
        Options:
          BuildExitPortal: true
          ExitPortal:
            Enable: false
            FixedWidth: 8
            FixedHeight: 11
          LightLevel: 0
        Addon:
          LightAPI:
            Level: 12
            Mode: custom
        """);
    var config = new PortalConfiguration(file);
    assertTrue(config.migrate());
    config.saveMigration();

    var saved = new PortalConfiguration(file);
    assertEquals(false, saved.get("Options.ExitPortal.Enable"));
    assertEquals(8, saved.getInt("Options.ExitPortal.FixedWidth"));
    assertEquals(11, saved.getInt("Options.ExitPortal.FixedHeight"));
    assertEquals(0, saved.get("Options.LightLevel"));
    assertFalse(saved.contains("Options.BuildExitPortal"));
    assertFalse(saved.contains("Addon.LightAPI.Level"));
    assertEquals("custom", saved.getString("Addon.LightAPI.Mode"));
    assertEquals(CustomPortalLoader.CONFIG_VERSION, saved.getString("configVersion"));
    assertFalse(saved.migrate());
  }

  @Test
  void upgradesLegacyOptionsAndOnlyFillsMissingSizes() throws Exception {
    Path file = directory.resolve("old.yml");
    Files.writeString(
        file,
        """
        configVersion: 3.1.0
        Options:
          BuildExitPortal: false
          ExitPortal:
            FixedHeight: 9
        Addon:
          LightAPI:
            Level: 7
        """);
    var config = new PortalConfiguration(file);
    assertTrue(config.migrate());
    assertEquals(false, config.get("Options.ExitPortal.Enable"));
    assertEquals(-1, config.getInt("Options.ExitPortal.FixedWidth"));
    assertEquals(9, config.getInt("Options.ExitPortal.FixedHeight"));
    assertEquals(7, config.getInt("Options.LightLevel"));
    assertFalse(config.contains("Addon.LightAPI"));
    assertFalse(config.migrate());
  }

  @Test
  void handlesMissingVersionAndLeftoverLegacyKeysInCurrentFiles() throws Exception {
    Path file = directory.resolve("minimal.yml");
    Files.writeString(file, "DisplayName: Minimal\n");
    var config = new PortalConfiguration(file);
    assertTrue(config.migrate());
    assertEquals(true, config.get("Options.ExitPortal.Enable"));
    assertEquals(-1, config.get("Options.ExitPortal.FixedHeight"));

    config.set("Options.ExitPortal", null);
    assertFalse(config.migrate());
    config.set("Options.BuildExitPortal", false);
    assertTrue(config.migrate());
    assertEquals(false, config.get("Options.ExitPortal.Enable"));
    assertFalse(config.contains("Options.ExitPortal.FixedWidth"));
    assertFalse(config.migrate());
  }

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

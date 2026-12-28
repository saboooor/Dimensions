package me.xxastaspastaxx.dimensions.customportal;

import static org.junit.jupiter.api.Assertions.*;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PortalConfigurationTest {
  @TempDir Path directory;

  @Test
  void singleSourceWorldDoesNotBecomeUnrestrictedAccess() throws Exception {
    Path file = directory.resolve("worlds.yml");
    Files.writeString(file, "Options:\n  AllowedWorlds: My World\n");
    var config = new PortalConfiguration(file);
    assertEquals(List.of("My World"), config.allowedWorlds());
    config.loadFromString("Options.AllowedWorlds: '!nether'\n");
    assertEquals(List.of("!nether"), config.allowedWorlds());
    config.loadFromString("Options:\n  AllowedWorlds: [all, '!end', 'on']\n");
    assertEquals(List.of("all", "!end", "on"), config.allowedWorlds());
    config.loadFromString("Options.AllowedWorlds: []\n");
    assertEquals(List.of("all"), config.allowedWorlds());
    config.loadFromString("");
    assertEquals(List.of("all"), config.allowedWorlds());
  }

  @Test
  void malformedRulesCannotSilentlyOpenUpAWorld() throws Exception {
    Path file = Files.createFile(directory.resolve("bad-worlds.yml"));
    var config = new PortalConfiguration(file);
    for (String bad :
        List.of(
            "false",
            "42",
            "{enabled: false}",
            "[null]",
            "[all, false]",
            "['']",
            "'!'",
            "[' end']",
            "[all, '! end']",
            "[\"a\\nb\"]")) {
      config.loadFromString("Options:\n  AllowedWorlds: " + bad + "\n");
      var failure = assertThrows(IllegalArgumentException.class, config::allowedWorlds, bad);
      assertTrue(failure.getMessage().contains("Options.AllowedWorlds"), bad);
    }
  }

  @Test
  void quotedFalseDoesNotEnableAPortalOrSwitchOnLegacyExitConstruction() throws Exception {
    Path file = directory.resolve("quoted.yml");
    Files.writeString(
        file,
        """
        Enable: ' false '
        Options:
          EnableEntitiesTeleport: 'TRUE'
          EnableMobsTeleport: false
          BuildExitPortal: 'False'
        """);
    var config = new PortalConfiguration(file);
    assertFalse(config.flag("Enable", true));
    assertTrue(config.flag("Options.EnableEntitiesTeleport", false));
    assertFalse(config.flag("Options.EnableMobsTeleport", true));
    assertTrue(config.flag("Options.EnableParticles", true));
    assertTrue(config.migrate());
    assertEquals(false, config.get("Options.ExitPortal.Enable"));
  }

  @Test
  void invalidLegacyFlagsCannotBeRewrittenWithTheOppositeMeaning() throws Exception {
    Path file = directory.resolve("invalid.yml");
    Files.writeString(file, "Options:\n  BuildExitPortal: [false]\n");
    var config = new PortalConfiguration(file);
    var failure = assertThrows(IllegalArgumentException.class, config::migrate);
    assertTrue(failure.getMessage().contains("Options.BuildExitPortal"));
    assertFalse(config.contains("Options.ExitPortal.Enable"));
    assertEquals(List.of(false), config.get("Options.BuildExitPortal"));
  }

  @Test
  void quotedExitOffsetsAndLegacyBrightnessRetainTheirValues() throws Exception {
    Path file = directory.resolve("numeric.yml");
    Files.writeString(
        file,
        """
        Options:
          ExitPortal:
            FixedWidth: " 11 "
            FixedHeight: '-1'
        Addon.LightAPI.Level: '9'
        """);
    var config = new PortalConfiguration(file);
    assertEquals(11, config.fixedExitOffset("Options.ExitPortal.FixedWidth"));
    assertEquals(-1, config.fixedExitOffset("Options.ExitPortal.FixedHeight"));
    config.migrate();
    assertEquals(9, config.get("Options.LightLevel"));
  }

  @Test
  void anInvalidLegacyLightCannotBeMigratedAsZero() throws Exception {
    var config = new PortalConfiguration(Files.createFile(directory.resolve("light.yml")));
    for (Object bad : List.of(1.5, 4294967298L, "bright", true, "1.5", List.of(4))) {
      config.set("Addon.LightAPI.Level", bad);
      var failure = assertThrows(IllegalArgumentException.class, config::migrate);
      assertTrue(failure.getMessage().contains("Addon.LightAPI.Level"));
      assertEquals(bad, config.get("Addon.LightAPI.Level"));
      assertFalse(config.contains("configVersion"));
      assertFalse(config.contains("Options.ExitPortal.Enable"));
      assertFalse(config.contains("Options.LightLevel"));
    }
  }

  @Test
  void integersNeverWrapIntoShorterDelaysOrSmallerFrames() throws Exception {
    var config = new PortalConfiguration(Files.createFile(directory.resolve("delay.yml")));
    String path = "Options.TeleportDelay";
    assertEquals(4, config.integer(path, 4));
    for (Object valid : List.of(0, "0", "+0", 0.0)) {
      config.set(path, valid);
      assertEquals(0, config.integer(path, 4));
    }
    for (Object bad : List.of(4294967296L, "2147483648", 3.5, Double.NaN)) {
      config.set(path, bad);
      assertThrows(IllegalArgumentException.class, () -> config.integer(path, 4));
    }
  }

  @Test
  void fixedOffsetsAreCheckedBeforeNarrowingLargeYamlNumbers() throws Exception {
    var config = new PortalConfiguration(Files.createFile(directory.resolve("sizes.yml")));
    String path = "Options.ExitPortal.FixedWidth";
    assertEquals(-1, config.fixedExitOffset(path));
    for (int valid : new int[] {-1, 2, 127}) {
      config.set(path, valid);
      assertEquals(valid, config.fixedExitOffset(path));
    }
    for (Number invalid : List.of(-2, 0, 1, 3.5, 128, 259, 4294967299L, Double.NaN)) {
      config.set(path, invalid);
      assertThrows(IllegalArgumentException.class, () -> config.fixedExitOffset(path));
    }
  }

  @Test
  void resolvesLegacyIdsBeforeRegistrationInEitherDirectoryOrder() throws Exception {
    var original = Files.createFile(directory.resolve("gate.yaml")).toFile();
    var duplicate = Files.createFile(directory.resolve("gate.yaml.yml")).toFile();
    var other = Files.createFile(directory.resolve("gate.yml")).toFile();
    for (File[] files :
        List.of(new File[] {duplicate, other, original}, new File[] {original, other, duplicate})) {
      var skipped = new ArrayList<File>();
      var definitions = PortalConfiguration.selectFiles(files, (file, reason) -> skipped.add(file));
      assertEquals(Map.of("gate.yaml", original, "gate", other), definitions);
      assertEquals(List.of(duplicate), skipped);
    }
  }

  @Test
  void reportsSpacesButIgnoresWorkFilesAndSubdirectories() throws Exception {
    var spaced = Files.createFile(directory.resolve("bad name.yml")).toFile();
    Files.createFile(directory.resolve("notes.txt"));
    Files.createFile(directory.resolve(".draft.yml"));
    Files.createDirectory(directory.resolve("backup.yml"));
    var dotted = Files.createFile(directory.resolve("garden.north.yml")).toFile();
    var skipped = new ArrayList<File>();
    var definitions =
        PortalConfiguration.selectFiles(
            directory.toFile().listFiles(), (file, reason) -> skipped.add(file));
    assertEquals(Map.of("garden.north", dotted), definitions);
    assertEquals(List.of(spaced), skipped);
  }

  @Test
  void preservesServerNotesAndOnlyAddsMissingDescriptionsOnce() throws Exception {
    Path file = directory.resolve("lobby.yml");
    Files.writeString(
        file,
        """
        # Lobby gate for events

        Enable: false
        Options:
          # Keep the tunnel dark
          LightLevel: 0 # intentional
        """);
    var defaults =
        Map.of(
            "Enable", List.of("Enabled"),
            "Options.LightLevel", List.of("Default light level"),
            "DisplayName", List.of("Name"));
    var config = new PortalConfiguration(file);
    assertTrue(config.addMissingComments(defaults));
    config.saveMigration();
    var saved = new PortalConfiguration(file);
    assertEquals(List.of("Lobby gate for events"), saved.options().getHeader());
    assertEquals(List.of("Keep the tunnel dark"), saved.getComments("Options.LightLevel"));
    assertEquals(List.of("intentional"), saved.getInlineComments("Options.LightLevel"));
    assertEquals(List.of("Enabled"), saved.getComments("Enable"));
    assertFalse(saved.contains("DisplayName"));
    assertFalse(saved.addMissingComments(defaults));
  }

  @Test
  void addsDefaultHeaderToBareFilesWithoutRecurringRewrites() throws Exception {
    Path file = directory.resolve("gate.yml");
    Files.writeString(file, "Enable: true\n");
    var config = new PortalConfiguration(file);
    var defaults = Map.of("Enable", List.of("Enabled"));
    assertTrue(config.addMissingComments(defaults));
    config.saveMigration();
    var saved = new PortalConfiguration(file);
    assertTrue(saved.options().getHeader().contains("Custom Portal Configuration File"));
    assertFalse(saved.addMissingComments(defaults));
  }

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

package me.xxastaspastaxx.dimensions;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.util.List;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class ServerDependenciesTest {
  private static YamlConfiguration descriptor() throws Exception {
    try (var file = Dimensions.class.getResourceAsStream("/paper-plugin.yml")) {
      assertNotNull(file);
      var config = new YamlConfiguration();
      config.loadFromString(new String(file.readAllBytes(), StandardCharsets.UTF_8));
      return config;
    }
  }

  @Test
  void packetEventsIsRequiredBeforePortalLoadingAndListenerRegistration() throws Exception {
    var config = descriptor();
    assertTrue(config.getBoolean("dependencies.server.packetevents.required"));
    assertEquals("BEFORE", config.getString("dependencies.server.packetevents.load"));
  }

  @Test
  void addonIntegrationsAreOptionalAndVisibleWhenDimensionsDiscoversProviders() throws Exception {
    var config = descriptor();
    for (var name :
        List.of(
            "BetterPortals",
            "Vault",
            "WorldEdit",
            "WorldGuard",
            "BentoBox",
            "IridiumSkyblock",
            "SuperiorSkyblock2",
            "Oraxen",
            "ItemsAdder",
            "CustomItems",
            "ModelEngine",
            "PlaceholderAPI")) {
      String path = "dependencies.server." + name;
      assertEquals("BEFORE", config.getString(path + ".load"), name);
      assertFalse(config.getBoolean(path + ".required", true), name);
      assertTrue(config.getBoolean(path + ".join-classpath", true), name);
    }
  }
}

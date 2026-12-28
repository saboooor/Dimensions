package me.xxastaspastaxx.dimensions.customportal;

import static org.bukkit.entity.EntityType.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class EntityRulesTest {
  private final YamlConfiguration config = new YamlConfiguration();

  @Test
  void optionalListsAreEmptyByDefault() {
    assertTrue(EntityRules.transformations(config).isEmpty());
    assertTrue(EntityRules.spawnChances(config).isEmpty());
  }

  @Test
  void spacesCaseAndVanillaNamesWorkForBothRules() throws Exception {
    config.loadFromString(
        """
        Entities:
          Transformation: [' Minecraft:cow -> Pig ', 'SKELETON->minecraft:wither_skeleton']
          Spawning:
            List: [' pig ; 0 ', 'Minecraft:Zombie;30', 'COW;100']
        """);
    assertEquals(Map.of(COW, PIG, SKELETON, WITHER_SKELETON), EntityRules.transformations(config));
    var chances = EntityRules.spawnChances(config);
    assertEquals(List.of(PIG, ZOMBIE, COW), List.copyOf(chances.keySet()));
    assertEquals(Map.of(PIG, 0, ZOMBIE, 30, COW, 100), chances);
  }

  @Test
  void duplicateRulesStillTakeTheLastValue() {
    config.set("Entities.Spawning.List", List.of("COW;20", "ZOMBIE;30", "cow;40"));
    assertEquals(Map.of(COW, 40, ZOMBIE, 30), EntityRules.spawnChances(config));
    config.set("Entities.Transformation", List.of("PIG->COW", "pig->ZOMBIE"));
    assertEquals(Map.of(PIG, ZOMBIE), EntityRules.transformations(config));
  }

  @Test
  void invalidSpawnTargetsAndChancesIdentifyTheOffendingEntry() {
    for (var rule :
        List.of(
            "PLAYER;20",
            "UNKNOWN;1",
            "FISHING_BOBBER;10",
            "PIG;-1",
            "PIG;101",
            "COW;1;2",
            "ZOMBIE;",
            "PIG",
            "PIG;2.5",
            12)) {
      config.set("Entities.Spawning.List", List.of("COW;50", rule));
      var error =
          assertThrows(
              IllegalArgumentException.class,
              () -> EntityRules.spawnChances(config),
              rule.toString());
      assertTrue(error.getMessage().contains("Entities.Spawning.List entry 2"));
    }
  }

  @Test
  void rejectPlayerReplacementAndMalformedTransformations() {
    for (String rule :
        List.of(
            "PLAYER->COW",
            "COW->PLAYER",
            "COW->UNKNOWN",
            "PIG->",
            "ZOMBIE->PIG->COW",
            "x:cat->COW",
            "CAT")) {
      config.set("Entities.Transformation", List.of(rule));
      var error =
          assertThrows(IllegalArgumentException.class, () -> EntityRules.transformations(config));
      assertTrue(error.getMessage().contains("Entities.Transformation entry 1"));
    }
  }

  @Test
  void rejectMissingListMarkers() {
    config.set("Entities.Spawning.List", "PIG;50");
    config.set("Entities.Transformation", "PIG->COW");
    assertThrows(IllegalArgumentException.class, () -> EntityRules.spawnChances(config));
    assertThrows(IllegalArgumentException.class, () -> EntityRules.transformations(config));
  }
}

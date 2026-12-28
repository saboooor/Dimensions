package me.xxastaspastaxx.dimensions.customportal;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.EntityType;

/** The first successful roll wins, so spawn entries must follow the YAML order. */
final class EntityRules {
  private EntityRules() {}

  static LinkedHashMap<EntityType, EntityType> transformations(ConfigurationSection config) {
    return parse(config, "Entities.Transformation", "->", false, name -> entityType(name, true));
  }

  static LinkedHashMap<EntityType, Integer> spawnChances(ConfigurationSection config) {
    return parse(
        config,
        "Entities.Spawning.List",
        ";",
        true,
        value -> {
          int chance = Integer.parseInt(value);
          if (chance < 0 || chance > 100)
            throw new IllegalArgumentException("expected a percentage from 0 to 100");
          return chance;
        });
  }

  private static <T> LinkedHashMap<EntityType, T> parse(
      ConfigurationSection config,
      String path,
      String separator,
      boolean spawning,
      Function<String, T> parseValue) {
    Object value = config.get(path, List.of());
    if (!(value instanceof List<?> entries))
      throw new IllegalArgumentException(path + " must be a list");
    var rules = new LinkedHashMap<EntityType, T>();
    for (int index = 0; index < entries.size(); index++) {
      Object entry = entries.get(index);
      try {
        if (!(entry instanceof String text)) throw new IllegalArgumentException("expected text");
        String[] pair = text.split(separator, -1);
        if (pair.length != 2 || pair[0].isBlank() || pair[1].isBlank())
          throw new IllegalArgumentException("expected two values separated by " + separator);
        rules.put(entityType(pair[0].trim(), spawning), parseValue.apply(pair[1].trim()));
      } catch (IllegalArgumentException error) {
        throw new IllegalArgumentException(
            path + " entry " + (index + 1) + " (" + entry + "): " + error.getMessage(), error);
      }
    }
    return rules;
  }

  private static EntityType entityType(String name, boolean spawning) {
    String key = name.toUpperCase(Locale.ROOT);
    if (key.startsWith("MINECRAFT:")) key = key.substring("MINECRAFT:".length());
    EntityType type = EntityType.valueOf(key);
    if (type == EntityType.PLAYER
        || type == EntityType.UNKNOWN
        || (spawning && !type.isSpawnable()))
      throw new IllegalArgumentException("unsupported portal entity " + name);
    return type;
  }
}

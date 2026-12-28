package me.xxastaspastaxx.dimensions.addons.customworlds.generators;

import java.util.Locale;
import java.util.Map;
import org.bukkit.generator.ChunkGenerator;

public class WorldGenerator extends ChunkGenerator {

  public static WorldGenerator DEFAULT = new DefaultWorldGenerator();

  public static final WorldGenerator VOID = new VoidWorldGenerator(false);

  private static final Map<String, WorldGenerator> values =
      Map.of("DEFAULT", DEFAULT, "VOID", VOID);

  public static WorldGenerator valueOf(String key) {
    return values.get(key.toUpperCase(Locale.ROOT));
  }
}

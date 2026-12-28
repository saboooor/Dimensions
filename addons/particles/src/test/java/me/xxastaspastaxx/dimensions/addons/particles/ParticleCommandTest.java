package me.xxastaspastaxx.dimensions.addons.particles;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.HashMap;
import org.bukkit.Axis;
import org.bukkit.Color;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class ParticleCommandTest {
  private final World world = mock(World.class);
  private final ParticlePack pack = new ParticlePack("demo", new YamlConfiguration());
  private final HashMap<String, Double> locals = new HashMap<>();

  private ParticleSaved parse(String command) {
    return ParticleSaved.parse(
        command,
        new ParticlePack.Origin(world, 0, 0, 0),
        Axis.Z,
        expression -> pack.eval(expression, locals));
  }

  @Test
  void legacyDustUsesTheComputedRgbAndSizeAndModernParticleName() {
    locals.put("red", 55d);
    locals.put("size", 0.8);
    locals.put("locX", -2.5);
    var dust =
        parse("play   REDSTONE locX+1 12 18 3 0 0.2 0 DustOptions(Color(red, 100, 30), size)");
    assertNotNull(dust);
    assertEquals(Particle.DUST, dust.valueOf);
    assertEquals(Color.fromRGB(55, 100, 30), dust.dustOptions.getColor());
    assertEquals(0.8f, dust.dustOptions.getSize());
    dust.play();
    verify(world).spawnParticle(Particle.DUST, -1.5, 12d, 18d, 3, 0d, 0.2, 0d, dust.dustOptions);
    var modern = parse("play DUST 0 0 0 0 0 0 0 DustOptions(Color(255,0,0),2)");
    assertEquals(Color.RED, modern.dustOptions.getColor());
  }

  @Test
  void legacySmokeAndOrdinaryParticlesDoNotRequireDustData() {
    assertEquals(Particle.LARGE_SMOKE, parse("play SMOKE_LARGE 0 1 2 100 0.1 0.2 0.3").valueOf);
    assertEquals(Particle.CRIT, parse("play CRIT 1 2 3 5 0 0 0").valueOf);
    assertNull(parse("play FLAME 1 2 3 5 0 0 0").dustOptions);
  }

  @Test
  void invalidArgumentsDoNotProduceBrokenCallsOrDiscardSubsequentLines() {
    for (String line :
        new String[] {
          "play",
          "play REDSTONE 1 2",
          "play NOT_A_PARTICLE 0 1 2 3 0 0 0",
          "play FLAME missing 1 2 3 0 0 0",
          "play FLAME 1 2 3 -1 0 0 0",
          "play FLAME 1 2 3 1/0 0 0 0",
          "play FLAME 1 2 3 1 0 bad 0",
          "play BLOCK 1 2 3 1 0 0 0",
          "play FLAME 1 2 3 1 0 0 0 DustOptions(Color(1,1,1),1)",
          "play DUST 1 2 3 1 0 0 0 DustOptions(Color(256,0,0),1)",
          "play DUST 1 2 3 1 0 0 0 DustOptions(Color(1,2,3),0)",
          "play REDSTONE 1 2 3 1 0 0 0 DustOptions(broken)"
        }) assertNull(parse(line), line);
    assertNotNull(parse("play FLAME 1 2 3 1 0 0 0"));
  }
}

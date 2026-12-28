package me.xxastaspastaxx.dimensions.addons.particles;

import static org.junit.jupiter.api.Assertions.*;

import java.io.File;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class ParticleScriptTest {
  private final HashMap<String, Double> locals = new HashMap<>();
  private final ParticlePack pack = new ParticlePack("sample", new YamlConfiguration());

  private ParticleScript parse(String source) throws Exception {
    var config = new YamlConfiguration();
    config.loadFromString(source);
    return new ParticleScript(config);
  }

  @Test
  void nestedLoopsRunOnceInFileOrderAndRestoreVariables() throws Exception {
    var script =
        parse(
            """
            play: [start]
            for:
              i=0;i<3;i=i+1:
                run0: ['before i']
                j=0;j<2;j=j+1:
                  run0: ['i,j']
                run1: ['after i']
            """);
    var events = new ArrayList<String>();
    locals.put("i", 42d);
    assertTrue(
        script.run(pack, locals, () -> true, line -> events.add(pack.replaceVars(line, locals))));
    assertEquals(
        List.of(
            "start",
            "before 0.0",
            "0.0,0.0",
            "0.0,1.0",
            "after 0.0",
            "before 1.0",
            "1.0,0.0",
            "1.0,1.0",
            "after 1.0",
            "before 2.0",
            "2.0,0.0",
            "2.0,1.0",
            "after 2.0"),
        events);
    assertEquals(42d, locals.get("i"));
    assertFalse(locals.containsKey("j"));
  }

  @Test
  void malformedHeadersAndUnknownValuesCannotEnterLoopsOrHideValidSiblings() throws Exception {
    var script =
        parse(
            """
            for:
              broken;loop: [bad]
              i=0;i<missing;i=i+1: [bad]
              i=0;i!=unknown;i=i+1: [bad]
              i=0;i==0;j=j+1: [bad]
              i=0;i<4;i=i: [stall]
              i=3;i!=0;i=i-1: ['i']
            """);
    var events = new ArrayList<String>();
    assertTrue(
        script.run(pack, locals, () -> true, line -> events.add(pack.replaceVars(line, locals))));
    assertEquals(List.of("stall", "3.0", "2.0", "1.0"), events);
  }

  @Test
  void divergentNestedLoopsShareOneBudgetAndRespondToRemoval() throws Exception {
    var script =
        parse(
            """
            for:
              i=0;i<20;i=i+1:
                j=0;j<3;j=j-1:
                  run: [never-ending]
            """);
    var commands = new AtomicInteger();
    assertTimeoutPreemptively(
        Duration.ofSeconds(5),
        () ->
            assertFalse(script.run(pack, locals, () -> true, line -> commands.incrementAndGet())));
    assertTrue(commands.get() > 0 && commands.get() < ParticleScript.MAX_STEPS);
    assertTrue(locals.isEmpty());
    commands.set(0);
    assertTrue(
        script.run(pack, locals, () -> commands.get() < 2, line -> commands.incrementAndGet()));
    assertEquals(2, commands.get());
    assertTrue(locals.isEmpty());
  }

  @Test
  void keepsCommandsAtTheDepthLimitAndSkipsDeeperLoops() {
    ConfigurationSection config = new YamlConfiguration();
    var nested = config.createSection("for");
    for (int i = 0; i < 16; i++) nested = nested.createSection("i=0;i<1;i=i+1");
    nested.set("run0", List.of("allowed"));
    nested.createSection("i=0;i<1;i=i+1").set("run1", List.of("too-deep"));
    var commands = new ArrayList<String>();
    assertTrue(new ParticleScript(config).run(pack, locals, () -> true, commands::add));
    assertEquals(List.of("allowed"), commands);
  }

  @Test
  void bundledSpiralVisitsExactlyTwoRings() throws Exception {
    var config = new YamlConfiguration();
    config.load(new File("../../bundle/addons/Particles/spiral.yml"));
    var script = new ParticleScript(config.getConfigurationSection("portal"));
    var commands = new ArrayList<String>();
    assertTrue(
        script.run(
            pack,
            locals,
            () -> true,
            line -> {
              if (line.startsWith("amount =")) locals.put("amount", 40d);
              if (line.startsWith("play ")) commands.add(line);
            }));
    assertEquals(80, commands.size());
  }

  @Test
  void assignmentsAcceptCompactSyntaxAndInvalidPeriodsFallBack() {
    var config = new YamlConfiguration();
    config.set(
        "start", List.of("a=4", "global.b = a*3", "frequency=b/2", "broken=", "bad=missing"));
    var custom = new ParticlePack("sample", config);
    assertEquals(6d, custom.vars.get("frequency"));
    assertFalse(custom.vars.containsKey("bad"));
    assertFalse(custom.vars.containsKey("broken"));
    for (String frequency : List.of("0", "-3", "1/0", "unknown", "0.01")) {
      config.set("start", List.of("frequency=" + frequency));
      assertEquals(20d, new ParticlePack("sample", config).vars.get("frequency"));
    }
  }
}

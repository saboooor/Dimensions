package me.xxastaspastaxx.dimensions.addons.particles;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashMap;
import java.util.Locale;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class ParticleMathTest {
  @AfterEach
  void cleanup() {
    ParticlePack.unloadAll();
  }

  @Test
  void resolvesWholeVariableNamesOnceAndKeepsLocalPrecedence() {
    var pack = new ParticlePack("math");
    pack.vars.put("x", 4d);
    var locals = new HashMap<String, Double>();
    locals.put("x", -3d);
    locals.put("x2", 2d);
    locals.put("locX", 11.5);
    assertEquals(17.5, pack.eval("locX + x2 * cos(0) - x + 1", locals));
    assertEquals(9, pack.eval("x^2", locals));
    assertEquals(4, pack.eval("x", null));
    assertEquals("2.0, -3.0, 11.5, extra", pack.replaceVars("x2, x, locX, extra", locals));
  }

  @Test
  void rejectsIncompleteOrUnboundedMath() {
    var pack = new ParticlePack("math");
    for (String invalid :
        new String[] {
          "(2+3", "3 / 0", "sqrt(-2)", "1 +", "foo", "1..2", "1/0-1/0", "-".repeat(10000) + "1"
        }) {
      assertEquals(
          Double.MAX_VALUE,
          pack.eval(invalid, null),
          invalid.substring(0, Math.min(invalid.length(), 30)));
    }
  }

  @Test
  void decimalResultsAreIndependentOfServerLocaleAndThread() {
    Locale previous = Locale.getDefault(Locale.Category.FORMAT);
    try {
      Locale.setDefault(Locale.Category.FORMAT, Locale.GERMANY);
      var pack = new ParticlePack("math");
      assertEquals(0.33333333, pack.eval("1 / 3", null));
      assertEquals(0.000012, pack.eval("1.2E-5", null));
      IntStream.range(0, 500)
          .parallel()
          .forEach(
              i -> {
                var vars = new HashMap<String, Double>();
                vars.put("x", i + 0.125);
                assertEquals(i + 0.125, pack.eval("sqrt(x^2)", vars));
              });
    } finally {
      Locale.setDefault(Locale.Category.FORMAT, previous);
    }
  }
}

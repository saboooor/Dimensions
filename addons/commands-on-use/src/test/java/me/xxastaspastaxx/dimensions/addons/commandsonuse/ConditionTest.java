package me.xxastaspastaxx.dimensions.addons.commandsonuse;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class ConditionTest {
  private final DimensionsCommandsOnUse addon = new DimensionsCommandsOnUse();

  @Test
  void malformedComparisonsAndBracketsDoNotRunCommandsOrThrow() {
    for (String condition :
        List.of(
            "",
            "(",
            "(true",
            "true)",
            "()",
            "==",
            "x==",
            "x!==",
            "1<",
            "1==1==0",
            "true && ",
            " || true",
            "true || (false")) {
      assertFalse(addon.eval(condition), condition);
    }
  }

  @Test
  void onlyFiniteNumbersPassOrderedComparisons() {
    for (String condition :
        List.of("unknown>=5", "5<unknown", "a<=b", "1/0>0", "sqrt(-1)!=1", "10!=10.0", "1+1!=2")) {
      assertFalse(addon.eval(condition), condition);
    }
    assertTrue(addon.eval("1+2*3==7"));
    assertTrue(addon.eval("1+2<=(4-1)"));
    assertTrue(addon.eval("true && (world 1!=world 2 || 1>2)"));
    assertTrue(addon.eval("((world6==world6 && astas==astas) || portal==other) && true"));
    assertFalse(addon.eval("(false || true) && false"));
    assertTrue(addon.eval("true || false && false"));
    assertEquals(Double.MAX_VALUE, DimensionsCommandsOnUse.calculate("not_a_number"));
    assertEquals(9, DimensionsCommandsOnUse.calculate("(1+2)^2"));
  }
}

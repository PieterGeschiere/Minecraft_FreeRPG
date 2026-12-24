package mc.carlton.freerpg.core.info.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;
import mc.carlton.freerpg.commands.sub.CommandSupport;
import org.junit.jupiter.api.Test;

class ExpLimitsTest {

  @Test
  void expNeverBecomesNegative() {
    assertEquals(15, ChangeStats.addExp(10, 5));
    assertEquals(Integer.MAX_VALUE, ChangeStats.addExp(Integer.MAX_VALUE - 1, 100));
  }

  @Test
  void levelOfTheLargestExpIsFound() {
    LevelCurve curve = new LevelCurve(1.01, 200, 200000, 300, 100000);
    int level = assertTimeoutPreemptively(Duration.ofSeconds(5),
        () -> curve.levelFromExp(Integer.MAX_VALUE));
    assertTrue(level > 300);
    assertTrue(curve.expFromLevel(level + 1000) > 0);
  }

  @Test
  void numbersThatAreNotFiniteAreRejected() {
    for (String input : List.of("NaN", "Infinity", "-Infinity", "1e999", "abc")) {
      assertEquals(Double.MAX_VALUE, CommandSupport.getArgumentAsDouble(input), input);
    }
    assertEquals(1.5, CommandSupport.getArgumentAsDouble("1.5"));
  }
}

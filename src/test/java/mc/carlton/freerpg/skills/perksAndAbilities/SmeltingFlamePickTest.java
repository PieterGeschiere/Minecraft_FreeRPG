package mc.carlton.freerpg.skills.perksAndAbilities;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Random;
import org.junit.jupiter.api.Test;

class SmeltingFlamePickTest {

  @Test
  void zeroChanceReturnsBaseDrops() {
    assertEquals(1, Smelting.computeFlamePickDrops(1, 0.0, new Random(42)));
    assertEquals(3, Smelting.computeFlamePickDrops(3, 0.0, new Random(42)));
  }

  @Test
  void hundredPercentOrHigherChanceDoublesWithoutInfiniteLoop() {
    assertEquals(2, Smelting.computeFlamePickDrops(1, 1.0, new Random(42)));
    assertEquals(6, Smelting.computeFlamePickDrops(3, 1.0, new Random(42)));
    assertEquals(4, Smelting.computeFlamePickDrops(2, 2.5, new Random(42)));
  }
}

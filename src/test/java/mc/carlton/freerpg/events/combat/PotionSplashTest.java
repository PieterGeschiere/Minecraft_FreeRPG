package mc.carlton.freerpg.events.combat;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class PotionSplashTest {

  @Test
  void theDurationGetsShorterFurtherFromTheSplash() {
    assertEquals(1000, PotionSplash.boostedDuration(1000, 1.0, 1.0));
    assertEquals(600, PotionSplash.boostedDuration(1000, 0.5, 1.2));
    assertEquals(0, PotionSplash.boostedDuration(1000, 0.0, 1.2));
  }

  @Test
  void instantEffectsDoublePerLevelAndScaleWithDistance() {
    assertEquals(6, PotionSplash.instantAmount(6, 0, 1.0));
    assertEquals(12, PotionSplash.instantAmount(6, 1, 1.0));
    assertEquals(6, PotionSplash.instantAmount(6, 1, 0.5));
    assertEquals(0, PotionSplash.instantAmount(6, 1, 0.0));
  }
}

package mc.carlton.freerpg.core.info.player;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class TokenCarryOverTest {

  @Test
  void tokensFromLevelsAreNotExtra() {
    assertEquals(0, TokenCarryOver.extra(4, 4, 10));
    assertEquals(0, TokenCarryOver.extra(3, 4, 10));
    assertEquals(0, TokenCarryOver.extra(10, 15, 10));
  }

  @Test
  void questTokensSurviveCountingAgain() {
    int extra = TokenCarryOver.extra(6, 4, 10);
    assertEquals(2, extra);
    assertEquals(5, TokenCarryOver.held(3, extra, 10));
    assertEquals(10, TokenCarryOver.held(9, extra, 10));
  }

  @Test
  void countingAgainWithTheSameLevelsLeavesTheMultiplierAlone() {
    int overflow = TokenCarryOver.overflow(14, 0, 10);
    assertEquals(1.04, TokenCarryOver.multiplier(1.04, overflow, overflow, 0.01));
  }

  @Test
  void onlyTheDifferenceInConvertedTokensChangesTheMultiplier() {
    assertEquals(1.06, TokenCarryOver.multiplier(1.04, 4, 6, 0.01));
    assertEquals(1.01, TokenCarryOver.multiplier(1.04, 4, 1, 0.01));
  }

  @Test
  void theMultiplierNeverDropsBelowNormalOrBelowWhatAnAdministratorSet() {
    assertEquals(1.0, TokenCarryOver.multiplier(1.01, 5, 0, 0.01));
    assertEquals(0.5, TokenCarryOver.multiplier(0.5, 5, 0, 0.01));
  }
}

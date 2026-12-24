package mc.carlton.freerpg.events.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class PerkRulesTest {

  private static List<Number> stats(int... indexAndLevel) {
    List<Number> stats = new ArrayList<>(Collections.nCopies(31, 0));
    for (int i = 0; i < indexAndLevel.length; i += 2) {
      stats.set(indexAndLevel[i], indexAndLevel[i + 1]);
    }
    return stats;
  }

  @Test
  void skillPerksStopAtTheirMaximum() {
    for (int perk = 7; perk <= 13; perk++) {
      int max = perk <= 10 ? 5 : 1;
      assertFalse(PerkRules.canBuySkillPerk(stats(7, 5, 8, 5, 9, 5, 10, 5, perk, max), perk));
      assertTrue(PerkRules.canBuySkillPerk(stats(7, 5, 8, 5, 9, 5, 10, 5, perk, max - 1), perk));
    }
  }

  @Test
  void skillPerksNeedTheirRequirement() {
    assertFalse(PerkRules.canBuySkillPerk(stats(7, 1), 9));
    assertTrue(PerkRules.canBuySkillPerk(stats(7, 2), 9));
    assertFalse(PerkRules.canBuySkillPerk(stats(7, 5), 10));
    assertFalse(PerkRules.canBuySkillPerk(stats(9, 1), 11));
    assertTrue(PerkRules.canBuySkillPerk(stats(10, 2), 12));
    assertFalse(PerkRules.canBuySkillPerk(stats(7, 5, 9, 4), 13));
    assertTrue(PerkRules.canBuySkillPerk(stats(7, 5, 9, 5), 13));
  }

  @Test
  void globalPerksAreBoughtOnceAndInOrder() {
    int[] order = {2, 3, 4, 5, 6, 7, 9, 8, 10, 11};
    List<Number> stats = stats();
    for (int step = 0; step < order.length; step++) {
      assertTrue(PerkRules.canBuyGlobalPerk(stats, order[step]), "perk " + order[step]);
      stats.set(order[step], 1);
      assertFalse(PerkRules.canBuyGlobalPerk(stats, order[step]), "twice " + order[step]);
    }
    for (int perk = 5; perk <= 11; perk++) {
      assertFalse(PerkRules.canBuyGlobalPerk(stats(), perk), "no requirements " + perk);
    }
  }

  @Test
  void onlyPerkSlotsArePerks() {
    assertEquals(7, IntStream.range(0, 54).filter(s -> PerkRules.mainPerk(s) > 0).count());
    assertEquals(3, IntStream.range(0, 54).filter(s -> PerkRules.passivePerk(s) > 0).count());
    assertEquals(10, IntStream.range(0, 54).filter(s -> PerkRules.globalPerk(s) > 0).count());
    assertEquals(PerkRules.NONE, PerkRules.mainPerk(0));
    assertEquals(PerkRules.NONE, PerkRules.passivePerk(11));
  }
}

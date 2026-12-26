package mc.carlton.freerpg.dimension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class MoonfallBossRulesTest {

  @Test
  void phasesFollowHealth() {
    assertEquals(0, MoonfallBossRules.phaseFor(1.0));
    assertEquals(0, MoonfallBossRules.phaseFor(0.67));
    assertEquals(1, MoonfallBossRules.phaseFor(0.66));
    assertEquals(1, MoonfallBossRules.phaseFor(0.4));
    assertEquals(2, MoonfallBossRules.phaseFor(0.33));
    assertEquals(2, MoonfallBossRules.phaseFor(0.0));
  }

  @Test
  void healthScalesWithFightersButIsBounded() {
    assertEquals(300.0, MoonfallBossRules.scaledHealth(300, 1, 0.5));
    assertEquals(300.0, MoonfallBossRules.scaledHealth(300, 0, 0.5));
    assertEquals(450.0, MoonfallBossRules.scaledHealth(300, 2, 0.5));
    assertEquals(300.0 * 5.5, MoonfallBossRules.scaledHealth(300, 50, 0.5)); // capped at 9 extra
    assertEquals(300.0, MoonfallBossRules.scaledHealth(300, 4, -1));
  }

  @Test
  void cooldownMath() {
    assertEquals(0, MoonfallBossRules.cooldownLeft(1000, 0, 5000)); // never used
    assertEquals(4001, MoonfallBossRules.cooldownLeft(1000, 1, 5000));
    assertTrue(MoonfallBossRules.cooldownLeft(10_000, 9_000, 5_000) > 0);
    assertFalse(MoonfallBossRules.cooldownLeft(20_000, 9_000, 5_000) > 0);
  }

  @Test
  void abandonedAfterLimit() {
    assertFalse(MoonfallBossRules.abandoned(590, 600));
    assertTrue(MoonfallBossRules.abandoned(600, 600));
  }

  @Test
  void ledgerSharesAndEligibility() {
    MoonfallBossRules.DamageLedger ledger = new MoonfallBossRules.DamageLedger();
    UUID a = UUID.randomUUID();
    UUID b = UUID.randomUUID();
    UUID c = UUID.randomUUID();
    ledger.add(a, 80);
    ledger.add(b, 17);
    ledger.add(c, 3);
    ledger.add(c, -50); // ignored
    ledger.add(c, Double.NaN); // ignored
    assertEquals(100.0, ledger.total());
    assertEquals(0.8, ledger.share(a), 1e-9);
    assertEquals(List.of(a, b), ledger.eligible(0.05));
    assertEquals(List.of(a, b, c), ledger.eligible(0.0));
    assertEquals(0.0, ledger.share(UUID.randomUUID()));
    assertEquals(Set.of(a, b, c), ledger.fighters());
    ledger.clear();
    assertTrue(ledger.fighters().isEmpty());
    assertEquals(0.0, ledger.share(a));
    assertTrue(ledger.eligible(0.0).isEmpty());
  }
}

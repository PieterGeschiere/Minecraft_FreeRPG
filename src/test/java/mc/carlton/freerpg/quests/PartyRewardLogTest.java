package mc.carlton.freerpg.quests;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PartyRewardLogTest {

  @TempDir
  File folder;

  @Test
  void onePrizePerDayAlsoAfterARestart() {
    File file = new File(folder, "party-quest-rewards.yml");
    UUID player = UUID.randomUUID();
    PartyRewardLog log = new PartyRewardLog(file);
    assertTrue(log.claim(player, "2026-12-25"));
    assertFalse(log.claim(player, "2026-12-25"));
    assertTrue(log.claim(UUID.randomUUID(), "2026-12-25"));
    PartyRewardLog restarted = new PartyRewardLog(file);
    assertFalse(restarted.claim(player, "2026-12-25"));
    assertTrue(restarted.claim(player, "2026-12-26"));
  }
}

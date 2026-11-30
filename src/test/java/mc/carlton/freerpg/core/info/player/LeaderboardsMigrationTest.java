package mc.carlton.freerpg.core.info.player;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.ArrayList;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class LeaderboardsMigrationTest {

  private Leaderboards leaderboards;

  @BeforeEach
  void setUp() {
    Leaderboards.leaderboards.clear();
    Leaderboards.leaderboardNames.clear();
    Leaderboards.playerUUID_to_personalSkillLeaderboards.clear();
    Leaderboards.playerName_to_personalSkillLeaderboards.clear();
    leaderboards = new Leaderboards();
    for (String name : new String[]{"playTime", "global", "mining", "building", "aeronautics"}) {
      Leaderboards.leaderboardNames.add(name);
      Leaderboards.leaderboards.put(name, new ArrayList<>());
    }
  }

  @AfterEach
  void tearDown() {
    Leaderboards.leaderboards.clear();
    Leaderboards.leaderboardNames.clear();
    Leaderboards.playerUUID_to_personalSkillLeaderboards.clear();
    Leaderboards.playerName_to_personalSkillLeaderboards.clear();
  }

  @Test
  void ensureAllSkillsForLoadedPlayersBackfillsMissingNewSkills() {
    UUID player = UUID.randomUUID();
    leaderboards.addPlayerGlobalStat(player, "Alex", 10, 500);
    leaderboards.addPlayerTimeStat(player, "Alex", 120L);
    leaderboards.addPlayerSkillStat(player, "Alex", 0, "mining");

    leaderboards.ensureAllSkillsForLoadedPlayers();

    assertNotNull(Leaderboards.playerUUID_to_personalSkillLeaderboards.get(player).get("building"));
    assertNotNull(Leaderboards.playerUUID_to_personalSkillLeaderboards.get(player).get("aeronautics"));
    assertDoesNotThrow(() -> leaderboards.updatePlayerStats(player, "building", 250, null));
    assertEquals(250,
        Leaderboards.playerUUID_to_personalSkillLeaderboards.get(player).get("building")
            .get_sortedStat().intValue());
  }

  @Test
  void sortLeaderBoardHandlesManyTiedEntriesWithoutTimSortError() {
    for (int i = 0; i < 40; i++) {
      leaderboards.addPlayerSkillStat(UUID.randomUUID(), "Player" + i, 0, "building");
    }
    assertDoesNotThrow(() -> leaderboards.sortLeaderBoard("building", true));
    assertEquals(40, Leaderboards.leaderboards.get("building").size());
  }
}

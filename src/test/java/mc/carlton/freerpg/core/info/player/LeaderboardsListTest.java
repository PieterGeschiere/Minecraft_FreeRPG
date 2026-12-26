package mc.carlton.freerpg.core.info.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class LeaderboardsListTest {

  private static PlayerLeaderboardStat player(String name, Number value) {
    return new PlayerLeaderboardStat(UUID.randomUUID(), name, value, 0);
  }

  @Test
  void theBestPlayerComesFirst() {
    List<PlayerLeaderboardStat> sorted = Leaderboards.sorted(
        List.of(player("low", 1), player("none", null), player("high", 9L)));
    assertEquals(List.of("high", "low", "none"),
        sorted.stream().map(PlayerLeaderboardStat::get_pName).toList());
  }

  @Test
  void sortingWorksWhileTheValuesChange() throws Exception {
    List<PlayerLeaderboardStat> players = new ArrayList<>();
    for (int i = 0; i < 2000; i++) {
      players.add(player("p" + i, i));
    }
    AtomicBoolean done = new AtomicBoolean();
    AtomicReference<Throwable> problem = new AtomicReference<>();
    Thread changer = new Thread(() -> {
      Random random = new Random(1);
      while (!done.get()) {
        players.get(random.nextInt(2000)).set_sortedStat(random.nextInt());
      }
    });
    changer.start();
    try {
      for (int i = 0; i < 200; i++) {
        assertEquals(2000, Leaderboards.sorted(players).size());
      }
    } catch (RuntimeException e) {
      problem.set(e);
    } finally {
      done.set(true);
      changer.join();
    }
    assertNull(problem.get());
  }
}

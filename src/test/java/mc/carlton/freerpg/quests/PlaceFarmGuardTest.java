package mc.carlton.freerpg.quests;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class PlaceFarmGuardTest {

  private final UUID player = UUID.randomUUID();

  @Test
  void normalBuildingCountsEveryBlock() {
    PlaceFarmGuard guard = new PlaceFarmGuard();
    for (int i = 0; i < 10; i++) {
      assertTrue(guard.onPlace(player, "w:" + i + ":64:0", 1000L + i));
    }
  }

  @Test
  void placeAndBreakOnTheSameSpotEarnsNothing() {
    PlaceFarmGuard guard = new PlaceFarmGuard();
    assertTrue(guard.onPlace(player, "w:0:64:0", 0));
    for (int i = 1; i <= 20; i++) {
      guard.onBreak(player, "w:0:64:0", i * 2L);
      assertFalse(guard.onPlace(player, "w:0:64:0", i * 2L + 1));
    }
  }

  @Test
  void placeAndBreakWhileMovingAlongEarnsNothing() {
    PlaceFarmGuard guard = new PlaceFarmGuard();
    assertTrue(guard.onPlace(player, "w:0:64:0", 0));
    guard.onBreak(player, "w:0:64:0", 1);
    assertFalse(guard.onPlace(player, "w:1:64:0", 2));
    guard.onBreak(player, "w:1:64:0", 3);
    assertFalse(guard.onPlace(player, "w:2:64:0", 4));
    guard.onBreak(player, "w:2:64:0", 5);
    assertFalse(guard.onPlace(player, "w:3:64:0", 6));
    // building on without breaking counts again
    assertTrue(guard.onPlace(player, "w:4:64:0", 7));
  }

  @Test
  void breakingBlocksSomebodyElsePlacedOwesNothing() {
    PlaceFarmGuard guard = new PlaceFarmGuard();
    UUID other = UUID.randomUUID();
    assertTrue(guard.onPlace(other, "w:0:64:0", 0));
    guard.onBreak(player, "w:0:64:0", 1);
    assertTrue(guard.onPlace(player, "w:5:64:0", 2));
  }

  @Test
  void relogDoesNotClearWhatIsOwed() {
    PlaceFarmGuard guard = new PlaceFarmGuard();
    assertTrue(guard.onPlace(player, "w:0:64:0", 0));
    guard.onBreak(player, "w:0:64:0", 1);
    guard.forget(player);
    assertFalse(guard.onPlace(player, "w:0:64:0", 2));
  }

  @Test
  void oldPlacementsAreForgotten() {
    PlaceFarmGuard guard = new PlaceFarmGuard();
    assertTrue(guard.onPlace(player, "w:0:64:0", 0));
    long later = PlaceFarmGuard.MEMORY_MILLIS + 1;
    guard.onBreak(player, "w:0:64:0", later);
    assertTrue(guard.onPlace(player, "w:0:64:0", later + 1));
  }
}

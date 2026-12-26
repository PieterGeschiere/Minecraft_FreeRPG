package mc.carlton.freerpg.skills.perksAndAbilities;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ConnectedBlocksTest {

  private static List<Integer> line(int n) {
    return List.of(n - 1, n + 1);
  }

  @Test
  void findsEverythingConnectedWithoutTheStart() {
    Set<Integer> found = ConnectedBlocks.find(0, ConnectedBlocksTest::line,
        n -> n >= -2 && n <= 3, 100);
    assertEquals(Set.of(-2, -1, 1, 2, 3), found);
  }

  @Test
  void doesNotJumpOverAGap() {
    assertFalse(ConnectedBlocks.find(0, ConnectedBlocksTest::line, n -> n != 2 && n > -1, 100)
        .contains(3));
  }

  @Test
  void stopsJustPastTheLimitInAnEndlessForest() {
    assertEquals(51, ConnectedBlocks.find(0, ConnectedBlocksTest::line, n -> true, 50).size());
  }

  @Test
  void aVeryLongTreeDoesNotOverflowTheStack() {
    assertEquals(200_000, ConnectedBlocks.find(0, ConnectedBlocksTest::line,
        n -> n >= 0 && n <= 200_000, Integer.MAX_VALUE).size());
  }
}

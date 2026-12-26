package mc.carlton.freerpg.skills.perksAndAbilities;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class AgilitySprintTest {

  @Test
  void logoutForgetsOnlyThatPlayersSprint() {
    UUID leaving = UUID.randomUUID();
    UUID staying = UUID.randomUUID();
    Agility.playerSprintMap.put(leaving, 1L);
    Agility.playerSprintMap.put(staying, 2L);
    try {
      Agility.forget(leaving);
      assertFalse(Agility.playerSprintMap.containsKey(leaving));
      assertEquals(2L, Agility.playerSprintMap.get(staying));
    } finally {
      Agility.playerSprintMap.remove(staying);
    }
  }
}

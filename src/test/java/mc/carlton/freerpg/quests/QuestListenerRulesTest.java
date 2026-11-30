package mc.carlton.freerpg.quests;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.bukkit.event.inventory.InventoryAction;
import org.junit.jupiter.api.Test;

class QuestListenerRulesTest {

  @Test
  void rejectsNoOpInventoryAction() {
    assertFalse(QuestListener.canTakeSingleResult(InventoryAction.NOTHING, true, false, 0, 4, 64));
    assertFalse(QuestListener.canTakeSingleResult(null, true, false, 0, 4, 64));
  }

  @Test
  void rejectsIncompatibleOrFullCursor() {
    assertFalse(QuestListener.canTakeSingleResult(InventoryAction.PICKUP_ALL,
        false, false, 1, 4, 64));
    assertFalse(QuestListener.canTakeSingleResult(InventoryAction.PICKUP_ALL,
        false, true, 62, 4, 64));
    assertTrue(QuestListener.canTakeSingleResult(InventoryAction.PICKUP_ALL,
        false, true, 60, 4, 64));
    assertTrue(QuestListener.canTakeSingleResult(InventoryAction.PICKUP_ALL,
        true, false, 0, 4, 64));
  }

  @Test
  void allowsHotbarSwapAndDropActions() {
    assertTrue(QuestListener.canTakeSingleResult(InventoryAction.DROP_ONE_SLOT,
        false, false, 1, 1, 64));
    assertTrue(QuestListener.canTakeSingleResult(InventoryAction.HOTBAR_SWAP,
        false, false, 1, 1, 64));
  }
}

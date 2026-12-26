package mc.carlton.freerpg.events.misc;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.junit.jupiter.api.Test;

class CraftAmountTest {

  private static int crafts(ClickType click, boolean cursorEmpty, boolean slotFree,
      boolean cursorTakes, int space) {
    return CraftAmount.crafts(click, InventoryAction.PICKUP_ALL, cursorEmpty, slotFree,
        cursorTakes, 10, space);
  }

  @Test
  void shiftClickIsLimitedByTheSpaceInTheInventory() {
    assertEquals(10, crafts(ClickType.SHIFT_LEFT, true, true, true, 36));
    assertEquals(2, crafts(ClickType.SHIFT_LEFT, true, true, true, 2));
    assertEquals(0, crafts(ClickType.SHIFT_RIGHT, true, true, true, 0));
  }

  @Test
  void aNormalClickCraftsOnceOrNotAtAll() {
    assertEquals(1, crafts(ClickType.LEFT, true, true, true, 0));
    assertEquals(0, crafts(ClickType.LEFT, false, true, false, 36));
  }

  @Test
  void anOccupiedHotbarSlotCraftsNothing() {
    assertEquals(1, crafts(ClickType.NUMBER_KEY, true, true, true, 0));
    assertEquals(0, crafts(ClickType.NUMBER_KEY, true, false, true, 36));
  }

  @Test
  void throwingOutTheWholeStackPaysForAllOfIt() {
    assertEquals(1, crafts(ClickType.DROP, true, true, true, 0));
    assertEquals(10, crafts(ClickType.CONTROL_DROP, true, true, true, 0));
    assertEquals(0, crafts(ClickType.CONTROL_DROP, false, true, true, 0));
  }

  @Test
  void anActionThatDoesNothingIsFree() {
    assertEquals(0, CraftAmount.crafts(ClickType.LEFT, InventoryAction.NOTHING, true, true, true,
        10, 36));
  }
}

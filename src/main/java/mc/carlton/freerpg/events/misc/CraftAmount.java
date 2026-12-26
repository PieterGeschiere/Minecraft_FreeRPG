package mc.carlton.freerpg.events.misc;

import mc.carlton.freerpg.quests.QuestListener;
import org.bukkit.entity.HumanEntity;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.inventory.ItemStack;

/** How many times a click on the result of a crafting grid will really craft. */
final class CraftAmount {

  private CraftAmount() {
  }

  static int of(CraftItemEvent e, int craftsInGrid) {
    ItemStack result = e.getRecipe().getResult();
    HumanEntity crafter = e.getWhoClicked();
    boolean targetSlotFree = true;
    if (e.getClick() == ClickType.NUMBER_KEY) {
      targetSlotFree = isEmpty(crafter.getInventory().getItem(e.getHotbarButton()));
    } else if (e.getClick() == ClickType.SWAP_OFFHAND) {
      targetSlotFree = isEmpty(crafter.getInventory().getItemInOffHand());
    }
    int space = QuestListener.freeSpaceFor(crafter.getInventory().getStorageContents(), result)
        / Math.max(1, result.getAmount());
    return crafts(e.getClick(), e.getAction(), isEmpty(e.getCursor()), targetSlotFree,
        QuestListener.canTakeSingleResult(e.getAction(), e.getCursor(), result), craftsInGrid,
        space);
  }

  private static boolean isEmpty(ItemStack item) {
    return item == null || item.getType().isAir();
  }

  static int crafts(ClickType click, InventoryAction action, boolean cursorEmpty,
      boolean targetSlotFree, boolean cursorTakesResult, int craftsInGrid, int space) {
    if (action == InventoryAction.NOTHING) {
      return 0;
    }
    return switch (click) {
      case SHIFT_LEFT, SHIFT_RIGHT -> Math.min(craftsInGrid, space);
      case NUMBER_KEY, SWAP_OFFHAND -> targetSlotFree ? 1 : 0;
      case DROP -> cursorEmpty ? 1 : 0;
      case CONTROL_DROP -> cursorEmpty ? craftsInGrid : 0; //Throws out everything that can be made
      case LEFT, RIGHT -> cursorTakesResult ? 1 : 0;
      default -> 0;
    };
  }
}

package mc.carlton.freerpg.utils.gui;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.InventoryView;

/**
 * Marks the menus of the original skills (Skills, skill trees, Configuration, Confirmation and
 * Crafting Recipe). Their click handlers used to recognise them by title only, so a chest renamed
 * in an anvil counted as a menu; now the title must match <em>and</em> the inventory must carry
 * this holder. It is also a listener that stops items from being dragged into those menus (they
 * would be lost when the menu closes).
 */
public final class FrpgMenuHolder implements InventoryHolder, Listener {

  private final Player viewer;
  private Inventory inventory;

  private FrpgMenuHolder(Player viewer) {
    this.viewer = viewer;
  }

  /** The listener instance (registered once by the plugin); it is not a menu itself. */
  public FrpgMenuHolder() {
    this(null);
  }

  /** Creates a chest menu of the original skills for this player. */
  public static Inventory create(Player viewer, int size, String title) {
    FrpgMenuHolder holder = new FrpgMenuHolder(viewer);
    holder.inventory = Bukkit.createInventory(holder, size, title);
    return holder.inventory;
  }

  /** Whether the top inventory of this view is one of these menus. */
  public static boolean isMenu(InventoryView view) {
    return view != null && view.getTopInventory().getHolder() instanceof FrpgMenuHolder;
  }

  public Player getViewer() {
    return viewer;
  }

  @Override
  public Inventory getInventory() {
    return inventory;
  }

  @EventHandler(priority = EventPriority.HIGH)
  public void onDrag(InventoryDragEvent e) {
    if (isMenu(e.getView())) {
      e.setCancelled(true);
    }
  }
}

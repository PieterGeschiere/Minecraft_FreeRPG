package mc.carlton.freerpg.dimension;

import java.util.Locale;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

/**
 * The items Moonfall hands out and asks for. They are plain vanilla items (no custom items exist):
 * the "shard" is an Echo Shard and the "resin" is a Resin Clump, both changeable in moonfall.yml.
 */
public final class MoonfallItems {

  private MoonfallItems() {
  }

  private static Material material(String name, Material fallback) {
    Material found = name == null ? null : Material.matchMaterial(name.trim().toUpperCase(Locale.ROOT));
    return found == null || found.isAir() || !found.isItem() ? fallback : found;
  }

  /** The block the plugin puts on the dais of an arena. */
  public static Material altarMaterial() {
    String name = MoonfallConfig.bossAltarBlock();
    Material found = name == null ? null : Material.matchMaterial(name.trim().toUpperCase(Locale.ROOT));
    return found == null || !found.isBlock() || !found.isSolid() ? Material.CRYING_OBSIDIAN : found;
  }

  public static Material shardMaterial() {
    return material(MoonfallConfig.shardItem(), Material.ECHO_SHARD);
  }

  public static Material resinMaterial() {
    return material(MoonfallConfig.resinItem(), Material.RESIN_CLUMP);
  }

  public static ItemStack shard(int amount) {
    return new ItemStack(shardMaterial(), Math.max(1, amount));
  }

  public static ItemStack resin(int amount) {
    return new ItemStack(resinMaterial(), Math.max(1, amount));
  }

  /** Whether this stack is the shard item. */
  public static boolean isShard(ItemStack item) {
    return item != null && item.getType() == shardMaterial();
  }

  public static boolean isResin(ItemStack item) {
    return item != null && item.getType() == resinMaterial();
  }

  /** How many of this material the player carries. */
  public static int count(Player player, Material material) {
    int total = 0;
    PlayerInventory inventory = player.getInventory();
    for (ItemStack stack : inventory.getStorageContents()) {
      if (stack != null && stack.getType() == material) {
        total += stack.getAmount();
      }
    }
    return total;
  }

  /** Takes this many of the material from the player; false (and nothing taken) when too few. */
  public static boolean take(Player player, Material material, int amount) {
    if (amount <= 0) {
      return true;
    }
    if (count(player, material) < amount) {
      return false;
    }
    int left = amount;
    ItemStack[] contents = player.getInventory().getStorageContents();
    for (int i = 0; i < contents.length && left > 0; i++) {
      ItemStack stack = contents[i];
      if (stack == null || stack.getType() != material) {
        continue;
      }
      int taken = Math.min(left, stack.getAmount());
      left -= taken;
      if (stack.getAmount() == taken) {
        contents[i] = null;
      } else {
        stack.setAmount(stack.getAmount() - taken);
      }
    }
    player.getInventory().setStorageContents(contents);
    return true;
  }
}

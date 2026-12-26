package mc.carlton.freerpg.dimension;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import org.bukkit.Material;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

/** The loot of a ruin chest: a few weighted picks from the list in moonfall.yml. */
final class MoonfallLoot {

  /** One line of the list: how often it is picked and how many items it gives. */
  record Entry(String item, int weight, int min, int max) {
  }

  private static final Map<String, String> DEFAULTS = new LinkedHashMap<>();

  static {
    DEFAULTS.put("SHARD", "10 1 2");
    DEFAULTS.put("RESIN", "14 2 5");
    DEFAULTS.put("IRON_INGOT", "14 2 6");
    DEFAULTS.put("GOLD_INGOT", "10 2 5");
    DEFAULTS.put("AMETHYST_SHARD", "12 3 8");
    DEFAULTS.put("BREAD", "10 2 5");
    DEFAULTS.put("ARROW", "10 8 24");
    DEFAULTS.put("EXPERIENCE_BOTTLE", "8 2 6");
    DEFAULTS.put("GOLDEN_APPLE", "4 1 1");
    DEFAULTS.put("DIAMOND", "4 1 2");
    DEFAULTS.put("BOOK", "3 1 1");
  }

  private MoonfallLoot() {
  }

  /** Reads "weight min max"; empty for a line that makes no sense or can never be picked. */
  static Optional<Entry> parse(String item, String line) {
    String[] parts = line == null ? new String[0] : line.trim().split("\\s+");
    if (parts.length != 3) {
      return Optional.empty();
    }
    try {
      int weight = Integer.parseInt(parts[0]);
      int min = Integer.parseInt(parts[1]);
      int max = Integer.parseInt(parts[2]);
      return weight > 0 && min > 0 && max >= min && max <= 64
          ? Optional.of(new Entry(item, weight, min, max)) : Optional.empty();
    } catch (NumberFormatException e) {
      return Optional.empty();
    }
  }

  static List<Entry> entries(Map<String, String> lines) {
    List<Entry> entries = new ArrayList<>();
    (lines.isEmpty() ? DEFAULTS : lines).forEach((item, line) ->
        parse(item.toUpperCase(java.util.Locale.ROOT), line).ifPresent(entries::add));
    return entries;
  }

  /** Picks entries, never the same one twice in a chest. */
  static List<Entry> pick(List<Entry> entries, int rolls, Random random) {
    List<Entry> pool = new ArrayList<>(entries);
    List<Entry> picked = new ArrayList<>();
    while (picked.size() < rolls && !pool.isEmpty()) {
      int total = pool.stream().mapToInt(Entry::weight).sum();
      int roll = random.nextInt(total);
      for (Entry entry : pool) {
        roll -= entry.weight();
        if (roll < 0) {
          picked.add(entry);
          pool.remove(entry);
          break;
        }
      }
    }
    return picked;
  }

  /** SHARD, RESIN and BOOK (a rare enchanted book) are special names; the rest are vanilla items. */
  private static ItemStack stack(Entry entry, int amount) {
    return switch (entry.item()) {
      case "SHARD" -> MoonfallItems.shard(amount);
      case "RESIN" -> MoonfallItems.resin(amount);
      case "BOOK" -> MoonfallBoss.randomRareBook();
      default -> {
        Material material = Material.matchMaterial(entry.item());
        yield material == null || !material.isItem() || material.isAir() ? null
            : new ItemStack(material, Math.min(amount, material.getMaxStackSize()));
      }
    };
  }

  static void fill(Inventory chest, Random random) {
    int rolls = MoonfallConfig.ruinLootRolls();
    for (Entry entry : pick(entries(MoonfallConfig.ruinLoot()), rolls, random)) {
      ItemStack item = stack(entry, entry.min() + random.nextInt(entry.max() - entry.min() + 1));
      if (item == null) {
        continue; // an unknown name in the config
      }
      int slot = random.nextInt(chest.getSize());
      while (chest.getItem(slot) != null) {
        slot = (slot + 1) % chest.getSize(); // there are fewer picks than slots
      }
      chest.setItem(slot, item);
    }
  }
}

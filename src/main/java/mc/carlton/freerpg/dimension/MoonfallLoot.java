package mc.carlton.freerpg.dimension;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** The loot of Moonfall chests and vaults. Pure logic: items are named by key, the game maps them. */
public final class MoonfallLoot {

  /** A stack to give: a material name, or "resin" or "shard". */
  public record Drop(String key, int amount) {
  }

  private record Entry(String key, int min, int max, int weight, boolean rareOnly) {
  }

  private static final List<Entry> TABLE = List.of(
      new Entry("GOLD_NUGGET", 3, 9, 8, false),
      new Entry("IRON_INGOT", 2, 5, 8, false),
      new Entry("ARROW", 8, 20, 6, false),
      new Entry("COOKED_BEEF", 3, 6, 6, false),
      new Entry("AMETHYST_SHARD", 2, 6, 5, false),
      new Entry("LAPIS_LAZULI", 3, 8, 5, false),
      new Entry("resin", 1, 2, 4, false),
      new Entry("shard", 1, 1, 2, false),
      new Entry("GOLDEN_APPLE", 1, 1, 3, true),
      new Entry("ENDER_PEARL", 1, 3, 3, true),
      new Entry("DIAMOND", 1, 2, 2, true),
      new Entry("resin", 2, 4, 5, true),
      new Entry("shard", 1, 3, 4, true),
      new Entry("EXPERIENCE_BOTTLE", 3, 8, 4, true));

  private MoonfallLoot() {
  }

  /**
   * Rolls the contents of a chest: 2 to 4 different entries for a common chest, 4 to 6 for a rare
   * one (rare chests can also hold the rare entries). The same key can appear twice in the table
   * (a plain and a rare version), so the result is merged by key.
   */
  public static List<Drop> roll(boolean rare, Random random) {
    List<Entry> pool = new ArrayList<>();
    for (Entry entry : TABLE) {
      if (!entry.rareOnly() || rare) {
        pool.add(entry);
      }
    }
    int picks = rare ? 4 + random.nextInt(3) : 2 + random.nextInt(3);
    Map<String, Integer> merged = new LinkedHashMap<>();
    for (int i = 0; i < picks && !pool.isEmpty(); i++) {
      long total = 0;
      for (Entry entry : pool) {
        total += entry.weight();
      }
      long roll = (long) (random.nextDouble() * total);
      Entry chosen = pool.get(pool.size() - 1);
      for (Entry entry : pool) {
        roll -= entry.weight();
        if (roll < 0) {
          chosen = entry;
          break;
        }
      }
      pool.remove(chosen);
      int amount = chosen.min() + random.nextInt(chosen.max() - chosen.min() + 1);
      merged.merge(chosen.key(), amount, Integer::sum);
    }
    List<Drop> drops = new ArrayList<>();
    for (Map.Entry<String, Integer> entry : merged.entrySet()) {
      drops.add(new Drop(entry.getKey(), entry.getValue()));
    }
    return drops;
  }
}

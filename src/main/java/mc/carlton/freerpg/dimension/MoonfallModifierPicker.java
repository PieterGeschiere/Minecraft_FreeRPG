package mc.carlton.freerpg.dimension;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;

/** Picks the modifier of a Moonfall day: weighted, never the same as yesterday's, may be none. */
public final class MoonfallModifierPicker {

  private MoonfallModifierPicker() {
  }

  /**
   * @param weights modifiers with their weights; entries of weight 0 or less are never picked
   * @param previous yesterday's modifier, or null; skipped unless it is the only choice left
   * @param noneChance chance (0 to 1) of a day without modifier
   * @return the pick, or empty for a day without modifier (or when nothing can be picked)
   */
  public static Optional<MoonfallModifier> pick(Map<MoonfallModifier, Integer> weights,
      MoonfallModifier previous, double noneChance, Random random) {
    List<MoonfallModifier> pool = new ArrayList<>();
    for (Map.Entry<MoonfallModifier, Integer> entry : weights.entrySet()) {
      if (entry.getValue() != null && entry.getValue() > 0) {
        pool.add(entry.getKey());
      }
    }
    if (pool.isEmpty()) {
      return Optional.empty();
    }
    if (noneChance > 0 && random.nextDouble() < noneChance) {
      return Optional.empty();
    }
    if (previous != null && pool.size() > 1) {
      pool.remove(previous);
    }
    long total = 0;
    for (MoonfallModifier modifier : pool) {
      total += weights.get(modifier);
    }
    long roll = (long) (random.nextDouble() * total);
    for (MoonfallModifier modifier : pool) {
      roll -= weights.get(modifier);
      if (roll < 0) {
        return Optional.of(modifier);
      }
    }
    return Optional.of(pool.get(pool.size() - 1));
  }
}

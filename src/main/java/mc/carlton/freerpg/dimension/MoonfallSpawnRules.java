package mc.carlton.freerpg.dimension;

import java.util.Map;
import java.util.Random;

/** The dice of the Moonfall monster spawner. Pure logic. */
public final class MoonfallSpawnRules {

  /** Spawns stay this far from the player at least, and this far at most. */
  public static final double MIN_DISTANCE = 20.0;
  public static final double MAX_DISTANCE = 36.0;

  private MoonfallSpawnRules() {
  }

  /** Whether one more monster may spawn near a player. */
  public static boolean maySpawn(int nearby, int cap) {
    return cap > 0 && nearby < cap;
  }

  /** A weighted pick of a name; null when nothing has weight. */
  public static String pickType(Map<String, Integer> weights, Random random) {
    long total = 0;
    for (int weight : weights.values()) {
      total += Math.max(0, weight);
    }
    if (total <= 0) {
      return null;
    }
    long roll = (long) (random.nextDouble() * total);
    String last = null;
    for (Map.Entry<String, Integer> entry : weights.entrySet()) {
      if (entry.getValue() <= 0) {
        continue;
      }
      last = entry.getKey();
      roll -= entry.getValue();
      if (roll < 0) {
        return entry.getKey();
      }
    }
    return last;
  }

  /** A random horizontal offset (dx, dz) between {@link #MIN_DISTANCE} and {@link #MAX_DISTANCE}. */
  public static double[] offset(Random random) {
    double angle = random.nextDouble() * Math.PI * 2;
    double distance = MIN_DISTANCE + random.nextDouble() * (MAX_DISTANCE - MIN_DISTANCE);
    return new double[] {Math.cos(angle) * distance, Math.sin(angle) * distance};
  }

  /** A chance roll that never succeeds at 0 and always at 1. */
  public static boolean roll(double chance, Random random) {
    return chance > 0 && random.nextDouble() < chance;
  }

  /** How many shards a kill drops: none, or one (two for an elite that rolls well). */
  public static int shardCount(boolean elite, double chance, double eliteChance, Random random) {
    if (!roll(elite ? eliteChance : chance, random)) {
      return 0;
    }
    return elite && random.nextDouble() < 0.25 ? 2 : 1;
  }
}

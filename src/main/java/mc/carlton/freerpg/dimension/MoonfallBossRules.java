package mc.carlton.freerpg.dimension;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** The pure rules of the Moonfall boss: phases, scaling, who gets rewards, cooldowns. */
public final class MoonfallBossRules {

  private MoonfallBossRules() {
  }

  /** The phase (0, 1 or 2) for the share of health that is left: below 2/3 is 1, below 1/3 is 2. */
  public static int phaseFor(double healthFraction) {
    if (healthFraction <= 1.0 / 3.0) {
      return 2;
    }
    if (healthFraction <= 2.0 / 3.0) {
      return 1;
    }
    return 0;
  }

  /** The boss health for this many fighters: every extra fighter adds a share of the base. */
  public static double scaledHealth(double base, int fighters, double perExtra) {
    int extra = Math.max(0, fighters - 1);
    return Math.max(1.0, base * (1.0 + Math.max(0.0, perExtra) * Math.min(extra, 9)));
  }

  /** Whether the boss is still close enough to its altar, given the offset from it. */
  public static boolean insideLeash(double dx, double dy, double dz, double leash) {
    return Math.hypot(dx, dz) <= leash && dy >= -12 && dy <= 20;
  }

  /**
   * The share of the damage the boss really takes. The server limits how much health a mob can
   * have; what does not fit makes the boss tougher instead, so big groups still get a real fight.
   */
  public static double damageTaken(double wantedHealth, double realHealth) {
    return wantedHealth <= realHealth || realHealth <= 0 ? 1.0 : realHealth / wantedHealth;
  }

  /** Milliseconds left of a cooldown; 0 or less when it is over. */
  public static long cooldownLeft(long nowMillis, long lastMillis, long cooldownMillis) {
    if (lastMillis <= 0) {
      return 0;
    }
    return lastMillis + cooldownMillis - nowMillis;
  }

  /** Whether the boss should give up: nobody has been near it for too long. */
  public static boolean abandoned(long aloneTicks, long limitTicks) {
    return aloneTicks >= limitTicks;
  }

  /** The damage each player did to the boss. Damage is capped so a huge hit cannot exceed the health. */
  public static final class DamageLedger {

    private final Map<UUID, Double> damage = new HashMap<>();

    public void add(UUID id, double amount) {
      if (amount > 0 && Double.isFinite(amount)) {
        damage.merge(id, amount, Double::sum);
      }
    }

    public double total() {
      double total = 0;
      for (double value : damage.values()) {
        total += value;
      }
      return total;
    }

    /** The share (0 to 1) of all damage this player did. */
    public double share(UUID id) {
      double total = total();
      return total <= 0 ? 0.0 : damage.getOrDefault(id, 0.0) / total;
    }

    /** The players whose share reaches the minimum, best first. */
    public List<UUID> eligible(double minShare) {
      List<UUID> list = new ArrayList<>();
      for (UUID id : damage.keySet()) {
        if (share(id) >= minShare) {
          list.add(id);
        }
      }
      list.sort((a, b) -> Double.compare(damage.get(b), damage.get(a)));
      return list;
    }

    /** Everybody who did any damage. */
    public Set<UUID> fighters() {
      return Set.copyOf(damage.keySet());
    }

    public void clear() {
      damage.clear();
    }
  }
}

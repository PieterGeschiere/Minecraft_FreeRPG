package mc.carlton.freerpg.utils.game;

import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

/**
 * Damage a perk deals on top of a normal hit. It names the player as the attacker, so protection
 * plugins, party friendly fire and kill credit all work, while FreeRPG's own hit listeners leave it
 * alone (it must not trigger the perks again).
 */
public final class ExtraDamage {

  private static boolean active = false;
  private static boolean blocked = false;

  private ExtraDamage() {
  }

  /** Whether the damage event being handled right now was caused by {@link #hit}. */
  public static boolean isActive() {
    return active;
  }

  /** Called by the hit listener: whether another plugin cancelled the current extra damage. */
  public static void report(boolean cancelled) {
    blocked = cancelled;
  }

  /** Damage that ignores armor, like {@code damage(double)} without an attacker. */
  public static boolean hit(LivingEntity target, double amount, Player attacker) {
    return hit(target, amount, attacker, DamageType.GENERIC);
  }

  /** Returns false when the damage was blocked by protection. */
  public static boolean hit(LivingEntity target, double amount, Player attacker,
      DamageType type) {
    if (amount <= 0) {
      return true;
    }
    DamageSource source = DamageSource.builder(type).withCausingEntity(attacker)
        .withDirectEntity(attacker).build();
    boolean wasActive = active;
    active = true;
    blocked = false;
    try {
      target.damage(amount, source);
      return !blocked;
    } finally {
      active = wasActive;
      blocked = false;
    }
  }
}

package mc.carlton.freerpg.elites.affix;

import mc.carlton.freerpg.elites.Affix;
import mc.carlton.freerpg.elites.EliteConfig;
import mc.carlton.freerpg.elites.EliteEffects;
import org.bukkit.GameMode;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;

/** Reflects a part of the melee damage back at the player who hit it. */
public class Thorns implements Affix {

  private static boolean reflecting;

  /** True while Thorns is applying reflected damage so onHit affixes do not fire recursively. */
  public static boolean isReflecting() {
    return reflecting;
  }

  @Override
  public String id() {
    return "thorns";
  }

  /** The damage given back for a hit of this size. */
  static double reflected(double damage, double fraction) {
    return Math.max(0.0, damage * fraction);
  }

  @Override
  public void onDamaged(LivingEntity mob, EntityDamageEvent event) {
    if (reflecting) {
      return;
    }
    EntityDamageEvent.DamageCause cause = event.getCause();
    if (cause != EntityDamageEvent.DamageCause.ENTITY_ATTACK
        && cause != EntityDamageEvent.DamageCause.ENTITY_SWEEP_ATTACK) {
      return;
    }
    if (event instanceof EntityDamageByEntityEvent byEntity
        && byEntity.getDamager() instanceof Player attacker
        && attacker.getGameMode() != GameMode.CREATIVE
        && attacker.getGameMode() != GameMode.SPECTATOR) {
      double back = reflected(event.getDamage(), EliteConfig.affixDouble(id(), "reflect", 0.25));
      if (back > 0.0) {
        reflecting = true;
        try {
          attacker.damage(back, mob);
        } finally {
          reflecting = false;
        }
        EliteEffects.thorns(mob, attacker);
      }
    }
  }
}

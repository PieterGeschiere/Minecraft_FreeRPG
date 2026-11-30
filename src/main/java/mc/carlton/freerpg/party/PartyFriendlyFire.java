package mc.carlton.freerpg.party;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.entity.AreaEffectCloud;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.entity.Tameable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.AreaEffectCloudApplyEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PotionSplashEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectTypeCategory;

/** Stops party members from hurting each other while friendly fire is off. */
public final class PartyFriendlyFire implements Listener {

  private final Map<UUID, Long> lastMessage = new HashMap<>();

  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  public void onDamage(EntityDamageByEntityEvent e) {
    if (!(e.getEntity() instanceof Player victim) || Parties.manager() == null) {
      return;
    }
    Player attacker = attackerOf(e);
    if (attacker == null) {
      return;
    }
    if (shouldBlock(attacker, victim)) {
      e.setCancelled(true);
      notifyBlocked(attacker);
    }
  }

  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  public void onPotionSplash(PotionSplashEvent e) {
    if (Parties.manager() == null || !(e.getPotion().getShooter() instanceof Player attacker)) {
      return;
    }
    boolean harmful = false;
    for (PotionEffect effect : e.getPotion().getEffects()) {
      if (effect.getType().getCategory() == PotionEffectTypeCategory.HARMFUL) {
        harmful = true;
        break;
      }
    }
    if (!harmful) {
      return;
    }
    boolean blockedAny = false;
    for (LivingEntity affected : e.getAffectedEntities()) {
      if (affected instanceof Player victim && shouldBlock(attacker, victim)) {
        e.setIntensity(victim, 0.0);
        blockedAny = true;
      }
    }
    if (blockedAny) {
      notifyBlocked(attacker);
    }
  }

  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  public void onCloudApply(AreaEffectCloudApplyEvent e) {
    if (Parties.manager() == null || !(e.getEntity().getSource() instanceof Player attacker)) {
      return;
    }
    boolean harmful = false;
    if (e.getEntity().getBasePotionType() != null) {
      for (PotionEffect effect : e.getEntity().getBasePotionType().getPotionEffects()) {
        if (effect.getType().getCategory() == PotionEffectTypeCategory.HARMFUL) {
          harmful = true;
          break;
        }
      }
    }
    if (!harmful) {
      for (PotionEffect effect : e.getEntity().getCustomEffects()) {
        if (effect.getType().getCategory() == PotionEffectTypeCategory.HARMFUL) {
          harmful = true;
          break;
        }
      }
    }
    if (!harmful) {
      return;
    }
    e.getAffectedEntities().removeIf(
        entity -> entity instanceof Player victim && shouldBlock(attacker, victim));
  }

  private static boolean shouldBlock(Player attacker, Player victim) {
    PartyManager manager = Parties.manager();
    return manager != null && FriendlyFireRules.shouldCancel(
        manager.partyOf(attacker.getUniqueId()),
        manager.partyOf(victim.getUniqueId()), attacker.getUniqueId(), victim.getUniqueId());
  }

  private void notifyBlocked(Player attacker) {
    long now = System.currentTimeMillis();
    Long last = lastMessage.get(attacker.getUniqueId());
    if (last == null || now - last > 1000) {
      lastMessage.put(attacker.getUniqueId(), now);
      attacker.sendMessage(PartyMessages.prefixed(attacker, "partyFriendlyFireBlocked"));
    }
  }

  private static Player attackerOf(EntityDamageByEntityEvent e) {
    if (e.getDamager() instanceof Player player) {
      return player;
    }
    if (e.getDamager() instanceof Projectile projectile
        && projectile.getShooter() instanceof Player shooter) {
      return shooter;
    }
    if (e.getDamager() instanceof AreaEffectCloud cloud
        && cloud.getSource() instanceof Player source) {
      return source;
    }
    if (e.getDamager() instanceof Tameable pet && pet.isTamed()
        && pet.getOwner() instanceof Player owner) {
      return owner;
    }
    if (e.getDamager() instanceof TNTPrimed tnt && tnt.getSource() instanceof Player source) {
      return source;
    }
    return null;
  }
}

package mc.carlton.freerpg.events.combat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import mc.carlton.freerpg.config.ConfigLoad;
import mc.carlton.freerpg.core.info.player.PlayerStats;
import mc.carlton.freerpg.utils.game.ExtraDamage;
import mc.carlton.freerpg.utils.globalVariables.ItemGroups;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Tag;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Animals;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.ThrownPotion;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.PotionSplashEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.potion.PotionEffectTypeCategory;

/**
 * Makes thrown potions last longer and hit harder for skilled alchemists. Minecraft itself applies
 * the normal potion right after this event; only the stronger version is added here.
 */
public class PotionSplash implements Listener {

  /** Minecraft skips what is left of an effect when it is this short (ticks). */
  private static final int SHORTEST_EFFECT = 20;

  @EventHandler(priority = EventPriority.HIGHEST)
  void onPotionSplash(PotionSplashEvent e) {
    if (e.isCancelled()) {
      return;
    }
    ConfigLoad configLoad = new ConfigLoad();
    if (!configLoad.getAllowedSkillsMap().get("alchemy")) {
      return;
    }
    ThrownPotion potionEntity = e.getPotion();
    if (!(potionEntity.getShooter() instanceof Player)) {
      return;
    }
    Player p = (Player) potionEntity.getShooter();
    if (p.getGameMode() == GameMode.CREATIVE) {
      return;
    }
    PlayerStats pStatClass = new PlayerStats(p);
    Map<String, ArrayList<Number>> pStat = pStatClass.getPlayerData();
    int potionMasterLevel = (int) pStat.get("alchemy").get(13);
    if ((int) pStat.get("global").get(15) != 1) {
      potionMasterLevel = 0;
    }
    int potionDurationLevel = (int) pStat.get("alchemy").get(4);
    double durationMultiplier = potionDurationLevel * 0.001 + 1;
    List<PotionEffectType> harmfulEffects = new ItemGroups().getHarmfulEffects();
    for (LivingEntity entity : new ArrayList<>(e.getAffectedEntities())) {
      double intensity = e.getIntensity(entity);
      if (intensity <= 0) {
        continue;
      }
      for (PotionEffect effect : potionEntity.getEffects()) {
        boolean harmful = harmfulEffects.contains(effect.getType())
            || effect.getType().getCategory() == PotionEffectTypeCategory.HARMFUL;
        if (harmful && !mayWeaken(p, entity, configLoad)) {
          continue; //The normal potion still works, it just gets no bonus
        }
        if (effect.getType().equals(PotionEffectType.INSTANT_DAMAGE)
            || effect.getType().equals(PotionEffectType.INSTANT_HEALTH)) {
          if (potionMasterLevel > 0) {
            strongerInstantEffect(p, entity, effect, intensity);
          }
          continue;
        }
        int duration = boostedDuration(effect.getDuration(), intensity, durationMultiplier);
        if (effect.isInfinite() || duration > SHORTEST_EFFECT) {
          entity.addPotionEffect(new PotionEffect(effect.getType(),
              effect.isInfinite() ? PotionEffect.INFINITE_DURATION : duration,
              effect.getAmplifier() + potionMasterLevel));
        }
      }
    }
  }

  /** Whether the bonus of a harmful potion counts against this target. */
  private static boolean mayWeaken(Player thrower, LivingEntity target, ConfigLoad configLoad) {
    if (target.equals(thrower)) {
      return false;
    }
    if (target instanceof Player) {
      return configLoad.isAllowPvP();
    }
    return !(target instanceof Animals) || configLoad.isAllowHurtAnimals();
  }

  /** One potion level more of harming or healing, weaker further from the splash. */
  private static void strongerInstantEffect(Player thrower, LivingEntity target,
      PotionEffect effect, double intensity) {
    boolean harming = effect.getType().equals(PotionEffectType.INSTANT_DAMAGE);
    //Harming heals the undead, and healing hurts them
    boolean inverted = Tag.ENTITY_TYPES_INVERTED_HEALING_AND_HARM.isTagged(target.getType());
    if (harming != inverted) {
      if (!mayWeaken(thrower, target, new ConfigLoad())) {
        return;
      }
      //Minecraft's own weaker hit follows at once and is swallowed by the hurt cooldown
      ExtraDamage.hit(target, instantAmount(6, effect.getAmplifier() + 1, intensity), thrower,
          DamageType.INDIRECT_MAGIC);
      return;
    }
    //Healing adds up, so only the difference with the normal potion is added
    heal(target, instantAmount(4, effect.getAmplifier() + 1, intensity)
        - instantAmount(4, effect.getAmplifier(), intensity));
  }

  private static void heal(LivingEntity target, double amount) {
    AttributeInstance maxHealth = target.getAttribute(Attribute.MAX_HEALTH);
    if (amount <= 0 || target.isDead() || target.getHealth() <= 0 || maxHealth == null) {
      return;
    }
    EntityRegainHealthEvent event = new EntityRegainHealthEvent(target, amount,
        EntityRegainHealthEvent.RegainReason.MAGIC);
    Bukkit.getPluginManager().callEvent(event);
    if (!event.isCancelled()) {
      target.setHealth(Math.max(0,
          Math.min(maxHealth.getValue(), target.getHealth() + event.getAmount())));
    }
  }

  /** The duration in ticks: shorter further from the splash, as in Minecraft, times the bonus. */
  static int boostedDuration(int duration, double intensity, double multiplier) {
    return (int) Math.min(Integer.MAX_VALUE, Math.round(duration * intensity * multiplier));
  }

  /** Minecraft's strength of an instant effect: doubles per level, weaker further away. */
  static int instantAmount(int base, int amplifier, double intensity) {
    return (int) (intensity * (base << Math.max(0, Math.min(amplifier, 20))) + 0.5);
  }
}

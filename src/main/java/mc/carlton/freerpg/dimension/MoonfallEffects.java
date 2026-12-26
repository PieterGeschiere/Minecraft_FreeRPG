package mc.carlton.freerpg.dimension;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import mc.carlton.freerpg.FreeRPG;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Vector;

/**
 * What the daily modifiers do besides the ones coded in the manager (Low Gravity, Hungry Night,
 * Glowing Mobs, Glass Cannon, Fog Surge). Skill modifiers are read by the skill code through the
 * hooks in {@code WorldEvents}; mob modifiers are applied when a monster spawns or on the beat.
 */
public final class MoonfallEffects {

  private static final Random RANDOM = new Random();
  private static final Map<UUID, Integer> STARFALL_COUNT = new HashMap<>();

  private MoonfallEffects() {
  }

  private static MoonfallModifier current() {
    return MoonfallManager.currentModifier();
  }

  // ------------------------------------------------------------------ skill hooks

  /** The exp multiplier of the modifier for a skill (1.0 when none applies). */
  public static double xpMultiplier(String skill) {
    MoonfallModifier modifier = current();
    if (modifier == null || skill == null) {
      return 1.0;
    }
    String name = skill.toLowerCase(java.util.Locale.ROOT);
    double value = Math.max(1.0, MoonfallConfig.modifierNumber(modifier, "xpMultiplier", 1.5));
    return switch (modifier) {
      case GOLD_RUSH -> name.equals("mining") ? value : 1.0;
      case FORGE_FEVER -> name.equals("smelting") || name.equals("repair") ? value : 1.0;
      case SCHOLARS_MOON -> name.equals("enchanting") || name.equals("alchemy") ? value : 1.0;
      default -> 1.0;
    };
  }

  public static double soulMultiplier() {
    MoonfallModifier modifier = current();
    return modifier == MoonfallModifier.SOUL_STORM
        ? Math.max(1.0, MoonfallConfig.modifierNumber(modifier, "multiplier", 2.0)) : 1.0;
  }

  public static double flamePickBonus() {
    MoonfallModifier modifier = current();
    return modifier == MoonfallModifier.FORGE_FEVER
        ? Math.max(0.0, MoonfallConfig.modifierNumber(modifier, "flamePickBonus", 0.25)) : 0.0;
  }

  /** How many monsters the spawner allows compared to normal (Eclipse is a quiet day). */
  public static double spawnMultiplier() {
    MoonfallModifier modifier = current();
    return modifier == MoonfallModifier.ECLIPSE
        ? Math.max(0.0, Math.min(1.0, MoonfallConfig.modifierNumber(modifier, "spawnMultiplier", 0.3)))
        : 1.0;
  }

  // ------------------------------------------------------------------ mobs

  private static NamespacedKey key(String name) {
    return new NamespacedKey(FreeRPG.getPlugin(FreeRPG.class), name);
  }

  private static void addModifier(LivingEntity mob, Attribute attribute, String name, double amount,
      AttributeModifier.Operation operation) {
    AttributeInstance instance = mob.getAttribute(attribute);
    if (instance == null) {
      return;
    }
    NamespacedKey key = key(name);
    for (AttributeModifier existing : instance.getModifiers()) {
      if (key.equals(existing.getKey())) {
        return;
      }
    }
    instance.addModifier(new AttributeModifier(key, amount, operation, EquipmentSlotGroup.ANY));
  }

  private static void removeModifier(LivingEntity mob, Attribute attribute, String name) {
    AttributeInstance instance = mob.getAttribute(attribute);
    if (instance == null) {
      return;
    }
    NamespacedKey key = key(name);
    for (AttributeModifier existing : List.copyOf(instance.getModifiers())) {
      if (key.equals(existing.getKey())) {
        instance.removeModifier(existing);
      }
    }
  }

  /** A monster spawned in Moonfall: Swift Mobs, Titan Night and Double Trouble. */
  static void onSpawn(LivingEntity mob, CreatureSpawnEvent.SpawnReason reason) {
    MoonfallModifier modifier = current();
    if (modifier == null || !(mob instanceof Enemy) || MoonfallBoss.isBossOrAdd(mob)) {
      return;
    }
    switch (modifier) {
      case SWIFT_MOBS -> addModifier(mob, Attribute.MOVEMENT_SPEED, "moonfall_swift",
          MoonfallConfig.modifierNumber(modifier, "speedBonus", 0.3),
          AttributeModifier.Operation.ADD_SCALAR);
      case TITAN_NIGHT -> {
        addModifier(mob, Attribute.SCALE, "moonfall_titan_scale",
            MoonfallConfig.modifierNumber(modifier, "scaleBonus", 0.5),
            AttributeModifier.Operation.ADD_SCALAR);
        addModifier(mob, Attribute.MAX_HEALTH, "moonfall_titan_health",
            MoonfallConfig.modifierNumber(modifier, "healthBonus", 1.0),
            AttributeModifier.Operation.ADD_SCALAR);
        AttributeInstance health = mob.getAttribute(Attribute.MAX_HEALTH);
        if (health != null) {
          mob.setHealth(health.getValue());
        }
      }
      case DOUBLE_TROUBLE -> {
        // a twin of a natural spawn; twins pay nothing, and never make twins themselves
        if (reason == CreatureSpawnEvent.SpawnReason.NATURAL
            && MoonfallSpawnRules.roll(MoonfallConfig.modifierNumber(modifier, "chance", 0.5),
            RANDOM)) {
          Class<? extends org.bukkit.entity.Entity> type = mob.getType().getEntityClass();
          if (type != null && LivingEntity.class.isAssignableFrom(type)) {
            LivingEntity made = mob.getWorld().spawn(mob.getLocation(),
                type.asSubclass(LivingEntity.class), CreatureSpawnEvent.SpawnReason.CUSTOM, true,
                twin -> twin.getPersistentDataContainer()
                    .set(key("moonfall_spawner_mob"), PersistentDataType.BYTE, (byte) 1));
            made.setCanPickupItems(false); // it must not walk off with the gear of a dead player
          }
        }
      }
      default -> {
      }
    }
  }

  /** A player killed a monster: Exploding Loot blows up some of them. */
  static void onKill(LivingEntity mob) {
    MoonfallModifier modifier = current();
    if (modifier == MoonfallModifier.EXPLODING_LOOT
        && MoonfallSpawnRules.roll(MoonfallConfig.modifierNumber(modifier, "chance", 0.25), RANDOM)) {
      // no block damage and no fire: it only hurts what stands near the body
      mob.getWorld().createExplosion(mob.getLocation(),
          (float) MoonfallConfig.modifierNumber(modifier, "power", 1.5), false, false);
    }
  }

  // ------------------------------------------------------------------ the beat

  /** Every beat (10 ticks): Swift Mobs for existing monsters, Moonquake and Starfall. */
  static void beat(World world, int beat) {
    MoonfallModifier modifier = current();
    if (modifier == null) {
      return;
    }
    switch (modifier) {
      case SWIFT_MOBS -> {
        if (beat % 20 == 0) {
          for (Enemy monster : world.getEntitiesByClass(Enemy.class)) {
            onSpawn(monster, CreatureSpawnEvent.SpawnReason.CUSTOM);
          }
        }
      }
      case MOONQUAKE -> {
        if (beat % 30 == 0) {
          quake(world, modifier);
        }
      }
      case STARFALL -> {
        if (beat % 150 == 0) {
          starfall(world, modifier);
        }
      }
      default -> {
      }
    }
  }

  private static void quake(World world, MoonfallModifier modifier) {
    double strength = Math.max(0.0, MoonfallConfig.modifierNumber(modifier, "strength", 0.25));
    for (Player player : world.getPlayers()) {
      if (player.getGameMode() == GameMode.SPECTATOR) {
        continue;
      }
      player.playSound(player.getLocation(), Sound.ENTITY_WARDEN_HEARTBEAT, 1.0f, 0.5f);
      player.spawnParticle(Particle.CRIT, player.getLocation().add(0, 0.2, 0), 12, 1.5, 0.1, 1.5, 0.0);
      if (player.isOnGround()) {
        player.setVelocity(player.getVelocity().add(new Vector((RANDOM.nextDouble() - 0.5) * strength,
            0.15, (RANDOM.nextDouble() - 0.5) * strength)));
      }
    }
    // monsters are shaken too, so they stumble off the edges more often
    for (Enemy monster : world.getEntitiesByClass(Enemy.class)) {
      monster.setVelocity(monster.getVelocity().add(new Vector(
          (RANDOM.nextDouble() - 0.5) * strength * 2, 0.1, (RANDOM.nextDouble() - 0.5) * strength * 2)));
    }
  }

  private static void starfall(World world, MoonfallModifier modifier) {
    int cap = Math.max(0, (int) MoonfallConfig.modifierNumber(modifier, "perPlayerCap", 4));
    for (Player player : world.getPlayers()) {
      if (player.getGameMode() == GameMode.SPECTATOR || player.getGameMode() == GameMode.CREATIVE
          || !MoonfallManager.isActive(player)) {
        continue; // idle players get no stars
      }
      int fallen = STARFALL_COUNT.getOrDefault(player.getUniqueId(), 0);
      if (fallen >= cap) {
        continue;
      }
      Location at = findStarfallSpot(world, player.getLocation());
      if (at == null) {
        continue;
      }
      STARFALL_COUNT.put(player.getUniqueId(), fallen + 1);
      Item shard = world.dropItem(at, MoonfallItems.shard(1));
      shard.setGlowing(true);
      world.playSound(at, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 2.0f, 0.6f);
    }
  }

  private static Location findStarfallSpot(World world, Location center) {
    for (int attempt = 0; attempt < 8; attempt++) {
      double ox = (RANDOM.nextDouble() - 0.5) * 16;
      double oz = (RANDOM.nextDouble() - 0.5) * 16;
      int tx = (int) Math.floor(center.getX() + ox);
      int tz = (int) Math.floor(center.getZ() + oz);
      int ground = MoonfallStructures.findGround(world, tx, tz);
      if (ground != Integer.MIN_VALUE) {
        double dropY = Math.min(world.getMaxHeight() - 2, Math.max(center.getY(), ground) + 30);
        return new Location(world, tx + 0.5, dropY, tz + 0.5);
      }
    }
    return null;
  }

  // ------------------------------------------------------------------ changes

  /** The modifier changed: take the old one's effects off the world. */
  static void onChange(World world, MoonfallModifier old, MoonfallModifier next) {
    STARFALL_COUNT.clear();
    if (world == null || old == next) {
      return;
    }
    if (old == MoonfallModifier.SWIFT_MOBS || old == MoonfallModifier.TITAN_NIGHT) {
      for (Enemy monster : world.getEntitiesByClass(Enemy.class)) {
        strip(monster, next);
      }
    }
  }

  /** Takes the effects of every modifier except today's off a monster. */
  static void removeOld(Enemy monster) {
    strip(monster, current());
  }

  private static void strip(Enemy monster, MoonfallModifier keep) {
    if (keep != MoonfallModifier.SWIFT_MOBS) {
      removeModifier(monster, Attribute.MOVEMENT_SPEED, "moonfall_swift");
    }
    if (keep != MoonfallModifier.TITAN_NIGHT) {
      removeModifier(monster, Attribute.SCALE, "moonfall_titan_scale");
      removeModifier(monster, Attribute.MAX_HEALTH, "moonfall_titan_health");
    }
    if (keep != MoonfallModifier.GLOWING_MOBS && monster.isGlowing()) {
      monster.setGlowing(false);
    }
  }

  static void clear() {
    STARFALL_COUNT.clear();
  }
}

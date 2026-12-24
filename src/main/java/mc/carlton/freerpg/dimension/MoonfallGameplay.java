package mc.carlton.freerpg.dimension;

import java.util.HashMap;
import mc.carlton.freerpg.core.info.server.BlockProtection;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import mc.carlton.freerpg.FreeRPG;
import mc.carlton.freerpg.elites.AffixRegistry;
import mc.carlton.freerpg.elites.EliteConfig;
import mc.carlton.freerpg.elites.EliteData;
import mc.carlton.freerpg.elites.EliteManager;
import mc.carlton.freerpg.elites.EliteRoller;
import mc.carlton.freerpg.worldevents.WorldEvents;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Vector;

/**
 * The gameplay of Moonfall: extra elites and shard drops. Mobs that came
 * from a spawner give no drops and no XP, so Moonfall cannot be farmed with one.
 */
public final class MoonfallGameplay implements Listener {

  private static final Random RANDOM = new Random();
  private static final Map<UUID, Long> SENSE_COOLDOWN = new HashMap<>();
  private static final long SENSE_COOLDOWN_MS = 3_000L;

  private static NamespacedKey spawnerKey() {
    return new NamespacedKey(FreeRPG.getPlugin(FreeRPG.class), "moonfall_spawner_mob");
  }

  /** Extra elite chance for natural monsters; spawner mobs are tagged so they pay nothing. */
  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  void onSpawn(CreatureSpawnEvent e) {
    LivingEntity mob = e.getEntity();
    if (!MoonfallManager.isMoonfall(mob.getWorld())) {
      return;
    }
    if (e.getSpawnReason() == CreatureSpawnEvent.SpawnReason.SPAWNER
        || e.getSpawnReason() == CreatureSpawnEvent.SpawnReason.SPAWNER_EGG
        || e.getSpawnReason() == CreatureSpawnEvent.SpawnReason.TRIAL_SPAWNER) {
      mob.getPersistentDataContainer().set(spawnerKey(), PersistentDataType.BYTE, (byte) 1);
      return;
    }
    MoonfallEffects.onSpawn(mob, e.getSpawnReason());
    if (e.getSpawnReason() != CreatureSpawnEvent.SpawnReason.NATURAL || !(mob instanceof Monster)
        || EliteData.isElite(mob) || EliteData.isMinion(mob) || !EliteConfig.enabled()
        || EliteConfig.excludedTypes().contains(mob.getType())) {
      return;
    }
    if (!MoonfallSpawnRules.roll(MoonfallConfig.extraEliteChance(), RANDOM)
        || EliteManager.eliteCountInChunk(mob.getLocation().getChunk()) >= EliteConfig.chunkCap()) {
      return;
    }
    List<String> chosen = EliteRoller.pickAffixes(
        EliteRoller.rollAffixCount(EliteConfig.affixCountWeights(), RANDOM),
        AffixRegistry.idsFor(mob.getType()), RANDOM);
    if (!chosen.isEmpty()) {
      EliteManager.makeElite(mob, chosen);
    }
  }

  /** Shards for a player's kill. */
  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  void onKill(EntityDeathEvent e) {
    LivingEntity mob = e.getEntity();
    if (!(mob instanceof Monster) || !MoonfallManager.isMoonfall(mob.getWorld())) {
      return;
    }
    if (mob.getPersistentDataContainer().has(spawnerKey(), PersistentDataType.BYTE)
        || WorldEvents.isTwin(mob) || EliteData.isMinion(mob) || MoonfallBoss.isAddEntity(mob)) {
      e.getDrops().clear();
      e.setDroppedExp(0);
      return;
    }
    Player killer = mob.getKiller();
    if (killer == null) {
      return;
    }
    boolean elite = EliteData.isElite(mob);
    MoonfallEffects.onKill(mob);
    int shards = MoonfallSpawnRules.shardCount(elite, MoonfallConfig.shardChance(),
        MoonfallConfig.shardEliteChance(), RANDOM);
    if (shards > 0) {
      e.getDrops().add(MoonfallItems.shard(shards));
    }
  }

  /** Resin and quest progress come from natural blocks: blocks a player placed pay nothing. */
  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  void onBreak(BlockBreakEvent e) {
    if (e instanceof BlockProtection.CheckEvent) {
      return;
    }
    Block block = e.getBlock();
    if (!MoonfallManager.isMoonfall(block.getWorld())
        || e.getPlayer().getGameMode() == org.bukkit.GameMode.CREATIVE
        || new mc.carlton.freerpg.core.info.server.PlacedBlocksManager().isBlockTracked(block)) {
      return;
    }
    if (!e.isDropItems()) {
      return;
    }
    Material type = block.getType();
    boolean source = type == Material.RESIN_BLOCK || type == Material.RESIN_BRICKS
        || type == Material.AMETHYST_CLUSTER || type == Material.LARGE_AMETHYST_BUD
        || type == Material.BUDDING_AMETHYST;
    if (source && MoonfallSpawnRules.roll(MoonfallConfig.resinChance(), RANDOM)) {
      block.getWorld().dropItemNaturally(block.getLocation().add(0.5, 0.5, 0.5),
          MoonfallItems.resin(1));
    }
  }

  /** Right-clicking a Moonfall shard in the air resonates toward the nearest Moon Arena. */
  @EventHandler
  void onShardSense(PlayerInteractEvent e) {
    if (e.getAction() != Action.RIGHT_CLICK_AIR || e.getHand() != EquipmentSlot.HAND) {
      return;
    }
    Player player = e.getPlayer();
    if (!MoonfallManager.isMoonfall(player.getWorld())
        || !MoonfallItems.isShard(player.getInventory().getItemInMainHand())) {
      return;
    }
    long now = System.currentTimeMillis();
    if (now - SENSE_COOLDOWN.getOrDefault(player.getUniqueId(), 0L) < SENSE_COOLDOWN_MS) {
      return;
    }
    SENSE_COOLDOWN.put(player.getUniqueId(), now);
    Location playerLoc = player.getLocation();
    Location arena = MoonfallStructures.nearestArena(
        player.getWorld(), playerLoc.getBlockX(), playerLoc.getBlockZ());
    if (arena == null) {
      player.playSound(playerLoc, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, 0.7f);
      player.sendMessage("§9[Moonfall] §7Your shard is quiet. Explore further into Moonfall to discover a Moon Arena.");
      return;
    }
    double dx = arena.getX() - playerLoc.getX();
    double dz = arena.getZ() - playerLoc.getZ();
    double dist = Math.hypot(dx, dz);
    player.playSound(playerLoc, Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 1.0f, 1.1f);
    if (dist < 24.0) {
      player.sendMessage("§9[Moonfall] §dYour shard pulses brightly — a Moon Arena is right here!");
      player.getWorld().spawnParticle(Particle.END_ROD, playerLoc.clone().add(0, 1.2, 0), 18, 0.8, 0.6, 0.8, 0.04);
      return;
    }
    Vector step = new Vector(dx, 0, dz).normalize();
    Location start = player.getEyeLocation();
    for (int i = 1; i <= 14; i++) {
      Location pt = start.clone().add(step.clone().multiply(i * 0.9)).add(0, 0.1 * i, 0);
      player.getWorld().spawnParticle(i % 2 == 0 ? Particle.SOUL_FIRE_FLAME : Particle.END_ROD,
          pt, 2, 0.08, 0.08, 0.08, 0.01);
    }
    int approx = Math.max(10, ((int) Math.round(dist / 10.0)) * 10);
    String dir = MoonfallStructures.compassDirection(dx, dz);
    player.sendMessage("§9[Moonfall] §dYour shard hums toward the " + dir + " (~" + approx + " blocks away).");
  }

  static void forget(Player player) {
    SENSE_COOLDOWN.remove(player.getUniqueId());
  }

  static void clear() {
    SENSE_COOLDOWN.clear();
  }
}

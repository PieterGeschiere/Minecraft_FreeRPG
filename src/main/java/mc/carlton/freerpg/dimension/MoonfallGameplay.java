package mc.carlton.freerpg.dimension;

import java.util.List;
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
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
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

/**
 * The gameplay of Moonfall: extra elites and shard drops. Mobs that came
 * from a spawner give no drops and no XP, so Moonfall cannot be farmed with one.
 */
public final class MoonfallGameplay implements Listener {

  private static final Random RANDOM = new Random();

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
    Player killer = mob.getKiller();
    if (killer == null || !(mob instanceof Monster) || !MoonfallManager.isMoonfall(mob.getWorld())
        || mob.getPersistentDataContainer().has(spawnerKey(), PersistentDataType.BYTE)
        || WorldEvents.isTwin(mob) || EliteData.isMinion(mob)) {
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
}

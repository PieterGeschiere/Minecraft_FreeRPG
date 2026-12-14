package mc.carlton.freerpg.dimension;

import java.util.Random;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.CreatureSpawnEvent;

/**
 * Spawns monsters around active players in Moonfall, because the datapack biomes carry no spawns.
 * The mobs are spawned with the NATURAL reason, so the elite system treats them like any other
 * natural spawn. Idle players get nothing (see {@link MoonfallActivity}).
 */
final class MoonfallSpawner {

  private static final Random RANDOM = new Random();
  private static final int ATTEMPTS = 4;

  private MoonfallSpawner() {
  }

  /** Tries to spawn one monster near the player; returns whether one was spawned. */
  static boolean spawnNear(Player player) {
    World world = player.getWorld();
    int nearby = 0;
    for (Entity entity : player.getNearbyEntities(48, 48, 48)) {
      if (entity instanceof Monster) {
        nearby++;
      }
    }
    if (!MoonfallSpawnRules.maySpawn(nearby,
        (int) Math.round(MoonfallConfig.mobCapPerPlayer() * MoonfallEffects.spawnMultiplier()))) {
      return false;
    }
    String name = MoonfallSpawnRules.pickType(MoonfallConfig.mobWeights(), RANDOM);
    EntityType type = null;
    if (name != null) {
      try {
        type = EntityType.valueOf(name);
      } catch (IllegalArgumentException ignored) {
        // an unknown name in the config: nothing spawns
      }
    }
    if (type == null) {
      return false;
    }
    Location base = player.getLocation();
    for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
      double[] offset = MoonfallSpawnRules.offset(RANDOM);
      int x = (int) Math.floor(base.getX() + offset[0]);
      int z = (int) Math.floor(base.getZ() + offset[1]);
      if (!world.isChunkLoaded(x >> 4, z >> 4)) {
        continue;
      }
      Location spot = findSpot(world, x, z, base.getBlockY());
      if (spot != null && spot.distanceSquared(base)
          >= MoonfallSpawnRules.MIN_DISTANCE * MoonfallSpawnRules.MIN_DISTANCE / 2) {
        Class<?> entityClass = type.getEntityClass();
        if (entityClass == null || !LivingEntity.class.isAssignableFrom(entityClass)) {
          return false;
        }
        return world.spawn(spot, entityClass.asSubclass(LivingEntity.class),
            CreatureSpawnEvent.SpawnReason.NATURAL, true, null) != null;
      }
    }
    return false;
  }

  /** The first spot with solid ground and two free blocks above, searching down from above the player. */
  private static Location findSpot(World world, int x, int z, int playerY) {
    int top = Math.min(world.getMaxHeight() - 3, playerY + 14);
    int bottom = Math.max(world.getMinHeight() + 1, playerY - 26);
    for (int y = top; y >= bottom; y--) {
      Block ground = world.getBlockAt(x, y, z);
      if (ground.getType().isSolid() && !ground.isLiquid()
          && world.getBlockAt(x, y + 1, z).isPassable()
          && world.getBlockAt(x, y + 2, z).isPassable()
          && !world.getBlockAt(x, y + 1, z).isLiquid()
          // like vanilla monsters: never where a torch or lamp lights the spot, so lit bases stay safe
          && world.getBlockAt(x, y + 1, z).getLightFromBlocks() == 0) {
        return new Location(world, x + 0.5, y + 1, z + 0.5);
      }
    }
    return null;
  }
}

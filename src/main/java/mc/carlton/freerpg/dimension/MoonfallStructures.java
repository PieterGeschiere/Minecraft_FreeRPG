package mc.carlton.freerpg.dimension;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;
import mc.carlton.freerpg.FreeRPG;
import mc.carlton.freerpg.elites.AffixRegistry;
import mc.carlton.freerpg.elites.EliteConfig;
import mc.carlton.freerpg.elites.EliteData;
import mc.carlton.freerpg.elites.EliteManager;
import mc.carlton.freerpg.elites.EliteRoller;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Chest;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.persistence.PersistentDataType;

/**
 * Places the Moonfall structures when a new chunk is created, keeps track of the blocks that have a
 * mechanic, and carries those mechanics out: the Shard Lock Vault opens for shards and the Chain Tower keeps its elites.
 * The structures come from code ({@link StructureBlueprints}), not from structure files.
 */
public final class MoonfallStructures implements Listener {

  /** A block with a mechanic. */
  record Spot(StructureType type, boolean opened) {
  }

  private static final Map<Long, Spot> SPOTS = new HashMap<>();
  private static final Set<String> BAD_DATA = new HashSet<>();
  private static final Map<Long, Long> TOWER_SPAWNED = new HashMap<>();
  private static final Random RANDOM = new Random();
  private static Plugin plugin;
  private static boolean dirty;

  // ------------------------------------------------------------------ keys and saving

  static long key(int x, int y, int z) {
    return ((long) x & 0x3FFFFFFL) << 38 | ((long) z & 0x3FFFFFFL) << 12 | ((long) y & 0xFFFL);
  }

  private static int unpackX(long key) {
    return (int) (key >> 38) << 6 >> 6;
  }

  private static int unpackZ(long key) {
    return (int) ((key >> 12) & 0x3FFFFFFL) << 6 >> 6;
  }

  private static int unpackY(long key) {
    return (int) (key & 0xFFFL) << 20 >> 20;
  }

  static void load(Plugin owner) {
    plugin = owner;
    SPOTS.clear();
    File file = new File(owner.getDataFolder(), "moonfall-structures.yml");
    if (!file.exists()) {
      return;
    }
    for (String line : YamlConfiguration.loadConfiguration(file).getStringList("spots")) {
      String[] parts = line.split(";");
      if (parts.length != 5) {
        continue;
      }
      try {
        StructureType.parse(parts[0]).ifPresent(type -> SPOTS.put(
            key(Integer.parseInt(parts[1]), Integer.parseInt(parts[2]), Integer.parseInt(parts[3])),
            new Spot(type, parts[4].equals("1"))));
      } catch (NumberFormatException ignored) {
        // a bad line is skipped
      }
    }
  }

  static void save() {
    if (plugin == null || !dirty) {
      return;
    }
    List<String> lines = new ArrayList<>();
    for (Map.Entry<Long, Spot> entry : SPOTS.entrySet()) {
      long k = entry.getKey();
      lines.add(entry.getValue().type().name() + ";" + unpackX(k) + ";" + unpackY(k) + ";"
          + unpackZ(k) + ";" + (entry.getValue().opened() ? "1" : "0"));
    }
    YamlConfiguration yaml = new YamlConfiguration();
    yaml.set("spots", lines);
    try {
      yaml.save(new File(plugin.getDataFolder(), "moonfall-structures.yml"));
      dirty = false;
    } catch (IOException e) {
      plugin.getLogger().log(Level.WARNING, "Moonfall: could not save the structures", e);
    }
  }

  static void shutdown() {
    save();
  }

  // ------------------------------------------------------------------ placing

  @EventHandler
  void onChunk(ChunkLoadEvent e) {
    World world = e.getWorld();
    if (!e.isNewChunk() || !MoonfallManager.isMoonfall(world) || !MoonfallConfig.structuresEnabled()) {
      return;
    }
    int cx = e.getChunk().getX();
    int cz = e.getChunk().getZ();
    int exclusion = MoonfallConfig.structureLandingExclusion();
    if (Math.abs(cx - (MoonfallConfig.landingX() >> 4)) <= exclusion
        && Math.abs(cz - (MoonfallConfig.landingZ() >> 4)) <= exclusion) {
      return;
    }
    // the same chunk always rolls the same way, whatever the order the chunks are made in
    Random random = new Random(world.getSeed() ^ (cx * 341873128712L) ^ (cz * 132897987541L));
    if (random.nextDouble() >= MoonfallConfig.structureChance()) {
      return;
    }
    Bukkit.getScheduler().runTask(plugin, () -> {
      if (!world.isChunkLoaded(cx, cz)) {
        return;
      }
      int x = cx * 16 + 8;
      int z = cz * 16 + 8;
      int ground = findGround(world, x, z);
      if (ground == Integer.MIN_VALUE) {
        return;
      }
      String biome = world.getBlockAt(x, ground, z).getBiome().getKey().toString();
      StructureType.pick(biome, random).ifPresent(type -> place(world, type, x, z, random, false));
    });
  }

  /** The y of the top solid block of the column, or MIN_VALUE when it is only void. */
  static int findGround(World world, int x, int z) {
    int y = world.getHighestBlockYAt(x, z);
    for (; y >= world.getMinHeight(); y--) {
      Block block = world.getBlockAt(x, y, z);
      if (block.getType().isSolid() && !block.isLiquid() && !Tag_isLeaves(block.getType())) {
        return y;
      }
    }
    return Integer.MIN_VALUE;
  }

  private static boolean Tag_isLeaves(Material material) {
    return material.name().endsWith("_LEAVES");
  }

  /**
   * Places a structure with its centre at (x, z). {@code force} (an admin) skips the depth check of
   * underground structures. Returns whether it was placed.
   */
  static boolean place(World world, StructureType type, int x, int z, Random random, boolean force) {
    return build(world, type, x, z, random, force, true) != null;
  }

  /** Where a structure ended up: the ground level it was built on and what was built. */
  record Placed(int base, Blueprint blueprint) {
  }

  /** The structure file that replaces the generated version, or null when there is none. */
  private static File customFile(StructureType type) {
    if (plugin == null || !MoonfallConfig.structureFiles()) {
      return null;
    }
    File file = new File(plugin.getDataFolder(), "moonfall-structures/" + type.id() + ".nbt");
    return file.isFile() ? file : null;
  }

  static Placed build(World world, StructureType type, int x, int z, Random random, boolean force,
      boolean useFile) {
    int ground = findGround(world, x, z);
    if (ground == Integer.MIN_VALUE || type.mode() == StructureType.Mode.NONE) {
      return null;
    }
    Blueprint blueprint = type.build(random);
    int base = ground;
    if (type.mode() == StructureType.Mode.AIR) {
      base = Math.min(ground + 10, world.getMaxHeight() - blueprint.maxY() - 3);
    }
    if (type.mode() == StructureType.Mode.UNDERGROUND && !force) {
      int solid = 0;
      for (int d = 1; d <= type.minDepth(); d++) {
        if (world.getBlockAt(x, ground - d, z).getType().isSolid()) {
          solid++;
        }
      }
      if (solid < type.minDepth() * 0.8) {
        return null; // the island is too thin for a dungeon
      }
    }
    int top = base + 1 + blueprint.maxY();
    int bottom = base + 1 + blueprint.minY();
    if (top >= world.getMaxHeight() || bottom <= world.getMinHeight()) {
      return null;
    }
    File file = useFile ? customFile(type) : null;
    if (file != null && placeFromFile(world, type, file, x, z, base)) {
      return new Placed(base, blueprint);
    }
    int radius = blueprint.radius();
    if (type.mode() != StructureType.Mode.UNDERGROUND) {
      for (int dx = -radius; dx <= radius; dx++) {
        for (int dz = -radius; dz <= radius; dz++) {
          for (int dy = 0; dy <= blueprint.maxY(); dy++) {
            world.getBlockAt(x + dx, base + 1 + dy, z + dz).setType(Material.AIR, false);
          }
        }
      }
    }
    for (Blueprint.Cell cell : blueprint.cells()) {
      Block block = world.getBlockAt(x + cell.x(), base + 1 + cell.y(), z + cell.z());
      if (cell.props() == null) {
        block.setType(cell.material(), false);
      } else {
        try {
          block.setBlockData(Bukkit.createBlockData(cell.blockData()), false);
        } catch (IllegalArgumentException e) {
          if (BAD_DATA.add(cell.blockData())) {
            plugin.getLogger().warning("Moonfall: unknown block data in a structure: " + cell.blockData());
          }
          block.setType(cell.material(), false); // a property the game does not know: plain block
        }
      }
      if (type.mode() == StructureType.Mode.GROUND && cell.y() == -1) {
        for (int d = 1; d <= 8; d++) { // a foundation, so nothing hangs in the air
          Block below = block.getRelative(0, -d, 0);
          if (below.getType().isSolid()) {
            break;
          }
          below.setType(Material.DEEPSLATE, false);
        }
      }
    }
    connectBlocks(world, x, base, z, blueprint);
    for (Blueprint.Marker marker : blueprint.markers()) {
      Block block = world.getBlockAt(x + marker.x(), base + 1 + marker.y(), z + marker.z());
      switch (marker.kind()) {
        case SPAWNER -> {
          if (block.getState() instanceof org.bukkit.block.CreatureSpawner spawner) {
            spawner.setSpawnedType(EntityType.SKELETON); // its mobs give no rewards (see MoonfallGameplay)
            spawner.update();
          }
        }
        case CHEST_COMMON, CHEST_RARE -> fillChest(block, marker.kind() == Blueprint.MarkerKind.CHEST_RARE);
        case ELITE -> spawnElite(world, block.getLocation().add(0.5, 0, 0.5), false);
        case MECHANIC -> {
          SPOTS.put(key(block.getX(), block.getY(), block.getZ()), new Spot(type, false));
          dirty = true;
        }
      }
    }
    return new Placed(base, blueprint);
  }

  /**
   * Places a hand-built structure file centred on (x, z). The lowest layer of the file sits at the
   * same height as the lowest layer of the generated version (see {@link StructureType#originMinY}).
   * Chests in it get loot, the Shard Lock Vault takes its first chest, and a Chain Tower makes elites
   * at its middle. Returns false (and the generated version is used) when the file cannot be used.
   */
  private static boolean placeFromFile(World world, StructureType type, File file, int x, int z,
      int base) {
    try {
      org.bukkit.structure.Structure structure = Bukkit.getStructureManager().loadStructure(file);
      org.bukkit.util.BlockVector size = structure.getSize();
      int widest = MoonfallConfig.structureFileMaxSize();
      int originY = base + 1 + type.originMinY();
      if (size.getBlockX() > widest || size.getBlockZ() > widest || size.getBlockY() > 100
          || originY + size.getBlockY() >= world.getMaxHeight() || originY <= world.getMinHeight()) {
        plugin.getLogger().warning("Moonfall: structure file " + file.getName()
            + " does not fit (size " + size.getBlockX() + "x" + size.getBlockY() + "x"
            + size.getBlockZ() + "); the generated structure is used.");
        return false;
      }
      Location origin = new Location(world, x - size.getBlockX() / 2, originY, z - size.getBlockZ() / 2);
      structure.place(origin, false, org.bukkit.block.structure.StructureRotation.NONE,
          org.bukkit.block.structure.Mirror.NONE, 0, 1.0f, RANDOM);
      boolean vaultTaken = false;
      for (int dx = 0; dx < size.getBlockX(); dx++) {
        for (int dy = 0; dy < size.getBlockY(); dy++) {
          for (int dz = 0; dz < size.getBlockZ(); dz++) {
            Block block = world.getBlockAt(origin.getBlockX() + dx, originY + dy, origin.getBlockZ() + dz);
            if (block.getType() != Material.CHEST) {
              continue;
            }
            if (type == StructureType.SHARD_LOCK_VAULT && !vaultTaken) {
              vaultTaken = true; // the first chest is the locked one
              SPOTS.put(key(block.getX(), block.getY(), block.getZ()), new Spot(type, false));
              dirty = true;
            } else {
              fillChest(block, type.rareChests());
            }
          }
        }
      }
      if (type == StructureType.CHAIN_TOWER) {
        SPOTS.put(key(x, base + 1, z), new Spot(type, false));
        dirty = true;
      }
      return true;
    } catch (IOException | RuntimeException e) {
      plugin.getLogger().log(Level.WARNING, "Moonfall: could not place structure file "
          + file.getName() + "; the generated structure is used.", e);
      return false;
    }
  }

  /**
   * Builds the generated version at (x, z) and saves it as a structure file, so it can be edited in
   * creative mode with structure blocks. Returns the file, or null when it could not be built there.
   */
  static File export(World world, StructureType type, int x, int z) throws IOException {
    Placed placed = build(world, type, x, z, new Random(0), true, false);
    if (placed == null) {
      return null;
    }
    Blueprint blueprint = placed.blueprint();
    int radius = blueprint.radius();
    int bottom = placed.base() + 1 + blueprint.minY();
    org.bukkit.structure.Structure structure = Bukkit.getStructureManager().createStructure();
    structure.fill(new Location(world, x - radius, bottom, z - radius), new org.bukkit.util.BlockVector(
        2 * radius + 1, blueprint.maxY() - blueprint.minY() + 1, 2 * radius + 1), false);
    File file = new File(plugin.getDataFolder(), "moonfall-structures/" + type.id() + ".nbt");
    File folder = file.getParentFile();
    if (!folder.isDirectory() && !folder.mkdirs()) {
      throw new IOException("could not create " + folder);
    }
    Bukkit.getStructureManager().saveStructure(file, structure);
    return file;
  }

  /** Fences, walls, bars and panes are placed without updates: join them to what is next to them. */
  private static void connectBlocks(World world, int x, int base, int z, Blueprint blueprint) {
    org.bukkit.block.BlockFace[] sides = {org.bukkit.block.BlockFace.NORTH, org.bukkit.block.BlockFace.EAST,
        org.bukkit.block.BlockFace.SOUTH, org.bukkit.block.BlockFace.WEST};
    for (Blueprint.Cell cell : blueprint.cells()) {
      String name = cell.material().name();
      boolean fence = name.endsWith("_FENCE");
      boolean wall = name.endsWith("_WALL");
      boolean pane = name.endsWith("_PANE") || name.equals("IRON_BARS");
      if (!fence && !wall && !pane) {
        continue;
      }
      Block block = world.getBlockAt(x + cell.x(), base + 1 + cell.y(), z + cell.z());
      if (block.getType() != cell.material()) {
        continue; // replaced by a later block
      }
      org.bukkit.block.data.BlockData data = block.getBlockData();
      if (data instanceof org.bukkit.block.data.MultipleFacing facing) {
        for (org.bukkit.block.BlockFace side : sides) {
          if (facing.getAllowedFaces().contains(side)) {
            facing.setFace(side, joins(block.getRelative(side), name));
          }
        }
        block.setBlockData(facing, false);
      } else if (data instanceof org.bukkit.block.data.type.Wall post) {
        for (org.bukkit.block.BlockFace side : sides) {
          post.setHeight(side, joins(block.getRelative(side), name)
              ? org.bukkit.block.data.type.Wall.Height.LOW : org.bukkit.block.data.type.Wall.Height.NONE);
        }
        post.setUp(true);
        block.setBlockData(post, false);
      }
    }
  }

  private static boolean joins(Block other, String name) {
    Material material = other.getType();
    String o = material.name();
    boolean solid = material.isSolid() && material.isOccluding();
    if (name.endsWith("_FENCE")) {
      return o.endsWith("_FENCE") || solid;
    }
    if (name.endsWith("_WALL")) {
      return o.endsWith("_WALL") || solid;
    }
    return o.endsWith("_PANE") || o.equals("IRON_BARS") || o.endsWith("_WALL") || solid;
  }

  /** A Starfall crater at a spot on the ground (called while the Starfall modifier runs). */
  static void placeCrater(World world, int x, int z) {
    place(world, StructureType.STARFALL_CRATER, x, z, RANDOM, true);
  }

  // ------------------------------------------------------------------ chests and loot

  private static void fillChest(Block block, boolean rare) {
    if (block.getType() != Material.CHEST || !(block.getState() instanceof Chest chest)) {
      return;
    }
    Inventory inventory = chest.getBlockInventory();
    inventory.clear();
    List<Integer> slots = new ArrayList<>();
    for (int i = 0; i < inventory.getSize(); i++) {
      slots.add(i);
    }
    java.util.Collections.shuffle(slots, RANDOM);
    int next = 0;
    for (MoonfallLoot.Drop drop : MoonfallLoot.roll(rare, RANDOM)) {
      ItemStack stack = stack(drop);
      if (stack != null && next < slots.size()) {
        inventory.setItem(slots.get(next++), stack);
      }
    }
  }

  private static ItemStack stack(MoonfallLoot.Drop drop) {
    return switch (drop.key()) {
      case "shard" -> MoonfallItems.shard(drop.amount());
      case "resin" -> MoonfallItems.resin(drop.amount());
      default -> {
        Material material = Material.matchMaterial(drop.key());
        yield material == null ? null : new ItemStack(material, Math.max(1, drop.amount()));
      }
    };
  }

  private static void give(Player player, List<MoonfallLoot.Drop> drops) {
    for (MoonfallLoot.Drop drop : drops) {
      ItemStack stack = stack(drop);
      if (stack == null) {
        continue;
      }
      for (ItemStack left : player.getInventory().addItem(stack).values()) {
        player.getWorld().dropItemNaturally(player.getLocation(), left);
      }
    }
  }

  // ------------------------------------------------------------------ elites

  private static NamespacedKey noRewardKey() {
    return new NamespacedKey(FreeRPG.getPlugin(FreeRPG.class), "moonfall_spawner_mob");
  }

  /** Spawns an elite monster that stays where it is. {@code noReward} mobs give no drops or quests. */
  static LivingEntity spawnElite(World world, Location at, boolean noReward) {
    String name = MoonfallSpawnRules.pickType(MoonfallConfig.mobWeights(), RANDOM);
    EntityType type = EntityType.ZOMBIE;
    if (name != null) {
      try {
        type = EntityType.valueOf(name);
      } catch (IllegalArgumentException ignored) {
        // keep the zombie
      }
    }
    Class<? extends Entity> cls = type.getEntityClass();
    if (cls == null || !LivingEntity.class.isAssignableFrom(cls)) {
      return null;
    }
    LivingEntity mob = world.spawn(at, cls.asSubclass(LivingEntity.class),
        CreatureSpawnEvent.SpawnReason.CUSTOM, true, null);
    mob.setPersistent(true);
    mob.setRemoveWhenFarAway(false);
    if (noReward) {
      mob.getPersistentDataContainer().set(noRewardKey(), PersistentDataType.BYTE, (byte) 1);
    }
    if (EliteConfig.enabled() && !EliteData.isElite(mob)) {
      List<String> affixes = EliteRoller.pickAffixes(2, AffixRegistry.idsFor(mob.getType()), RANDOM);
      if (!affixes.isEmpty()) {
        EliteManager.makeElite(mob, affixes);
      }
    }
    return mob;
  }

  // ------------------------------------------------------------------ interaction

  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  void onInteract(PlayerInteractEvent e) {
    Block block = e.getClickedBlock();
    if (e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getHand() != EquipmentSlot.HAND
        || block == null || !MoonfallManager.isMoonfall(block.getWorld())) {
      return;
    }
    long k = key(block.getX(), block.getY(), block.getZ());
    Spot spot = SPOTS.get(k);
    if (spot == null) {
      return;
    }
    Player player = e.getPlayer();
    switch (spot.type()) {
      case SHARD_LOCK_VAULT -> {
        e.setUseInteractedBlock(Event.Result.DENY);
        openVault(player, k, spot);
      }
      default -> {
      }
    }
  }

  // ------------------------------------------------------------------ Shard Lock Vault

  private static void openVault(Player player, long k, Spot spot) {
    if (spot.opened()) {
      player.sendMessage("§9[Moonfall] §fThe vault is empty.");
      return;
    }
    int cost = MoonfallConfig.vaultShards();
    Material shard = MoonfallItems.shardMaterial();
    if (!MoonfallItems.take(player, shard, cost)) {
      player.sendMessage("§9[Moonfall] §fThe lock wants " + cost + " "
          + shard.name().toLowerCase(Locale.ROOT).replace('_', ' ') + "s.");
      return;
    }
    SPOTS.put(k, new Spot(spot.type(), true)); // opened once per vault
    dirty = true;
    give(player, MoonfallLoot.roll(true, RANDOM));
    player.giveExp(MoonfallConfig.vaultExp());
    player.playSound(player.getLocation(), Sound.BLOCK_VAULT_OPEN_SHUTTER, 1f, 1f);
    player.sendMessage("§9[Moonfall] §fThe vault opens.");
  }

  // ------------------------------------------------------------------ Chain Tower

  /** Every minute: a tower with no elites left makes one, when a player is near and it has waited. */
  static void tickTowers() {
    World world = MoonfallManager.world();
    if (world == null) {
      return;
    }
    long now = System.currentTimeMillis();
    long wait = MoonfallConfig.towerRespawnMinutes() * 60_000L;
    for (Map.Entry<Long, Spot> entry : SPOTS.entrySet()) {
      if (entry.getValue().type() != StructureType.CHAIN_TOWER) {
        continue;
      }
      long k = entry.getKey();
      Location spot = new Location(world, unpackX(k) + 0.5, unpackY(k), unpackZ(k) + 0.5);
      if (!world.isChunkLoaded(spot.getBlockX() >> 4, spot.getBlockZ() >> 4)
          || now - TOWER_SPAWNED.getOrDefault(k, 0L) < wait) {
        continue;
      }
      boolean playerNear = false;
      for (Player player : world.getPlayers()) {
        if (player.getLocation().distanceSquared(spot) <= 48 * 48) {
          playerNear = true;
          break;
        }
      }
      int elites = 0;
      for (Entity entity : world.getNearbyEntities(spot, 12, 20, 12)) {
        if (entity instanceof LivingEntity living && EliteData.isElite(living)) {
          elites++;
        }
      }
      if (playerNear && elites < 2) {
        TOWER_SPAWNED.put(k, now);
        spawnElite(world, spot, false);
      }
    }
  }

  /** Structures per type, for the admin list. */
  static Map<StructureType, Integer> counts() {
    Map<StructureType, Integer> counts = new java.util.EnumMap<>(StructureType.class);
    for (Spot spot : SPOTS.values()) {
      counts.merge(spot.type(), 1, Integer::sum);
    }
    return counts;
  }
}

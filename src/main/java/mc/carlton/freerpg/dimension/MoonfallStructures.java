package mc.carlton.freerpg.dimension;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.plugin.Plugin;

/**
 * Places the Moonfall boss arena ({@link StructureType#MOON_ARENA}) when a new chunk is created
 * and tracks where arenas have been built. Structures come from code ({@link StructureBlueprints}),
 * or from an optional hand-built structure file in {@code plugins/FreeRPG/moonfall-structures/}.
 */
public final class MoonfallStructures implements Listener {

  /** Minimum horizontal distance (in blocks) between two generated boss arenas. */
  static final int MIN_ARENA_SPACING = 96;

  /** A recorded structure location. */
  record Spot(StructureType type) {
  }

  private static final Map<Long, Spot> SPOTS = new HashMap<>();
  private static final Set<String> BAD_DATA = new HashSet<>();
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
    PENDING.clear();
    File file = new File(owner.getDataFolder(), "moonfall-structures.yml");
    if (!file.exists()) {
      return;
    }
    for (String line : YamlConfiguration.loadConfiguration(file).getStringList("spots")) {
      String[] parts = line.split(";");
      if (parts.length < 4) {
        continue;
      }
      try {
        StructureType.parse(parts[0]).ifPresent(type -> SPOTS.put(
            key(Integer.parseInt(parts[1]), Integer.parseInt(parts[2]), Integer.parseInt(parts[3])),
            new Spot(type)));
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
          + unpackZ(k));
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
    PENDING.clear();
    pendingScheduled = false;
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
    // An arena is wider than one chunk. It waits until every chunk it covers is loaded, so placing
    // it never generates chunks on the main thread (see onAnyChunk and processPending).
    if (PENDING.size() >= MAX_PENDING) {
      Long oldest = PENDING.keySet().iterator().next();
      PENDING.remove(oldest);
    }
    PENDING.put(chunkKey(cx, cz), new Candidate(world.getUID(), cx, cz, random));
    schedulePending();
  }

  /** A chunk that rolled an arena, waiting until the area around it is loaded. */
  private record Candidate(java.util.UUID world, int cx, int cz, Random random) {
  }

  /** At most this many arenas wait at once (the oldest is forgotten first). */
  private static final int MAX_PENDING = 256;

  /**
   * A chunk where players spent more than this many ticks (two minutes) is never built over: an
   * arena only goes into land that is new to everybody.
   */
  static final long MAX_INHABITED_TICKS = 2400L;

  private static final Map<Long, Candidate> PENDING = new java.util.LinkedHashMap<>();
  private static boolean pendingScheduled;

  private static long chunkKey(int cx, int cz) {
    return ((long) cx << 32) | (cz & 0xFFFFFFFFL);
  }

  /** How far (in blocks) an arena can reach from its centre, generated or from a file. */
  static int footprintHalf() {
    return Math.max(StructureBlueprints.MAX_RADIUS, MoonfallConfig.structureFileMaxSize() / 2 + 1);
  }

  /** Any chunk that loads in Moonfall may complete the area of a waiting arena. */
  @EventHandler
  void onAnyChunk(ChunkLoadEvent e) {
    if (!PENDING.isEmpty() && MoonfallManager.isMoonfall(e.getWorld())) {
      schedulePending();
    }
  }

  private static void schedulePending() {
    if (pendingScheduled || plugin == null) {
      return;
    }
    pendingScheduled = true;
    Bukkit.getScheduler().runTask(plugin, MoonfallStructures::processPending);
  }

  private static void processPending() {
    pendingScheduled = false;
    World world = MoonfallManager.world();
    if (world == null || !MoonfallConfig.structuresEnabled()) {
      PENDING.clear();
      return;
    }
    int half = footprintHalf();
    for (Candidate candidate : new ArrayList<>(PENDING.values())) {
      if (!candidate.world().equals(world.getUID())) {
        PENDING.remove(chunkKey(candidate.cx(), candidate.cz()));
        continue;
      }
      int x = candidate.cx() * 16 + 8;
      int z = candidate.cz() * 16 + 8;
      if (!areaLoaded(world, x, z, half)) {
        continue; // keeps waiting
      }
      PENDING.remove(chunkKey(candidate.cx(), candidate.cz()));
      if (isNearExistingSpot(x, z, MIN_ARENA_SPACING) || !areaUntouched(world, x, z, half)) {
        continue;
      }
      int ground = findGround(world, x, z);
      if (ground == Integer.MIN_VALUE || areaHasPlacedBlocks(world, x, z, half, ground)) {
        continue;
      }
      String biome = world.getBlockAt(x, ground, z).getBiome().getKey().toString();
      Random random = candidate.random();
      StructureType.pick(biome, random).ifPresent(type -> place(world, type, x, z, random));
    }
  }

  private static boolean areaLoaded(World world, int x, int z, int half) {
    for (int cx = (x - half) >> 4; cx <= (x + half) >> 4; cx++) {
      for (int cz = (z - half) >> 4; cz <= (z + half) >> 4; cz++) {
        if (!world.isChunkLoaded(cx, cz)) {
          return false;
        }
      }
    }
    return true;
  }

  /** No chunk of the area was visited for long (all of them are loaded, see areaLoaded). */
  private static boolean areaUntouched(World world, int x, int z, int half) {
    for (int cx = (x - half) >> 4; cx <= (x + half) >> 4; cx++) {
      for (int cz = (z - half) >> 4; cz <= (z + half) >> 4; cz++) {
        if (world.getChunkAt(cx, cz).getInhabitedTime() > MAX_INHABITED_TICKS) {
          return false;
        }
      }
    }
    return true;
  }

  /** Whether a player placed any block in the area (FreeRPG's placed-block and Building trackers). */
  private static boolean areaHasPlacedBlocks(World world, int x, int z, int half, int ground) {
    mc.carlton.freerpg.core.info.server.PlacedBlocksManager placed =
        new mc.carlton.freerpg.core.info.server.PlacedBlocksManager();
    mc.carlton.freerpg.skills.building.BuildingBlockTracker building =
        mc.carlton.freerpg.skills.building.BuildingBlockTracker.instance();
    int bottom = Math.max(world.getMinHeight(), ground - 16);
    int top = Math.min(world.getMaxHeight() - 1, ground + 48);
    for (int bx = x - half; bx <= x + half; bx++) {
      for (int bz = z - half; bz <= z + half; bz++) {
        for (int by = bottom; by <= top; by++) {
          if ((building != null && building.ownerOf(world.getUID(), bx, by, bz) != null)
              || placed.isLocationTracked(new Location(world, bx, by, bz))) {
            return true;
          }
        }
      }
    }
    return false;
  }

  private static boolean isNearExistingSpot(int x, int z, int minDistance) {
    long limitSq = (long) minDistance * minDistance;
    for (long k : SPOTS.keySet()) {
      long dx = unpackX(k) - (long) x;
      long dz = unpackZ(k) - (long) z;
      if (dx * dx + dz * dz < limitSq) {
        return true;
      }
    }
    return false;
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

  /** Places a structure with its centre at (x, z). Returns whether it was placed. */
  static boolean place(World world, StructureType type, int x, int z, Random random) {
    return build(world, type, x, z, random, true, true) != null;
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

  static Placed build(World world, StructureType type, int x, int z, Random random,
      boolean useFile, boolean registerSpot) {
    int ground = findGround(world, x, z);
    if (ground == Integer.MIN_VALUE) {
      return null;
    }
    Blueprint blueprint = type.build(random);
    int base = ground;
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
    // Clear a circular area above the floor so the round arena blends naturally into terrain
    for (int dx = -radius; dx <= radius; dx++) {
      for (int dz = -radius; dz <= radius; dz++) {
        if (Math.hypot(dx, dz) > radius + 0.6) {
          continue;
        }
        for (int dy = 0; dy <= blueprint.maxY(); dy++) {
          world.getBlockAt(x + dx, base + 1 + dy, z + dz).setType(Material.AIR, false);
        }
      }
    }
    // Track the lowest solid block in each (x, z) column so foundations extend below the sub-floor
    Map<Long, Integer> lowestFloor = new HashMap<>();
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
          block.setType(cell.material(), false);
        }
      }
      if (cell.y() <= 0 && cell.material().isSolid()) {
        long col = ((long) cell.x() << 32) | (cell.z() & 0xFFFFFFFFL);
        lowestFloor.merge(col, cell.y(), Math::min);
      }
    }
    // Extend solid deepslate foundations beneath the lowest layer of each column
    for (Map.Entry<Long, Integer> entry : lowestFloor.entrySet()) {
      int cx = (int) (entry.getKey() >> 32);
      int cz = (int) (long) entry.getKey();
      int startY = base + 1 + entry.getValue();
      for (int d = 1; d <= 12; d++) {
        int y = startY - d;
        if (y <= world.getMinHeight()) {
          break;
        }
        Block below = world.getBlockAt(x + cx, y, z + cz);
        if (below.getType().isSolid() && !Tag_isLeaves(below.getType())) {
          break;
        }
        below.setType(d <= 2 ? Material.BLACKSTONE : Material.DEEPSLATE, false);
      }
    }
    connectBlocks(world, x, base, z, blueprint);
    if (registerSpot) {
      for (Blueprint.Marker marker : blueprint.markers()) {
        if (marker.kind() == Blueprint.MarkerKind.MECHANIC) {
          Block block = world.getBlockAt(x + marker.x(), base + 1 + marker.y(), z + marker.z());
          SPOTS.put(key(block.getX(), block.getY(), block.getZ()), new Spot(type));
          dirty = true;
        }
      }
    }
    return new Placed(base, blueprint);
  }

  /**
   * Places a hand-built structure file centred on (x, z). The lowest layer of the file sits at the
   * same height as the lowest layer of the generated version (see {@link StructureType#originMinY}).
   * Returns false (and the generated version is used) when the file cannot be used.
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
      String altarName = MoonfallConfig.bossAltarBlock();
      boolean foundAltar = false;
      for (int dx = 0; dx < size.getBlockX() && !foundAltar; dx++) {
        for (int dy = 0; dy < size.getBlockY() && !foundAltar; dy++) {
          for (int dz = 0; dz < size.getBlockZ(); dz++) {
            Block b = world.getBlockAt(origin.getBlockX() + dx, originY + dy, origin.getBlockZ() + dz);
            if (b.getType().name().equalsIgnoreCase(altarName)) {
              SPOTS.put(key(b.getX(), b.getY(), b.getZ()), new Spot(type));
              foundAltar = true;
              break;
            }
          }
        }
      }
      if (!foundAltar) {
        SPOTS.put(key(x, base + 2, z), new Spot(type));
      }
      dirty = true;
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
    Placed placed = build(world, type, x, z, new Random(0), false, false);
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

  /** True only when this exact block is a registered Moon Arena altar. */
  static boolean isArenaAltar(Block block) {
    if (block == null) {
      return false;
    }
    Spot spot = SPOTS.get(key(block.getX(), block.getY(), block.getZ()));
    return spot != null && spot.type() == StructureType.MOON_ARENA;
  }

  /** Nearest registered Moon Arena location to (x, z), or null when none have been discovered. */
  static Location nearestArena(World world, int x, int z) {
    long bestDistSq = Long.MAX_VALUE;
    int bx = 0;
    int by = 0;
    int bz = 0;
    boolean found = false;
    for (Map.Entry<Long, Spot> entry : SPOTS.entrySet()) {
      if (entry.getValue().type() != StructureType.MOON_ARENA) {
        continue;
      }
      long k = entry.getKey();
      int sx = unpackX(k);
      int sz = unpackZ(k);
      long dx = sx - (long) x;
      long dz = sz - (long) z;
      long distSq = dx * dx + dz * dz;
      if (distSq < bestDistSq) {
        bestDistSq = distSq;
        bx = sx;
        by = unpackY(k);
        bz = sz;
        found = true;
      }
    }
    return found ? new Location(world, bx + 0.5, by + 1.0, bz + 0.5) : null;
  }

  /** Human-readable 8-way compass direction from (0, 0) to (dx, dz). */
  static String compassDirection(double dx, double dz) {
    double angle = Math.toDegrees(Math.atan2(dz, dx)); // 0 = east, 90 = south, -90 = north
    int octant = (int) Math.floor((angle + 202.5) / 45.0) % 8;
    return switch (octant) {
      case 0 -> "west";
      case 1 -> "north-west";
      case 2 -> "north";
      case 3 -> "north-east";
      case 4 -> "east";
      case 5 -> "south-east";
      case 6 -> "south";
      default -> "south-west";
    };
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

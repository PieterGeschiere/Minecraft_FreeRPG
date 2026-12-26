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
import mc.carlton.freerpg.core.serverFileManagement.SafeYaml;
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
 * Places the boss arenas and ruins of Moonfall ({@link StructureType}) when a new chunk is created
 * and tracks where they have been built. {@link StructureSite} decides whether the land is fit for it. Structures come from code ({@link StructureBlueprints}),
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
    dirty = false;
    File file = new File(owner.getDataFolder(), "moonfall-structures.yml");
    if (!file.exists()) {
      return;
    }
    YamlConfiguration yaml = SafeYaml.load(file);
    for (String line : yaml.getStringList("pending")) {
      String[] parts = line.split(";");
      try {
        if (parts.length == 3 && PENDING.size() < MAX_PENDING) {
          int cx = Integer.parseInt(parts[1]);
          int cz = Integer.parseInt(parts[2]);
          PENDING.put(chunkKey(cx, cz), new Candidate(java.util.UUID.fromString(parts[0]), cx, cz));
        }
      } catch (IllegalArgumentException ignored) {
        // a bad line is skipped
      }
    }
    for (String line : yaml.getStringList("spots")) {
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
    List<String> pending = new ArrayList<>();
    for (Candidate candidate : PENDING.values()) {
      pending.add(candidate.world() + ";" + candidate.cx() + ";" + candidate.cz());
    }
    yaml.set("pending", pending);
    try {
      SafeYaml.save(yaml, new File(plugin.getDataFolder(), "moonfall-structures.yml"));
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
    StructureType type = typeFor(world, cx, cz).orElse(null);
    if (type == null) {
      return;
    }
    // the same chunk always rolls the same way, whatever the order the chunks are made in
    Random random = chunkRandom(world.getSeed(), cx, cz);
    if (random.nextDouble() >= (type.isArena() ? MoonfallConfig.structureChance()
        : MoonfallConfig.ruinChance())) {
      return;
    }
    // An arena is wider than one chunk. It waits until every chunk it covers is loaded, so placing
    // it never generates chunks on the main thread (see onAnyChunk and processPending).
    if (PENDING.size() >= MAX_PENDING) {
      Long oldest = PENDING.keySet().iterator().next();
      PENDING.remove(oldest);
    }
    PENDING.put(chunkKey(cx, cz), new Candidate(world.getUID(), cx, cz));
    dirty = true;
    schedulePending();
  }

  /** The structure a chunk could get: the biomes do not change with the height. The chunk is loaded. */
  private static java.util.Optional<StructureType> typeFor(World world, int cx, int cz) {
    String biome = world.getBlockAt(cx * 16 + 8, 120, cz * 16 + 8).getBiome().getKey().toString();
    return StructureType.pick(biome, typeRandom(world.getSeed(), cx, cz));
  }

  /** Neighbouring seeds give a Random nearly the same first number, so the seed is stirred first. */
  static Random typeRandom(long seed, int cx, int cz) {
    long mixed = seed * 31 + cx * 341873128712L + cz * 132897987541L;
    mixed = (mixed ^ mixed >>> 30) * 0xBF58476D1CE4E5B9L;
    mixed = (mixed ^ mixed >>> 27) * 0x94D049BB133111EBL;
    return new Random(mixed ^ mixed >>> 31);
  }

  private static Random chunkRandom(long seed, int cx, int cz) {
    return new Random(seed ^ (cx * 341873128712L) ^ (cz * 132897987541L));
  }

  /** A chunk that rolled an arena, waiting until the area around it is loaded (saved with the spots). */
  private record Candidate(java.util.UUID world, int cx, int cz) {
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

  /** How far the best place is searched from the centre of the chunk. */
  static final int SITE_REACH = 8;
  /** The longest stairs from a gate to the land outside. */
  private static final int MAX_RAMP = 9;
  private static final int RUIN_RAMP = 5;
  /** How far the posts of an arena gate are from the centre. */
  private static final int GATE_POSTS = 14;

  /** How far from the centre of the chunk anything of this structure can be read or written. */
  static int areaHalf(StructureType type) {
    int changed = MoonfallLandscape.shape(type).reach();
    return SITE_REACH + (type.isArena()
        ? Math.max(Math.max(footprintHalf(), changed), StructureBlueprints.MAX_RADIUS + MAX_RAMP + 1)
        : changed);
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
    for (Candidate candidate : new ArrayList<>(PENDING.values())) {
      if (!candidate.world().equals(world.getUID())) {
        PENDING.remove(chunkKey(candidate.cx(), candidate.cz()));
        dirty = true;
        continue;
      }
      if (!world.isChunkLoaded(candidate.cx(), candidate.cz())) {
        continue;
      }
      int x = candidate.cx() * 16 + 8;
      int z = candidate.cz() * 16 + 8;
      StructureType type = typeFor(world, candidate.cx(), candidate.cz()).orElse(null);
      if (type != null && !areaLoaded(world, x, z, areaHalf(type))) {
        continue; // keeps waiting
      }
      PENDING.remove(chunkKey(candidate.cx(), candidate.cz()));
      dirty = true;
      if (type == null || isNearExistingSpot(x, z, type, MIN_ARENA_SPACING, SITE_REACH)
          || MoonfallLanding.isNear(x, z, areaHalf(type) + MoonfallLandscape.LANDING.reach())
          || !areaUntouched(world, x, z, areaHalf(type))) {
        continue;
      }
      StructureSite site = StructureSite.best((lx, lz) -> landHeight(world, lx, lz), x, z,
          SITE_REACH, type.siteRules()).orElse(null);
      if (site == null || areaHasPlacedBlocks(world, x, z, areaHalf(type), site.base())) {
        continue;
      }
      Random random = chunkRandom(world.getSeed(), candidate.cx(), candidate.cz());
      random.nextDouble(); // the roll that chose this chunk
      placeAt(world, type, site, random, true);
      schedulePending(); // at most one structure per tick
      return;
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
  static boolean areaHasPlacedBlocks(World world, int x, int z, int half, int ground) {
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

  /** Two arenas keep the full distance; a ruin only half of it from anything else. */
  private static boolean isNearExistingSpot(int x, int z, StructureType type, int distance,
      int slack) {
    for (Map.Entry<Long, Spot> entry : SPOTS.entrySet()) {
      long k = entry.getKey();
      int minDistance = slack + (type.isArena() && entry.getValue().type().isArena() ? distance
          : distance / 2);
      long limitSq = (long) minDistance * minDistance;
      long dx = unpackX(k) - (long) x;
      long dz = unpackZ(k) - (long) z;
      if (dx * dx + dz * dz < limitSq) {
        return true;
      }
    }
    return false;
  }

  /** Whether any arena or ruin is this close to (x, z). */
  static boolean isNearSpot(int x, int z, double distance) {
    for (long k : SPOTS.keySet()) {
      if (Math.hypot(unpackX(k) - (double) x, unpackZ(k) - (double) z) < distance) {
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

  /** The ground of a column without the trees on it, or {@link StructureSite#VOID}. */
  static int landHeight(World world, int x, int z) {
    int y = findGround(world, x, z);
    while (y != Integer.MIN_VALUE && y > world.getMinHeight()) {
      Material type = world.getBlockAt(x, y, z).getType();
      if (type.isSolid() && !isTree(type.name()) && !(type == Material.RESIN_BLOCK
          && MoonfallLandscape.isFloating(world, world.getBlockAt(x, y, z)))) {
        // the bottom of a lake is no land to build on or to walk to
        return y + 1 < world.getMaxHeight() && world.getBlockAt(x, y + 1, z).isLiquid()
            ? StructureSite.VOID : y;
      }
      y--;
    }
    return StructureSite.VOID;
  }

  static boolean isTree(String name) {
    return name.endsWith("_LOG") || name.endsWith("_WOOD") || name.endsWith("_STEM")
        || name.endsWith("_HYPHAE") || name.endsWith("_LEAVES") || name.endsWith("_WART_BLOCK")
        || name.equals("SHROOMLIGHT") || name.equals("OCHRE_FROGLIGHT")
        || name.equals("PEARLESCENT_FROGLIGHT") || name.equals("VERDANT_FROGLIGHT");
  }

  /** An admin wants it here, however rough the land is; empty only over the void. */
  private static java.util.Optional<StructureSite> siteHere(World world, StructureType type, int x,
      int z) {
    StructureSite.Rules normal = type.siteRules();
    return StructureSite.rate((lx, lz) -> landHeight(world, lx, lz), x, z, new StructureSite.Rules(
        normal.radius(), normal.gateDistance(), normal.maxGateStep(), 0, 999, 1.0, 0.999));
  }

  /**
   * Builds the structure and, when {@code landscape} is set, fits the land around it (never done where
   * a player built something).
   */
  private static boolean placeAt(World world, StructureType type, StructureSite site,
      Random random, boolean landscape) {
    Blueprint.Dir front = type.isArena() ? Blueprint.Dir.SOUTH : site.easiestSide();
    ArenaStyle style = ArenaStyle.of(biomeAt(world, site.x(), site.z()));
    Set<MoonfallLandscape.Pos> removed = null;
    if (landscape && fitsHeight(world, type.build(new Random(0)), site.base())) {
      removed = MoonfallLandscape.fit(world, MoonfallLandscape.shape(type), site.x(), site.z(), site.base());
    }
    Placed placed = build(world, type, site.x(), site.z(), site.base(), random, front, true, true);
    if (placed == null) {
      return false;
    }
    if (!type.isArena()) {
      buildRamp(world, site, front, MoonfallLandscape.RUIN.pathStart() + 1, RUIN_RAMP,
          Material.DEEPSLATE_BRICK_STAIRS, Material.DEEPSLATE);
    } else if (!placed.fromFile()) {
      for (Blueprint.Dir out : StructureSite.DIRS) {
        if (!buildRamp(world, site, out, StructureBlueprints.MAX_RADIUS + 1, MAX_RAMP, style.stairs,
            style.rough)) {
          closeGate(world, site, out, style);
        }
      }
    }
    if (removed != null && !placed.fromFile()) { // a hand-built arena may have floating parts
      addClearedEdge(removed, site, placed.blueprint());
      MoonfallLandscape.tidy(world, site.x(), site.z(), areaHalf(type) - SITE_REACH, removed);
    }
    return true;
  }

  /** The edge of the space that {@link #build} empties, where it can cut through trees and rocks. */
  private static void addClearedEdge(Set<MoonfallLandscape.Pos> removed, StructureSite site,
      Blueprint blueprint) {
    int radius = blueprint.radius();
    for (int dx = -radius; dx <= radius; dx++) {
      for (int dz = -radius; dz <= radius; dz++) {
        double distance = Math.hypot(dx, dz);
        if (distance > radius - 1.4 && distance <= radius + 0.6) {
          for (int dy = 1; dy <= blueprint.maxY() + 8; dy++) {
            removed.add(new MoonfallLandscape.Pos(site.x() + dx, site.base() + dy, site.z() + dz));
          }
        }
      }
    }
  }

  private static String biomeAt(World world, int x, int z) {
    return world.getBlockAt(x, 120, z).getBiome().getKey().toString();
  }

  /** Room for the tallest version, so the land is never changed for a structure that cannot be built. */
  private static boolean fitsHeight(World world, Blueprint blueprint, int base) {
    return base + 6 + blueprint.maxY() < world.getMaxHeight()
        && base - 2 + blueprint.minY() > world.getMinHeight();
  }

  /** A railing in a gate that opens onto a drop, so nobody is knocked out of the fight into the void. */
  private static void closeGate(World world, StructureSite site, Blueprint.Dir out, ArenaStyle style) {
    Blueprint.Dir side = out.left();
    String joined = side.id() + "=%1$s," + side.opposite().id() + "=%1$s";
    String[] rows = {style.wall.name().toLowerCase(java.util.Locale.ROOT) + "["
        + String.format(joined, "low") + ",up=true]", "iron_bars[" + String.format(joined, "true") + "]"};
    for (int w = -1; w <= 1; w++) {
      for (int row = 0; row < rows.length; row++) {
        world.getBlockAt(site.x() + out.dx * GATE_POSTS + side.dx * w, site.base() + 2 + row,
            site.z() + out.dz * GATE_POSTS + side.dz * w)
            .setBlockData(Bukkit.createBlockData("minecraft:" + rows[row]), false);
      }
    }
  }

  /**
   * Stairs from a gate up or down to the land outside. Returns false when there is only a cliff or the
   * void, so there is nowhere to go.
   */
  static boolean buildRamp(World world, StructureSite site, Blueprint.Dir out, int start,
      int length, Material stairs, Material filling) {
    for (int s = start; s <= start + 2; s++) { // one block of land before a drop is no way out
      int outside = landHeight(world, site.x() + out.dx * s, site.z() + out.dz * s);
      if (outside == StructureSite.VOID || Math.abs(outside - site.base()) > MAX_RAMP) {
        return false;
      }
    }
    Blueprint.Dir side = out.left();
    int level = site.base();
    boolean arrived = false;
    for (int s = start; s < start + length; s++) {
      int cx = site.x() + out.dx * s;
      int cz = site.z() + out.dz * s;
      int ground = landHeight(world, cx, cz);
      if (ground == StructureSite.VOID) {
        break;
      }
      arrived |= ground == level;
      if (arrived && Math.abs(ground - level) <= 1) {
        level = ground; // on the land, but it can still rise or drop too much for a player further on
        continue;
      }
      boolean up = ground > level;
      int top = up ? level + 1 : level;
      Blueprint.Dir tall = up ? out : out.opposite();
      for (int w = -1; w <= 1; w++) {
        int bx = cx + side.dx * w;
        int bz = cz + side.dz * w;
        for (int h = 1; h <= 4 && top + h < world.getMaxHeight(); h++) {
          world.getBlockAt(bx, top + h, bz).setType(Material.AIR, false);
        }
        world.getBlockAt(bx, top, bz).setBlockData(Bukkit.createBlockData(
            "minecraft:" + stairs.name().toLowerCase(java.util.Locale.ROOT) + "[facing=" + tall.id() + ",half=bottom]"),
            false);
        for (int d = 1; d <= 8 && top - d > world.getMinHeight(); d++) {
          Block below = world.getBlockAt(bx, top - d, bz);
          if (below.getType().isSolid()) {
            break;
          }
          below.setType(filling, false);
        }
      }
      level += up ? 1 : -1;
    }
    return true;
  }

  /** Places a structure with its centre at (x, z). Returns whether it was placed. */
  static boolean place(World world, StructureType type, int x, int z, Random random) {
    StructureSite site = siteHere(world, type, x, z).orElse(null);
    return site != null && placeAt(world, type, site, random,
        !areaHasPlacedBlocks(world, x, z, areaHalf(type), site.base()));
  }

  /** Where a structure ended up: the ground level it was built on and what was built. */
  record Placed(int base, Blueprint blueprint, boolean fromFile) {
  }

  /** The structure file that replaces the generated version, or null when there is none. */
  private static File customFile(StructureType type) {
    if (plugin == null || !type.isArena() || !MoonfallConfig.structureFiles()) {
      return null;
    }
    File file = new File(plugin.getDataFolder(), "moonfall-structures/" + type.id() + ".nbt");
    return file.isFile() ? file : null;
  }

  static Placed build(World world, StructureType type, int x, int z, int base, Random random,
      Blueprint.Dir front, boolean useFile, boolean registerSpot) {
    String biome = biomeAt(world, x, z);
    Material foundation = type.isArena() ? ArenaStyle.of(biome).foundation : Material.DEEPSLATE;
    Blueprint blueprint = type.build(random, biome).turned(front);
    int top = base + 1 + blueprint.maxY();
    int bottom = base + 1 + blueprint.minY();
    if (top >= world.getMaxHeight() || bottom <= world.getMinHeight()) {
      return null;
    }
    File file = useFile ? customFile(type) : null;
    if (file != null && placeFromFile(world, type, file, x, z, base)) {
      return new Placed(base, blueprint, true);
    }
    int radius = blueprint.radius();
    // Clear a circular area above the floor so the round arena blends naturally into terrain
    for (int dx = -radius; dx <= radius; dx++) {
      for (int dz = -radius; dz <= radius; dz++) {
        if (Math.hypot(dx, dz) > radius + 0.6) {
          continue;
        }
        // a bit more than the structure itself, so no hill hangs over it
        for (int dy = 0; dy <= blueprint.maxY() + 6 && base + 1 + dy < world.getMaxHeight(); dy++) {
          MoonfallLandscape.empty(world.getBlockAt(x + dx, base + 1 + dy, z + dz));
        }
      }
    }
    // Track the lowest solid block in each (x, z) column so foundations extend below the sub-floor
    Map<Long, Integer> lowestFloor = new HashMap<>();
    // Many cells replace an earlier one; only the last one at a place is built
    Map<Long, Blueprint.Cell> last = new java.util.LinkedHashMap<>();
    for (Blueprint.Cell cell : blueprint.cells()) {
      last.put(key(cell.x(), cell.y(), cell.z()), cell);
      if (cell.y() <= 0 && cell.material().isSolid()) {
        long col = ((long) cell.x() << 32) | (cell.z() & 0xFFFFFFFFL);
        lowestFloor.merge(col, cell.y(), Math::min);
      }
    }
    Map<String, org.bukkit.block.data.BlockData> shaped = new HashMap<>();
    for (Blueprint.Cell cell : last.values()) {
      Block block = world.getBlockAt(x + cell.x(), base + 1 + cell.y(), z + cell.z());
      if (cell.material().isAir() || MoonfallLandscape.hasData(block.getType().name())) {
        MoonfallLandscape.empty(block);
      }
      if (cell.props() == null) {
        if (!cell.material().isAir()) {
          block.setType(cell.material(), false);
        }
        continue;
      }
      try {
        block.setBlockData(shaped.computeIfAbsent(cell.blockData(), Bukkit::createBlockData), false);
      } catch (IllegalArgumentException e) {
        if (BAD_DATA.add(cell.blockData())) {
          plugin.getLogger().warning("Moonfall: unknown block data in a structure: " + cell.blockData());
        }
        block.setType(cell.material(), false);
      }
    }
    // Extend solid foundations down to the land; over the void they end in a point like an island
    for (Map.Entry<Long, Integer> entry : lowestFloor.entrySet()) {
      int cx = (int) (entry.getKey() >> 32);
      int cz = (int) (long) entry.getKey();
      int startY = base + 1 + entry.getValue();
      int depth = 1;
      while (depth <= MAX_FOUNDATION && startY - depth > world.getMinHeight()
          && !holdsFoundation(world.getBlockAt(x + cx, startY - depth, z + cz))) {
        depth++;
      }
      if (depth > MAX_FOUNDATION) {
        depth = pointDepth(radius, cx, cz);
      }
      for (int d = 1; d < depth && startY - d > world.getMinHeight(); d++) {
        world.getBlockAt(x + cx, startY - d, z + cz).setType(foundation, false);
      }
    }
    connectBlocks(world, x, base, z, blueprint);
    for (Blueprint.Marker marker : blueprint.markers()) {
      if (marker.kind() == Blueprint.MarkerKind.MECHANIC) {
        world.getBlockAt(x + marker.x(), base + 1 + marker.y(), z + marker.z())
            .setType(MoonfallItems.altarMaterial(), false);
      } else if (world.getBlockAt(x + marker.x(), base + 1 + marker.y(), z + marker.z())
          .getState() instanceof org.bukkit.block.Container chest) {
        MoonfallLoot.fill(chest.getInventory(), random);
      }
    }
    if (registerSpot) {
      for (Blueprint.Marker marker : blueprint.markers()) {
        Block block = world.getBlockAt(x + marker.x(), base + 1 + marker.y(), z + marker.z());
        SPOTS.put(key(block.getX(), block.getY(), block.getZ()), new Spot(type));
        dirty = true;
      }
    }
    return new Placed(base, blueprint, false);
  }

  private static final int MAX_FOUNDATION = 12;

  private static boolean holdsFoundation(Block block) {
    return block.getType().isSolid() && !Tag_isLeaves(block.getType());
  }

  /** How deep the foundation goes where there is no land below: more towards the centre. */
  static int pointDepth(int radius, int dx, int dz) {
    double in = Math.max(0, radius - Math.hypot(dx, dz));
    return Math.min(MAX_FOUNDATION, 2 + (int) (in * 0.8) + Math.floorMod(dx * 5 + dz * 11, 3));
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
      Material altar = MoonfallItems.altarMaterial();
      Block oldAltar = null; // from a file made before altarBlock was changed
      boolean foundAltar = false;
      for (int dx = 0; dx < size.getBlockX() && !foundAltar; dx++) {
        for (int dy = 0; dy < size.getBlockY() && !foundAltar; dy++) {
          for (int dz = 0; dz < size.getBlockZ(); dz++) {
            Block b = world.getBlockAt(origin.getBlockX() + dx, originY + dy, origin.getBlockZ() + dz);
            if (b.getType() == altar) {
              SPOTS.put(key(b.getX(), b.getY(), b.getZ()), new Spot(type));
              foundAltar = true;
              break;
            }
            if (oldAltar == null && b.getType() == Material.CRYING_OBSIDIAN) {
              oldAltar = b;
            }
          }
        }
      }
      if (!foundAltar && oldAltar != null) {
        SPOTS.put(key(oldAltar.getX(), oldAltar.getY(), oldAltar.getZ()), new Spot(type));
      } else if (!foundAltar) {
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
    StructureSite site = siteHere(world, type, x, z).orElse(null);
    Placed placed = site == null ? null
        : build(world, type, x, z, site.base(), new Random(0), Blueprint.Dir.SOUTH, false, false);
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

  /**
   * Puts back altars that were mined before they were protected. Only on the dais of a generated
   * arena (gilded blackstone below), so nothing appears in a world that was made anew.
   */
  static void restoreAltars(World world) {
    if (!MoonfallConfig.protectAltars()) {
      return;
    }
    for (Map.Entry<Long, Spot> entry : SPOTS.entrySet()) {
      long k = entry.getKey();
      int x = unpackX(k);
      int z = unpackZ(k);
      if (!entry.getValue().type().isArena() || !world.isChunkLoaded(x >> 4, z >> 4)) {
        continue;
      }
      Block block = world.getBlockAt(x, unpackY(k), z);
      if (block.getType().isAir()
          && block.getRelative(org.bukkit.block.BlockFace.DOWN).getType() == Material.GILDED_BLACKSTONE) {
        block.setType(MoonfallItems.altarMaterial(), false);
      }
    }
  }

  /** True only when this exact block is a registered Moon Arena altar. */
  static boolean isArenaAltar(Block block) {
    if (block == null) {
      return false;
    }
    Spot spot = SPOTS.get(key(block.getX(), block.getY(), block.getZ()));
    return spot != null && spot.type() == StructureType.MOON_ARENA;
  }

  /** The key of an arena this close to (x, z). */
  static java.util.Optional<Long> arenaWithin(int x, int z, double distance) {
    for (Map.Entry<Long, Spot> entry : SPOTS.entrySet()) {
      if (entry.getValue().type().isArena() && Math.hypot(unpackX(entry.getKey()) - (double) x,
          unpackZ(entry.getKey()) - (double) z) <= distance) {
        return java.util.Optional.of(entry.getKey());
      }
    }
    return java.util.Optional.empty();
  }

  /** Nearest registered Moon Arena to (x, z) that is not in {@code skip}, or null when there is none. */
  static Location nearestArena(World world, int x, int z, Set<Long> skip) {
    long bestDistSq = Long.MAX_VALUE;
    int bx = 0;
    int by = 0;
    int bz = 0;
    boolean found = false;
    for (Map.Entry<Long, Spot> entry : SPOTS.entrySet()) {
      if (entry.getValue().type() != StructureType.MOON_ARENA || skip.contains(entry.getKey())) {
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

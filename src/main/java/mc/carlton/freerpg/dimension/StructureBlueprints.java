package mc.carlton.freerpg.dimension;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Supplier;
import mc.carlton.freerpg.dimension.Blueprint.Dir;
import mc.carlton.freerpg.dimension.Blueprint.MarkerKind;
import org.bukkit.Material;

/**
 * The generators of the Moonfall structures. They share one palette (deepslate and blackstone, basalt,
 * calcite, amethyst and soul lanterns) and the same rules: the centre is (0, 0, 0), y = 0 is the
 * first block above the ground, and nothing reaches further than {@link #MAX_RADIUS} blocks from the
 * centre. Walls are weathered (cracked, mossy, missing blocks), roofs and arches use stairs and slabs,
 * and there are interiors with furniture, lights and loot.
 */
public final class StructureBlueprints {

  /** A structure is placed at the middle of a chunk, so it may reach 11 blocks to each side. */
  public static final int MAX_RADIUS = 11;

  private static final Material LANTERN = Material.SOUL_LANTERN;

  private StructureBlueprints() {
  }

  // ------------------------------------------------------------------ palettes and parts

  /** Weathered deepslate brick: mostly bricks, some cracked, tiled or rough. */
  private static Supplier<Material> old(Random r) {
    return () -> {
      double d = r.nextDouble();
      return d < 0.14 ? Material.CRACKED_DEEPSLATE_BRICKS : d < 0.22 ? Material.DEEPSLATE_TILES
          : d < 0.28 ? Material.COBBLED_DEEPSLATE : Material.DEEPSLATE_BRICKS;
    };
  }

  /** Weathered blackstone brick. */
  private static Supplier<Material> dark(Random r) {
    return () -> {
      double d = r.nextDouble();
      return d < 0.16 ? Material.CRACKED_POLISHED_BLACKSTONE_BRICKS : d < 0.22 ? Material.BLACKSTONE
          : Material.POLISHED_BLACKSTONE_BRICKS;
    };
  }

  private static Supplier<Material> of(Material m) {
    return () -> m;
  }

  private static Dir randomDir(Random r) {
    return Dir.values()[r.nextInt(4)];
  }

  /** A pillar of 3 by 3 blocks with a carved band every fourth layer. */
  private static void pillar(Blueprint b, Random r, int cx, int cz, int height, boolean broken) {
    Supplier<Material> wall = old(r);
    for (int y = 0; y <= height; y++) {
      for (int dx = -1; dx <= 1; dx++) {
        for (int dz = -1; dz <= 1; dz++) {
          if (broken && y >= height - 2 && r.nextDouble() < 0.4) {
            continue; // crumbled top
          }
          b.set(cx + dx, y, cz + dz, y % 4 == 3 ? Material.CHISELED_DEEPSLATE : wall.get());
        }
      }
    }
    if (!broken) {
      for (int dx = -1; dx <= 1; dx++) {
        for (int dz = -1; dz <= 1; dz++) {
          b.slab(cx + dx, height + 1, cz + dz, Material.DEEPSLATE_BRICK_SLAB, false);
        }
      }
    }
  }

  private static void vine(Blueprint b, int x, int y, int z, Dir attachedTo) {
    b.put(x, y, z, Material.VINE, attachedTo.id() + "=true");
  }

  // ------------------------------------------------------------------ the broken arch

  /** A ruined gate: two carved pillars, half an arch of stairs, rubble, vines and a small chest nook. */
  public static Blueprint brokenArch(Random r) {
    Blueprint b = new Blueprint();
    Supplier<Material> wall = old(r);
    for (int x = -7; x <= 7; x++) { // the paved approach, with holes
      for (int z = -4; z <= 4; z++) {
        if (r.nextDouble() < 0.85 && (Math.abs(x) > 1 || Math.abs(z) < 4)) {
          b.set(x, -1, z, wall.get());
        }
      }
    }
    for (int x = -2; x <= 2; x++) { // steps up to the gate
      b.stair(x, 0, -4, Material.DEEPSLATE_BRICK_STAIRS, Dir.SOUTH, false);
    }
    pillar(b, r, -5, 0, 9, false);
    pillar(b, r, 5, 0, 4 + r.nextInt(3), true);
    // the arch: a curve of upside-down stairs under a lintel, broken off on the right
    b.stair(-3, 7, 0, Material.DEEPSLATE_BRICK_STAIRS, Dir.EAST, true);
    b.stair(-2, 8, 0, Material.DEEPSLATE_BRICK_STAIRS, Dir.EAST, true);
    for (int x = -4; x <= 1 + r.nextInt(2); x++) {
      b.set(x, 9, 0, wall.get());
      b.set(x, 9, -1, wall.get());
      b.set(x, 9, 1, wall.get());
    }
    b.set(-1, 9, 0, Material.CHISELED_DEEPSLATE); // the keystone
    b.set(-1, 8, 0, Material.CHISELED_DEEPSLATE);
    b.chain(-1, 5, 7, 0);
    b.lantern(-1, 4, 0, LANTERN, true);
    for (int i = 0; i < 12; i++) { // fallen blocks
      b.stair(3 + r.nextInt(5) - 2, 0, r.nextInt(7) - 3, Material.DEEPSLATE_BRICK_STAIRS, randomDir(r), r.nextBoolean());
    }
    for (int i = 0; i < 6; i++) {
      b.set(r.nextInt(13) - 6, 0, r.nextInt(7) - 3, Material.COBBLED_DEEPSLATE);
    }
    for (int y = 0; y <= 8; y++) { // vines on the standing pillar
      if (r.nextDouble() < 0.7) {
        vine(b, -5 + r.nextInt(3) - 1, y, 2, Dir.NORTH);
      }
      if (r.nextDouble() < 0.5) {
        vine(b, -7, y, r.nextInt(3) - 1, Dir.EAST);
      }
    }
    for (int i = 0; i < 14; i++) {
      b.set(r.nextInt(15) - 7, 0, r.nextInt(7) - 3, Material.MOSS_CARPET);
    }
    // a nook with a chest between two low walls
    b.set(-2, 0, 3, Material.COBBLED_DEEPSLATE_WALL);
    b.set(2, 0, 3, Material.COBBLED_DEEPSLATE_WALL);
    b.set(-1, 0, 3, Material.DEEPSLATE_BRICKS);
    b.set(1, 0, 3, Material.DEEPSLATE_BRICKS);
    b.put(0, 0, 3, Material.CHEST, "facing=north");
    for (int x = -1; x <= 1; x++) {
      b.slab(x, 1, 3, Material.DEEPSLATE_BRICK_SLAB, false);
    }
    b.mark(0, 0, 3, MarkerKind.CHEST_COMMON);
    return b;
  }

  // ------------------------------------------------------------------ the obelisk

  /** A tall monolith on a stepped base, with carved bands, braziers and shards floating around it. */
  public static Blueprint obelisk(Random r) {
    Blueprint b = new Blueprint();
    Supplier<Material> wall = old(r);
    b.disc(0, 0, -1, 5.5, wall);
    b.disc(0, 0, 0, 4.5, of(Material.POLISHED_DEEPSLATE));
    b.ring(0, 0, 1, 3.0, 3.9, of(Material.POLISHED_DEEPSLATE));
    for (int a = 0; a < 16; a++) { // a carved ring of runes
      double ang = a * Math.PI / 8;
      b.set((int) Math.round(Math.cos(ang) * 3.4), 0, (int) Math.round(Math.sin(ang) * 3.4),
          a % 2 == 0 ? Material.CHISELED_DEEPSLATE : Material.CHISELED_POLISHED_BLACKSTONE);
    }
    b.fill(-1, 1, -1, 1, 3, 1, Material.POLISHED_BLACKSTONE_BRICKS); // the foot
    for (int[] c : new int[][] {{-2, -2}, {2, -2}, {-2, 2}, {2, 2}}) {
      b.stair(c[0], 1, c[1], Material.POLISHED_BLACKSTONE_BRICK_STAIRS, c[0] < 0 ? Dir.EAST : Dir.WEST, false);
    }
    for (int y = 4; y <= 13; y++) { // the shaft
      b.set(0, y, 0, y % 3 == 0 ? Material.GILDED_BLACKSTONE : Material.CHISELED_POLISHED_BLACKSTONE);
    }
    b.fill(-1, 4, 0, 1, 4, 0, Material.POLISHED_BLACKSTONE_BRICKS);
    b.fill(0, 4, -1, 0, 4, 1, Material.POLISHED_BLACKSTONE_BRICKS);
    b.set(0, 14, 0, Material.AMETHYST_BLOCK);
    b.set(0, 15, 0, Material.END_ROD);
    for (int i = 0; i < 8; i++) { // shards floating around the top
      double ang = i * Math.PI / 4;
      b.set((int) Math.round(Math.cos(ang) * 2.5), 8 + (i % 3) * 2, (int) Math.round(Math.sin(ang) * 2.5),
          i % 2 == 0 ? Material.AMETHYST_BLOCK : Material.CALCITE);
    }
    for (int[] c : new int[][] {{5, 5}, {-5, 5}, {5, -5}, {-5, -5}}) { // braziers
      b.fill(c[0], 0, c[1], c[0], 1, c[1], Material.POLISHED_BLACKSTONE_BRICK_WALL);
      b.set(c[0], 2, c[1], Material.SOUL_CAMPFIRE);
    }
    for (int i = 0; i < 9; i++) {
      b.stair(r.nextInt(13) - 6, 0, r.nextInt(13) - 6, Material.COBBLED_DEEPSLATE_STAIRS, randomDir(r), r.nextBoolean());
    }
    return b;
  }

  // ------------------------------------------------------------------ the arena

  /** The boss arena: tiered stands, a carved floor, broken pillars with lanterns, a dais and the altar. */
  public static Blueprint moonArena(Random r) {
    Blueprint b = new Blueprint();
    Supplier<Material> floor = dark(r);
    b.disc(0, 0, -2, 11, of(Material.BLACKSTONE));
    b.disc(0, 0, -1, 10.6, floor);
    for (int x = -11; x <= 11; x++) { // the fighting floor, in moon-phase sectors
      for (int z = -11; z <= 11; z++) {
        double d = Math.sqrt(x * x + z * z);
        if (d <= 6.6) {
          boolean sector = ((int) Math.floor((Math.atan2(z, x) + Math.PI) / (Math.PI / 4))) % 2 == 0;
          b.set(x, -1, z, d > 5.8 ? Material.GILDED_BLACKSTONE : sector ? Material.POLISHED_BLACKSTONE : Material.DEEPSLATE_TILES);
        } else if (d <= 7.6) {
          b.slab(x, 0, z, Material.POLISHED_BLACKSTONE_BRICK_SLAB, false); // the first step
        } else if (d <= 8.6) {
          b.set(x, 0, z, floor.get());
        } else if (d <= 10.2) {
          b.set(x, 0, z, floor.get());
          b.set(x, 1, z, floor.get()); // the top tier
        }
      }
    }
    b.disc(0, 0, 0, 3.2, of(Material.POLISHED_BLACKSTONE_BRICKS)); // the dais
    b.disc(0, 0, 1, 1.6, of(Material.POLISHED_BLACKSTONE));
    b.set(0, 1, 0, Material.CRYING_OBSIDIAN); // the altar
    b.set(0, 2, 0, Material.AIR);
    for (int i = 0; i < 4; i++) { // braziers on the dais
      double ang = i * Math.PI / 2 + Math.PI / 4;
      int x = (int) Math.round(Math.cos(ang) * 2.4);
      int z = (int) Math.round(Math.sin(ang) * 2.4);
      b.fill(x, 1, z, x, 2, z, Material.POLISHED_BLACKSTONE_BRICK_WALL);
      b.set(x, 3, z, Material.SOUL_CAMPFIRE);
    }
    for (int i = 0; i < 8; i++) { // eight pillars around the stands, some broken
      double ang = i * Math.PI / 4 + Math.PI / 8;
      int x = (int) Math.round(Math.cos(ang) * 9);
      int z = (int) Math.round(Math.sin(ang) * 9);
      int h = i % 3 == 0 ? 3 + r.nextInt(3) : 8;
      for (int y = 2; y <= h; y++) {
        b.set(x, y, z, y % 4 == 3 ? Material.CHISELED_POLISHED_BLACKSTONE : Material.POLISHED_BLACKSTONE_BRICKS);
      }
      if (h == 8) {
        b.set(x, 9, z, Material.POLISHED_BLACKSTONE_BRICK_SLAB);
        b.lantern(x, 10, z, LANTERN, false);
      }
    }
    for (int i = 0; i < 4; i++) { // gates: stairs up the stands at the four sides
      Dir d = Dir.values()[i];
      for (int s = 8; s <= 10; s++) {
        b.stair(d.dx * s, s >= 9 ? 1 : 0, d.dz * s, Material.POLISHED_BLACKSTONE_BRICK_STAIRS, d.opposite(), false);
      }
    }
    for (int i = 0; i < 12; i++) {
      b.put((int) Math.round(Math.cos(i * 0.5) * (8 + r.nextInt(2))), 2, (int) Math.round(Math.sin(i * 0.5) * (8 + r.nextInt(2))),
          Material.SKELETON_SKULL, "rotation=" + r.nextInt(16));
    }
    b.mark(0, 1, 0, MarkerKind.MECHANIC);
    return b;
  }

  // ------------------------------------------------------------------ the chain tower

  private record Step(int x, int z, Dir dir) {
  }

  /** The tiles of a square ring of the given half size, clockwise, each with the direction of travel. */
  private static List<Step> ringPath(int n) {
    List<Step> t = new ArrayList<>();
    for (int x = -n; x <= n; x++) {
      t.add(new Step(x, -n, Dir.EAST));
    }
    for (int z = -n + 1; z <= n; z++) {
      t.add(new Step(n, z, Dir.SOUTH));
    }
    for (int x = n - 1; x >= -n; x--) {
      t.add(new Step(x, n, Dir.WEST));
    }
    for (int z = n - 1; z >= -n + 1; z--) {
      t.add(new Step(-n, z, Dir.NORTH));
    }
    return t;
  }

  /** A tall tower with a spiral staircase, three floors (cellar, library, armoury), a roof and chains. */
  public static Blueprint chainTower(Random r) {
    Blueprint b = new Blueprint();
    Supplier<Material> wall = old(r);
    b.fill(-5, -1, -5, 5, -1, 5, wall); // the base plate
    b.walls(-4, 0, -4, 4, 25, 4, wall);
    b.fill(-3, 0, -3, 3, 25, 3, Material.AIR); // the inside
    for (int y = 4; y <= 24; y += 7) { // a carved band round the outside, every seven layers
      b.walls(-4, y, -4, 4, y, 4, Material.CHISELED_DEEPSLATE);
    }
    List<Step> path = ringPath(3);
    for (int i = 0; i < path.size(); i++) { // the spiral stair, one step up per tile
      Step s = path.get(i);
      b.stair(s.x(), i, s.z(), Material.DEEPSLATE_BRICK_STAIRS, s.dir(), false);
      if (i >= 1) {
        b.fill(s.x(), 0, s.z(), s.x(), i - 1, s.z(), Material.DEEPSLATE_BRICKS);
      }
    }
    for (int f : new int[] {7, 14}) { // the floors of the library and the armoury
      b.fill(-2, f, -2, 2, f, 2, wall);
    }
    b.fill(-2, 24, -2, 2, 24, 2, wall); // the roof platform
    for (int x = -4; x <= 4; x++) { // battlements
      for (int z = -4; z <= 4; z++) {
        if ((Math.abs(x) == 4 || Math.abs(z) == 4) && (x + z) % 2 == 0 && r.nextDouble() < 0.9) {
          b.set(x, 26, z, wall.get());
        }
      }
    }
    for (int y : new int[] {5, 12, 19}) { // arrow slits with bars
      for (int[] w : new int[][] {{-4, 0}, {4, 0}, {0, -4}, {0, 4}}) {
        b.fill(w[0], y, w[1], w[0], y + 1, w[1], Material.IRON_BARS);
      }
    }
    for (int i = 0; i < 12; i++) { // the wall is broken in places, high up
      int along = r.nextInt(9) - 4;
      int y = 14 + r.nextInt(12);
      int side = r.nextBoolean() ? 4 : -4;
      if (r.nextBoolean()) {
        b.set(along, y, side, Material.AIR);
      } else {
        b.set(side, y, along, Material.AIR);
      }
    }
    b.fill(-1, 0, 4, 1, 2, 4, Material.AIR); // the door, with steps outside
    for (int x = -1; x <= 1; x++) {
      b.stair(x, 0, 5, Material.DEEPSLATE_BRICK_STAIRS, Dir.NORTH, false);
    }
    // the cellar
    b.set(-2, 0, -2, Material.BARREL);
    b.set(-2, 0, -1, Material.BARREL);
    b.set(2, 0, -2, Material.BARREL);
    b.set(2, 1, -2, Material.BARREL);
    b.lantern(0, 3, 0, LANTERN, true);
    b.chain(0, 4, 6, 0);
    // the library
    for (int x = -2; x <= 2; x++) {
      b.fill(x, 8, -2, x, 9, -2, Material.BOOKSHELF);
    }
    b.fill(-2, 8, -1, -2, 9, 1, Material.BOOKSHELF);
    b.put(0, 8, 0, Material.LECTERN, "facing=south");
    b.lantern(0, 12, 0, LANTERN, true);
    b.chain(0, 13, 13, 0);
    // the armoury
    b.put(-2, 15, 1, Material.ANVIL, "facing=east");
    b.put(2, 15, -1, Material.GRINDSTONE, "face=floor,facing=south");
    b.put(0, 15, 0, Material.CHEST, "facing=south");
    b.fill(-2, 15, -2, -1, 15, -2, Material.BARREL);
    b.lantern(0, 19, 0, LANTERN, true);
    b.chain(0, 20, 23, 0);
    // the roof: a brazier, and chains hanging from brackets on the four sides
    b.set(0, 25, 0, Material.SOUL_CAMPFIRE);
    for (int[] c : new int[][] {{5, 0}, {-5, 0}, {0, 5}, {0, -5}}) {
      b.set(c[0], 25, c[1], Material.POLISHED_BLACKSTONE);
      b.chain(c[0], 14, 24, c[1]);
      b.lantern(c[0], 13, c[1], LANTERN, true);
    }
    b.mark(0, 15, 0, MarkerKind.CHEST_RARE);
    b.mark(0, 0, 0, MarkerKind.ELITE);
    b.mark(1, 25, 1, MarkerKind.ELITE);
    b.mark(0, 0, 0, MarkerKind.MECHANIC);
    return b;
  }

  // ------------------------------------------------------------------ the forge

  /** A forge hall open to the south: a hearth and chimney, anvils, a quench trough, racks and a roof. */
  public static Blueprint moonForge(Random r) {
    Blueprint b = new Blueprint();
    Supplier<Material> wall = old(r);
    b.fill(-6, -1, -5, 6, -1, 5, () -> r.nextDouble() < 0.2 ? Material.BASALT : Material.SMOOTH_BASALT);
    b.walls(-5, 0, -4, 5, 4, 2, wall);
    b.fill(-4, 0, -3, 4, 4, 1, Material.AIR);
    b.fill(-5, 0, 2, 5, 4, 2, Material.AIR); // the south side is open ...
    for (int x : new int[] {-5, -2, 2, 5}) { // ... between pillars
      b.fill(x, 0, 2, x, 4, 2, Material.POLISHED_BLACKSTONE_BRICKS);
    }
    for (int z = -4; z <= 3; z++) { // the roof: a ridge of stairs
      for (int step = 0; step <= 5; step++) {
        b.stair(-6 + step, 5 + step, z, Material.DEEPSLATE_TILE_STAIRS, Dir.EAST, false);
        b.stair(6 - step, 5 + step, z, Material.DEEPSLATE_TILE_STAIRS, Dir.WEST, false);
      }
      b.slab(0, 10, z, Material.DEEPSLATE_TILE_SLAB, false);
    }
    for (int x = -5; x <= 5; x++) { // the gable of the back wall
      int top = x == 0 ? 9 : 4 + (6 - Math.abs(x));
      for (int y = 5; y <= top; y++) {
        b.set(x, y, -4, wall.get());
      }
    }
    // the hearth and the chimney
    b.fill(-1, 0, -4, 1, 2, -4, Material.BLACKSTONE);
    b.fill(0, 0, -4, 0, 2, -4, Material.AIR);
    b.set(0, 0, -3, Material.MAGMA_BLOCK);
    b.set(0, 1, -3, Material.CAMPFIRE);
    b.fill(-1, 3, -4, 1, 12, -4, Material.DEEPSLATE_BRICKS);
    b.fill(0, 3, -4, 0, 12, -4, Material.AIR);
    b.set(-1, 13, -4, Material.DEEPSLATE_BRICK_WALL);
    b.set(1, 13, -4, Material.DEEPSLATE_BRICK_WALL);
    // the workshop
    b.put(-3, 0, -3, Material.BLAST_FURNACE, "facing=south");
    b.set(3, 0, -3, Material.SMITHING_TABLE);
    b.put(-3, 0, 0, Material.ANVIL, "facing=east");
    b.put(3, 0, 0, Material.GRINDSTONE, "face=floor,facing=south");
    b.set(3, 0, -1, Material.LAVA_CAULDRON);
    b.set(-4, 0, -1, Material.WATER_CAULDRON);
    b.set(-4, 0, -2, Material.BARREL);
    b.set(4, 0, -2, Material.BARREL);
    b.put(4, 0, 1, Material.CHEST, "facing=west");
    b.mark(4, 0, 1, MarkerKind.CHEST_COMMON);
    for (int x = -4; x <= -2; x++) { // a rack of iron bars on the back wall
      b.set(x, 2, -3, Material.IRON_BARS);
    }
    for (int x : new int[] {-3, 3}) {
      b.chain(x, 4, 7, 1);
      b.lantern(x, 3, 1, Material.LANTERN, true);
    }
    for (int[] c : new int[][] {{-6, 4}, {6, 4}}) { // soul fires outside
      b.fill(c[0], 0, c[1], c[0], 1, c[1], Material.POLISHED_BLACKSTONE_BRICK_WALL);
      b.set(c[0], 2, c[1], Material.SOUL_CAMPFIRE);
    }
    for (int i = 0; i < 6; i++) { // slag and coal
      b.set(r.nextInt(11) - 5, 0, 3 + r.nextInt(3), r.nextBoolean() ? Material.COAL_BLOCK : Material.BLACKSTONE);
    }
    return b;
  }

  // ------------------------------------------------------------------ the ring gate

  private static void floatingRock(Blueprint b, Random r, int cx, int cz, double radius, int depth) {
    b.disc(cx, cz, 0, radius, () -> r.nextDouble() < 0.25 ? Material.CALCITE : Material.TUFF_BRICKS);
    for (int d = 1; d <= depth; d++) { // the rock narrows below, like a hanging boulder
      b.disc(cx, cz, -d, Math.max(0.6, radius * (1.0 - d / (depth + 1.0))),
          () -> r.nextDouble() < 0.4 ? Material.TUFF : Material.CALCITE);
    }
  }

  /** Four glowing hoops in the air between floating platforms, ending in a shrine with a chest. */
  public static Blueprint floatingRingGate(Random r) {
    Blueprint b = new Blueprint();
    floatingRock(b, r, 0, -8, 3.2, 4);
    floatingRock(b, r, 0, 9, 2.6, 5);
    b.lantern(0, 1, -8, LANTERN, false);
    for (int z : new int[] {-2, 2, 6}) { // small stepping stones between the rings
      floatingRock(b, r, r.nextInt(3) - 1, z, 1.6, 2);
    }
    int[] ringZ = {-5, -2, 1, 4};
    for (int k = 0; k < ringZ.length; k++) {
      double radius = 3.4 + k * 0.4;
      for (int step = 0; step < 32; step++) {
        double ang = step * Math.PI / 16;
        int x = (int) Math.round(Math.cos(ang) * radius);
        int y = 5 + (int) Math.round(Math.sin(ang) * radius);
        b.set(x, y, ringZ[k], step % 4 == 0 ? Material.SEA_LANTERN : step % 2 == 0 ? Material.AMETHYST_BLOCK : Material.TINTED_GLASS);
      }
    }
    // the shrine on the last platform
    for (int[] c : new int[][] {{-2, 8}, {2, 8}, {-2, 10}, {2, 10}}) {
      b.fill(c[0], 1, c[1], c[0], 4, c[1], Material.POLISHED_BLACKSTONE_BRICKS);
      b.lantern(c[0], 5, c[1], LANTERN, false);
    }
    b.fill(-1, 1, 10, 1, 1, 10, Material.POLISHED_BLACKSTONE);
    b.put(0, 2, 10, Material.CHEST, "facing=north");
    b.set(0, 1, 8, Material.AMETHYST_BLOCK);
    for (int i = 0; i < 8; i++) {
      double ang = i * Math.PI / 4;
      b.set((int) Math.round(Math.cos(ang) * 2.0), 1, 9 + (int) Math.round(Math.sin(ang) * 2.0), Material.AMETHYST_CLUSTER);
    }
    b.mark(0, 2, 10, MarkerKind.CHEST_RARE);
    return b;
  }

  // ------------------------------------------------------------------ the skyship

  /** A crashed airship: a curved two-tone hull, a stern cabin, masts with torn sails and spilled cargo. */
  public static Blueprint skyshipWreck(Random r) {
    Blueprint b = new Blueprint();
    java.util.function.IntUnaryOperator rise = z -> z < -4 ? (-4 - z + 1) / 2 : z > 6 ? (z - 6 + 1) / 2 : 0;
    int[] half = {0, 1, 2, 2, 3, 3, 4, 4, 4, 4, 4, 4, 4, 4, 4, 3, 3, 2, 2}; // z = -9 .. 9
    Material[] planks = {Material.DARK_OAK_PLANKS, Material.SPRUCE_PLANKS};
    for (int z = -9; z <= 9; z++) {
      int w = half[z + 9];
      int rz = rise.applyAsInt(z);
      Material plank = planks[Math.floorMod(z, 2)];
      for (int x = -w; x <= w; x++) {
        b.set(x, rz, z, x == 0 ? Material.DARK_OAK_PLANKS : plank);
      }
      b.put(0, rz - 1, z, Material.DARK_OAK_LOG, "axis=z");
      if (w >= 2) {
        b.set(-w + 1, rz - 1, z, plank);
        b.set(w - 1, rz - 1, z, plank);
      }
      for (int side : new int[] {-1, 1}) {
        int x = side * w;
        for (int y = rz + 1; y <= rz + 2; y++) {
          if (r.nextDouble() < 0.85) {
            b.set(x, y, z, plank);
          }
        }
        b.slab(x, rz + 3, z, Material.DARK_OAK_SLAB, false); // the gunwale
        if (z % 3 == 0 && r.nextDouble() < 0.8) {
          b.set(x, rz + 4, z, Material.DARK_OAK_FENCE); // the railing
        }
      }
    }
    // the bow: a figurehead beam, an anchor on a chain and a lantern
    b.set(0, 3, -10, Material.DARK_OAK_FENCE);
    b.set(0, 4, -10, Material.DARK_OAK_FENCE);
    b.lantern(0, 3, -9, LANTERN, true);
    b.chain(3, 1, 4, -9);
    b.set(3, 0, -9, Material.ANVIL);
    // masts, yards and torn sails
    for (int[] m : new int[][] {{-1, 10}, {-6, 7}}) {
      int mz = m[0];
      int h = m[1] + r.nextInt(2);
      b.fill(0, 1, mz, 0, h, mz, Material.DARK_OAK_LOG);
      b.fill(-4, h - 2, mz, 4, h - 2, mz, Material.DARK_OAK_FENCE);
      b.fill(-3, h - 6, mz, 3, h - 6, mz, Material.DARK_OAK_FENCE);
      for (int x = -3; x <= 3; x++) {
        for (int y = h - 3; y >= h - 5; y--) {
          if (x != 0 && r.nextDouble() < 0.72) {
            b.set(x, y, mz - 1, (x + y) % 3 == 0 ? Material.LIGHT_GRAY_WOOL : Material.WHITE_WOOL);
          }
        }
      }
    }
    // the stern cabin, with a roof of slabs
    b.walls(-3, 1, 3, 3, 4, 6, Material.DARK_OAK_PLANKS);
    b.fill(-2, 1, 4, 2, 4, 5, Material.AIR);
    b.fill(0, 1, 3, 0, 2, 3, Material.AIR);
    for (int[] w : new int[][] {{-3, 4}, {3, 4}, {-3, 5}, {3, 5}}) {
      b.set(w[0], 3, w[1], Material.GLASS_PANE);
    }
    for (int x = -4; x <= 4; x++) {
      for (int z = 3; z <= 7; z++) {
        if (r.nextDouble() < 0.75) {
          b.slab(x, 5, z, Material.SPRUCE_SLAB, false);
        }
      }
    }
    b.put(0, 1, 5, Material.CHEST, "facing=north");
    b.mark(0, 1, 5, MarkerKind.CHEST_RARE);
    b.set(-2, 1, 5, Material.BOOKSHELF);
    b.set(-2, 2, 5, Material.BOOKSHELF);
    b.set(2, 1, 5, Material.BARREL);
    b.lantern(0, 4, 5, LANTERN, true);
    b.lantern(0, 6, 5, LANTERN, false);
    // the boiler: weathered copper with a stack and a lightning rod
    b.fill(-1, 2, 8, 1, 3, 9, Material.WEATHERED_COPPER);
    b.fill(0, 4, 8, 0, 6, 8, Material.IRON_BARS);
    b.set(0, 7, 8, Material.LIGHTNING_ROD);
    // cargo on deck
    b.put(2, 1, -2, Material.CHEST, "facing=west");
    b.mark(2, 1, -2, MarkerKind.CHEST_COMMON);
    for (int[] c : new int[][] {{-3, -3}, {-2, -4}, {3, 1}, {-3, 2}}) {
      b.set(c[0], rise.applyAsInt(c[1]) + 1, c[1], Material.BARREL);
    }
    // the balloon cloth draped over one side
    for (int i = 0; i < 26; i++) {
      int z = r.nextInt(14) - 6;
      int x = 5 + r.nextInt(2);
      int top = 6 - r.nextInt(3);
      for (int y = top; y >= 1 + r.nextInt(3); y--) {
        b.set(x, y, z, r.nextDouble() < 0.3 ? Material.GRAY_WOOL : Material.LIGHT_GRAY_WOOL);
      }
    }
    return b;
  }

  // ------------------------------------------------------------------ the fragment

  /** A fallen shard of the moon: leaning crystal spires in a scorched, raised ring, with shards in the air. */
  public static Blueprint fallenMoonFragment(Random r) {
    Blueprint b = new Blueprint();
    for (int x = -9; x <= 9; x++) {
      for (int z = -9; z <= 9; z++) {
        double d = Math.sqrt(x * x + z * z);
        if (d <= 9.4) {
          b.set(x, -1, z, d > 7.0 ? Material.BLACKSTONE : r.nextDouble() < 0.3 ? Material.CALCITE : Material.SMOOTH_BASALT);
        }
        if (d > 6.0 && d < 7.6 && r.nextDouble() < 0.8) {
          b.set(x, 0, z, r.nextDouble() < 0.3 ? Material.MAGMA_BLOCK : Material.BLACKSTONE); // the raised rim
          if (r.nextDouble() < 0.25) {
            b.set(x, 1, z, Material.BASALT);
          }
        }
      }
    }
    spire(b, r, 0, 0, 0.0, 0.0, 17, 3.0);
    spire(b, r, 4, 1, 0.38, 0.1, 11, 1.9);
    spire(b, r, -4, 2, -0.34, 0.15, 10, 1.8);
    spire(b, r, 1, -4, 0.1, -0.34, 12, 2.0);
    spire(b, r, -2, -3, -0.28, -0.28, 8, 1.4);
    spire(b, r, 5, -3, 0.42, -0.22, 6, 1.1);
    spire(b, r, -5, -3, -0.4, -0.2, 7, 1.2);
    Material[] buds = {Material.AMETHYST_CLUSTER, Material.LARGE_AMETHYST_BUD, Material.MEDIUM_AMETHYST_BUD, Material.SMALL_AMETHYST_BUD};
    for (int i = 0; i < 18; i++) {
      double angle = r.nextDouble() * Math.PI * 2;
      double radius = 4.0 + r.nextDouble() * 4.0;
      b.set((int) Math.round(Math.cos(angle) * radius), 0, (int) Math.round(Math.sin(angle) * radius), buds[r.nextInt(buds.length)]);
    }
    for (int i = 0; i < 10; i++) { // shards hanging in the air around it
      double angle = r.nextDouble() * Math.PI * 2;
      double radius = 3.0 + r.nextDouble() * 5.0;
      int y = 6 + r.nextInt(12);
      int x = (int) Math.round(Math.cos(angle) * radius);
      int z = (int) Math.round(Math.sin(angle) * radius);
      b.set(x, y, z, Material.AMETHYST_BLOCK);
      if (r.nextBoolean()) {
        b.set(x, y + 1, z, Material.AMETHYST_CLUSTER);
      }
    }
    b.mark(6, 0, 1, MarkerKind.ELITE);
    b.mark(-5, 0, -4, MarkerKind.ELITE);
    b.mark(-1, 0, 7, MarkerKind.ELITE);
    return b;
  }

  /** One crystal spire: it narrows towards the tip and leans by (tiltX, tiltZ) blocks per layer. */
  private static void spire(Blueprint b, Random random, int baseX, int baseZ, double tiltX,
      double tiltZ, int height, double baseRadius) {
    for (int y = 0; y <= height; y++) {
      double cx = baseX + tiltX * y;
      double cz = baseZ + tiltZ * y;
      double radius = Math.max(0.6, baseRadius * (1.0 - y / (height + 1.0)));
      int reach = (int) Math.ceil(radius);
      for (int dx = -reach; dx <= reach; dx++) {
        for (int dz = -reach; dz <= reach; dz++) {
          int x = (int) Math.round(cx) + dx;
          int z = (int) Math.round(cz) + dz;
          if (Math.abs(x) > MAX_RADIUS || Math.abs(z) > MAX_RADIUS || Math.hypot(x - cx, z - cz) > radius) {
            continue;
          }
          double roll = random.nextDouble();
          Material material = roll < 0.05 ? Material.BUDDING_AMETHYST : roll < 0.20 ? Material.CALCITE
              : roll < 0.30 ? Material.TINTED_GLASS : Material.AMETHYST_BLOCK;
          if (dx == 0 && dz == 0 && y % 4 == 2) {
            material = Material.SEA_LANTERN;
          }
          b.set(x, y, z, material);
        }
      }
    }
  }

  // ------------------------------------------------------------------ the crater

  /** A crater left by a falling star: a molten, glowing core, a charred rim and chunks of the star. */
  public static Blueprint starfallCrater(Random r) {
    Blueprint b = new Blueprint();
    for (int x = -6; x <= 6; x++) {
      for (int z = -6; z <= 6; z++) {
        double d = Math.sqrt(x * x + z * z);
        if (d <= 5.0) {
          int depth = (int) Math.round(3.0 * (1.0 - d / 5.0));
          for (int y = 0; y < 5; y++) {
            b.set(x, y, z, Material.AIR);
          }
          Material floor = d < 1.5 ? Material.MAGMA_BLOCK : d < 3.0 ? Material.CRYING_OBSIDIAN : Material.BLACKSTONE;
          b.set(x, -depth - 1, z, floor);
          if (d > 1.5 && d < 4.0 && r.nextDouble() < 0.2) {
            b.set(x, -depth, z, Material.AMETHYST_CLUSTER);
          }
        } else if (d <= 6.6 && r.nextDouble() < 0.85) {
          b.set(x, 0, z, r.nextDouble() < 0.4 ? Material.MAGMA_BLOCK : Material.BLACKSTONE); // the rim
          if (r.nextDouble() < 0.3) {
            b.set(x, 1, z, Material.BASALT);
          }
        }
      }
    }
    b.set(0, -4, 0, Material.SEA_LANTERN);
    b.set(0, -5, 0, Material.CHEST);
    b.mark(0, -5, 0, MarkerKind.CHEST_COMMON);
    for (int i = 0; i < 6; i++) { // chunks of the star
      b.set(r.nextInt(13) - 6, 0, r.nextInt(13) - 6, r.nextBoolean() ? Material.RAW_IRON_BLOCK : Material.RAW_COPPER_BLOCK);
    }
    return b;
  }

  // ------------------------------------------------------------------ the sunken vault

  /**
   * A hidden dungeon: a gatehouse on the surface, a long stair down, a pillared hall with a dais and a
   * rare chest, and two crypts with skeleton spawners, chests and elites.
   */
  public static Blueprint sunkenVault(Random r) {
    Blueprint b = new Blueprint();
    Supplier<Material> wall = old(r);
    int floor = -13;
    int roof = -7;
    // the hall: the walls, the empty room, a floor and a ceiling
    b.walls(-7, floor, 0, 7, roof, 11, wall);
    b.fill(-6, floor, 1, 6, floor, 10, wall);
    b.fill(-6, roof, 1, 6, roof, 10, wall);
    b.fill(-6, floor + 1, 1, 6, roof - 1, 10, Material.AIR);
    for (int z = 3; z <= 9; z += 3) { // pillars with hanging lanterns
      for (int x : new int[] {-3, 3}) {
        b.fill(x, floor + 1, z, x, roof - 1, z, Material.POLISHED_DEEPSLATE);
        b.set(x, roof - 1, z, Material.CHISELED_DEEPSLATE);
        int lx = x == -3 ? -2 : 2;
        b.chain(lx, roof - 2, roof - 1, z);
        b.lantern(lx, roof - 3, z, LANTERN, true);
      }
    }
    for (int i = 0; i < 18; i++) { // old, wet floor
      b.set(r.nextInt(11) - 5, floor, 1 + r.nextInt(10), r.nextBoolean() ? Material.SCULK : Material.MOSS_BLOCK);
    }
    for (int i = 0; i < 14; i++) {
      b.set(r.nextInt(13) - 6, roof - 1, 1 + r.nextInt(10), Material.COBWEB);
    }
    // the dais with the rare chest
    b.fill(-2, floor + 1, 9, 2, floor + 1, 10, Material.POLISHED_DEEPSLATE);
    for (int x = -2; x <= 2; x++) {
      b.stair(x, floor + 1, 8, Material.POLISHED_DEEPSLATE_STAIRS, Dir.SOUTH, false);
    }
    b.put(0, floor + 2, 10, Material.CHEST, "facing=north");
    b.mark(0, floor + 2, 10, MarkerKind.CHEST_RARE);
    b.fill(-1, floor + 2, 10, -1, floor + 3, 10, Material.DEEPSLATE_BRICK_WALL);
    b.fill(1, floor + 2, 10, 1, floor + 3, 10, Material.DEEPSLATE_BRICK_WALL);
    b.set(-1, floor + 4, 10, Material.SOUL_CAMPFIRE);
    b.set(1, floor + 4, 10, Material.SOUL_CAMPFIRE);
    b.mark(0, floor + 1, 5, MarkerKind.ELITE);
    // the crypts at both sides, with a spawner each
    for (int side : new int[] {-1, 1}) {
      b.walls(side * 7, floor, 2, side * 11, roof, 9, wall);
      b.fill(side * 8, floor, 3, side * 10, floor, 8, wall);
      b.fill(side * 8, floor + 1, 3, side * 10, roof - 1, 8, Material.AIR);
      b.fill(side * 7, floor + 1, 4, side * 7, floor + 3, 6, Material.AIR); // a door through the wall
      b.set(side * 9, floor + 1, 5, Material.SPAWNER);
      b.mark(side * 9, floor + 1, 5, MarkerKind.SPAWNER);
      b.put(side * 10, floor + 1, 7, Material.CHEST, "facing=" + (side < 0 ? "east" : "west"));
      b.mark(side * 10, floor + 1, 7, side < 0 ? MarkerKind.CHEST_RARE : MarkerKind.CHEST_COMMON);
      for (int z = 3; z <= 8; z += 2) { // sarcophagi along the wall
        b.slab(side * 8, floor + 1, z, Material.POLISHED_DEEPSLATE_SLAB, false);
      }
      b.set(side * 9, roof - 1, 6, Material.CHISELED_DEEPSLATE);
      b.lantern(side * 9, roof - 2, 6, LANTERN, true);
      b.mark(side * 9, floor + 1, 7, MarkerKind.ELITE);
    }
    b.fill(-1, floor + 1, 0, 1, floor + 4, 0, Material.AIR); // the stair meets the hall
    // the stair: twelve steps, each lower and one block further in
    for (int k = 1; k <= 12; k++) {
      int z = -12 + k;
      b.fill(-1, -k + 1, z, 1, -k + 3, z, Material.AIR);
      b.fill(-2, -k, z, -2, -k + 3, z, wall);
      b.fill(2, -k, z, 2, -k + 3, z, wall);
      b.fill(-1, -k + 4, z, 1, -k + 4, z, wall);
      b.set(-1, -k, z, Material.DEEPSLATE_BRICKS);
      b.set(1, -k, z, Material.DEEPSLATE_BRICKS);
      b.stair(0, -k, z, Material.DEEPSLATE_BRICK_STAIRS, Dir.NORTH, false);
      if (k % 4 == 0) {
        b.lantern(-1, -k + 3, z, LANTERN, true);
      }
    }
    // the gatehouse on the surface
    for (int x : new int[] {-3, 3}) {
      b.fill(x, 0, -11, x, 4, -11, wall);
      b.set(x, 5, -11, Material.CHISELED_DEEPSLATE);
    }
    b.fill(-3, 5, -11, 3, 5, -11, wall);
    b.stair(-2, 4, -11, Material.DEEPSLATE_BRICK_STAIRS, Dir.EAST, true);
    b.stair(2, 4, -11, Material.DEEPSLATE_BRICK_STAIRS, Dir.WEST, true);
    b.lantern(0, 4, -11, LANTERN, true);
    b.fill(-2, 0, -10, 2, 0, -7, wall);
    b.fill(-1, 1, -10, 1, 3, -7, Material.AIR);
    for (int i = 0; i < 6; i++) {
      b.set(r.nextInt(5) - 2, 1, -10 + r.nextInt(4), Material.COBWEB);
    }
    return b;
  }

  // ------------------------------------------------------------------ the shard lock vault

  /** A sealed treasure house: a plaza, a barred front, display plinths and a locked chest behind the bars. */
  public static Blueprint shardLockVault(Random r) {
    Blueprint b = new Blueprint();
    Supplier<Material> wall = dark(r);
    b.disc(0, 0, -1, 7.5, of(Material.POLISHED_DEEPSLATE));
    b.ring(0, 0, -1, 6.4, 7.5, of(Material.GILDED_BLACKSTONE));
    b.fill(-5, -1, -5, 5, -1, 5, wall);
    b.walls(-5, 0, -5, 5, 6, 5, wall);
    b.fill(-4, 0, -4, 4, 6, 4, Material.AIR);
    for (int y = 0; y <= 6; y += 2) { // carved bands
      b.walls(-5, y, -5, 5, y, 5, Material.CHISELED_POLISHED_BLACKSTONE);
    }
    b.fill(-5, 7, -5, 5, 7, 5, Material.POLISHED_BLACKSTONE_BRICK_SLAB);
    for (int x = -6; x <= 6; x++) { // eaves of stairs
      b.stair(x, 7, -6, Material.POLISHED_BLACKSTONE_BRICK_STAIRS, Dir.SOUTH, false);
      b.stair(x, 7, 6, Material.POLISHED_BLACKSTONE_BRICK_STAIRS, Dir.NORTH, false);
    }
    // the front: a barred door with a golden frame
    b.fill(-2, 0, -5, 2, 4, -5, Material.AIR);
    b.fill(-1, 0, -5, 1, 3, -5, Material.IRON_BARS);
    for (int y = 0; y <= 4; y++) {
      b.set(-2, y, -5, Material.GILDED_BLACKSTONE);
      b.set(2, y, -5, Material.GILDED_BLACKSTONE);
    }
    b.fill(-2, 4, -5, 2, 4, -5, Material.GILDED_BLACKSTONE);
    b.set(0, 5, -5, Material.CHISELED_DEEPSLATE);
    b.lantern(-3, 3, -6, LANTERN, false);
    b.lantern(3, 3, -6, LANTERN, false);
    b.fill(-3, 0, -6, -3, 2, -6, Material.POLISHED_BLACKSTONE_BRICK_WALL);
    b.fill(3, 0, -6, 3, 2, -6, Material.POLISHED_BLACKSTONE_BRICK_WALL);
    // inside: the locked chest on a plinth, displays of raw ore and crystal, light
    b.fill(-1, 0, -3, 1, 0, -3, Material.POLISHED_DEEPSLATE);
    b.put(0, 1, -3, Material.CHEST, "facing=south");
    b.mark(0, 1, -3, MarkerKind.MECHANIC);
    b.fill(-3, 0, 1, -3, 1, 3, Material.RAW_COPPER_BLOCK);
    b.fill(3, 0, 1, 3, 1, 3, Material.RAW_IRON_BLOCK);
    b.fill(-2, 0, 4, 2, 0, 4, Material.AMETHYST_BLOCK);
    b.set(0, 1, 4, Material.AMETHYST_CLUSTER);
    b.chain(-3, 4, 5, -3);
    b.lantern(-3, 3, -3, LANTERN, true);
    b.chain(3, 4, 5, -3);
    b.lantern(3, 3, -3, LANTERN, true);
    b.chain(0, 4, 5, 0);
    b.lantern(0, 3, 0, LANTERN, true);
    return b;
  }

  // ------------------------------------------------------------------ the ribcage

  /** A giant skeleton in a dune: a skull with glowing eyes and teeth, a spine, ribs, a pelvis and a hand. */
  public static Blueprint ribcageColossus(Random r) {
    Blueprint b = new Blueprint();
    for (int x = -10; x <= 10; x++) { // the mound of bone-white dust it lies in
      for (int z = -10; z <= 10; z++) {
        double d = Math.sqrt(x * x / 100.0 + z * z / 100.0);
        if (d <= 1.0) {
          b.set(x, -1, z, d > 0.78 ? Material.CALCITE : Material.SAND);
          if (d < 0.55 && r.nextDouble() < 0.4) {
            b.set(x, 0, z, Material.SAND);
          }
        }
      }
    }
    int[] ribZ = {-4, -2, 0, 2, 4, 6};
    for (int i = 0; i < ribZ.length; i++) {
      int z = ribZ[i];
      double rad = 6.0 - Math.abs(z - 1) * 0.35;
      int top = (int) Math.round(rad * 0.95);
      for (int step = 0; step <= 30; step++) {
        if (i == 3 && step > 20) {
          continue; // one rib is broken off
        }
        double angle = Math.PI * step / 30.0;
        int x = (int) Math.round(Math.cos(angle) * rad);
        int y = (int) Math.round(Math.sin(angle) * rad * 0.95);
        b.set(x, y, z, Material.BONE_BLOCK);
        if (step > 4 && step < 26 && step % 2 == 0) {
          b.set(x, y, z + 1, Material.BONE_BLOCK); // a thicker bone
        }
      }
      b.fill(0, Math.min(top, 5), z, 0, 5, z, Material.BONE_BLOCK);
    }
    b.fill(0, 5, -6, 0, 5, 8, Material.BONE_BLOCK); // the spine
    for (int z = -5; z <= 8; z += 2) {
      b.set(0, 6, z, Material.BONE_BLOCK);
      b.set(-1, 5, z, Material.BONE_BLOCK);
      b.set(1, 5, z, Material.BONE_BLOCK);
    }
    for (int z = 8; z <= 10; z++) { // the pelvis
      for (int step = 0; step <= 16; step++) {
        double angle = Math.PI * step / 16.0;
        b.set((int) Math.round(Math.cos(angle) * 3), (int) Math.round(Math.sin(angle) * 3), z, Material.BONE_BLOCK);
      }
    }
    // the skull, 5 wide, with sockets that glow and a row of teeth
    b.fill(-2, 1, -10, 2, 5, -6, Material.BONE_BLOCK);
    b.fill(-1, 1, -10, 1, 2, -9, Material.AIR);
    b.set(-1, 3, -10, Material.AIR);
    b.set(1, 3, -10, Material.AIR);
    b.lantern(-1, 3, -9, LANTERN, true);
    b.lantern(1, 3, -9, LANTERN, true);
    b.set(0, 2, -10, Material.BLACKSTONE);
    b.fill(-2, 0, -10, 2, 0, -6, Material.BONE_BLOCK); // the jaw
    for (int x = -2; x <= 2; x++) {
      b.put(x, 1, -10, Material.POINTED_DRIPSTONE, "vertical_direction=up,thickness=tip");
    }
    b.set(0, 6, -8, Material.BONE_BLOCK);
    // a hand reaching out of the sand, fingers spread
    for (int f = -2; f <= 2; f++) {
      b.fill(8 + Math.abs(f) / 2, 0, f * 2 - 1, 9, 0, f * 2 - 1, Material.BONE_BLOCK);
      b.set(9 + Math.abs(f) / 2, 1, f * 2 - 1, Material.BONE_BLOCK);
    }
    b.fill(9, 0, -2, 10, 1, 2, Material.BONE_BLOCK);
    b.set(0, -2, 1, Material.CHEST);
    b.mark(0, -2, 1, MarkerKind.CHEST_RARE);
    b.set(0, -2, 5, Material.CHEST);
    b.mark(0, -2, 5, MarkerKind.CHEST_COMMON);
    return b;
  }

  // ------------------------------------------------------------------ the observatory

  /** A domed observatory: a round study with an enchanting table, a spiral stair, a slit in a glass dome, a telescope. */
  public static Blueprint moonObservatory(Random r) {
    Blueprint b = new Blueprint();
    Supplier<Material> wall = old(r);
    b.disc(0, 0, -1, 8.4, wall);
    b.ring(0, 0, -1, 7.0, 8.4, of(Material.POLISHED_DEEPSLATE));
    for (int y = 0; y <= 8; y++) { // the round tower wall
      b.ring(0, 0, y, 5.0, 5.9, y % 4 == 3 ? of(Material.CHISELED_DEEPSLATE) : wall);
    }
    b.disc(0, 0, 0, 4.4, of(Material.POLISHED_DEEPSLATE)); // the study floor
    for (int y = 1; y <= 8; y++) {
      b.disc(0, 0, y, 4.4, of(Material.AIR));
    }
    b.fill(-1, 0, 5, 1, 2, 6, Material.AIR); // the door to the south
    for (int s = -1; s <= 1; s++) {
      b.stair(s, 0, 7, Material.DEEPSLATE_BRICK_STAIRS, Dir.NORTH, false);
    }
    for (int angle = 0; angle < 360; angle += 45) { // windows
      int x = (int) Math.round(Math.cos(Math.toRadians(angle)) * 5.4);
      int z = (int) Math.round(Math.sin(Math.toRadians(angle)) * 5.4);
      if (!(Math.abs(x) <= 1 && z > 4)) {
        b.fill(x, 2, z, x, 4, z, Material.GLASS_PANE);
      }
    }
    // the study: an enchanting table among shelves, a lectern and a chest
    b.set(0, 1, 0, Material.ENCHANTING_TABLE);
    for (int i = 0; i < 8; i++) {
      double ang = i * Math.PI / 4;
      int x = (int) Math.round(Math.cos(ang) * 2);
      int z = (int) Math.round(Math.sin(ang) * 2);
      b.fill(x, 1, z, x, 2, z, Material.BOOKSHELF);
    }
    b.put(3, 1, 3, Material.LECTERN, "facing=west");
    b.put(-3, 1, 3, Material.CHEST, "facing=east");
    b.mark(-3, 1, 3, MarkerKind.CHEST_RARE);
    b.lantern(0, 6, 0, LANTERN, true);
    b.chain(0, 7, 7, 0);
    // the stair along the wall: a step up every third tile, flat in between
    List<Step> path = ringPath(3);
    for (int i = 0; i < path.size(); i++) {
      Step s = path.get(i);
      int level = i / 3;
      if (i % 3 == 0) {
        b.stair(s.x(), level, s.z(), Material.DEEPSLATE_BRICK_STAIRS, s.dir(), false);
      } else {
        b.set(s.x(), level, s.z(), Material.POLISHED_DEEPSLATE);
      }
    }
    b.fill(-2, 7, -2, 2, 7, 2, Material.POLISHED_DEEPSLATE); // the floor under the dome
    b.set(0, 1, 0, Material.ENCHANTING_TABLE);
    for (int i = 0; i < 9; i++) { // a star map on that floor
      b.set(r.nextInt(5) - 2, 7, r.nextInt(5) - 2, r.nextBoolean() ? Material.LAPIS_BLOCK : Material.SEA_LANTERN);
    }
    // the dome: glass in rings, with a slit open to the sky
    for (int layer = 0; layer < 7; layer++) {
      double outer = 5.9 - layer * 0.85;
      double inner = outer - 1.1;
      for (int x = -6; x <= 6; x++) {
        for (int z = -6; z <= 6; z++) {
          double d = Math.sqrt(x * x + z * z);
          if (d <= outer && d > inner && !(Math.abs(x) <= 1 && layer >= 1)) {
            b.set(x, 9 + layer, z, layer % 3 == 0 ? Material.TINTED_GLASS : Material.GLASS);
          }
        }
      }
    }
    // the telescope: a copper tube on a tripod pointing through the slit
    b.fill(-2, 8, 1, -2, 8, 2, Material.OXIDIZED_COPPER);
    for (int i = 0; i < 5; i++) {
      b.set(i - 1, 9 + i, -i, Material.CUT_COPPER);
    }
    b.set(-1, 8, 0, Material.COPPER_BLOCK);
    b.put(0, 8, 2, Material.LECTERN, "facing=north");
    // the balcony round the tower
    b.ring(0, 0, 7, 6.0, 7.4, of(Material.POLISHED_DEEPSLATE));
    for (int i = 0; i < 24; i++) {
      double ang = i * Math.PI / 12;
      b.set((int) Math.round(Math.cos(ang) * 7.4), 8, (int) Math.round(Math.sin(ang) * 7.4), Material.POLISHED_BLACKSTONE_BRICK_WALL);
    }
    b.mark(0, 1, 0, MarkerKind.MECHANIC);
    return b;
  }
}

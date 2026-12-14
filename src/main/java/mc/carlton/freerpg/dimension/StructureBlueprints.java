package mc.carlton.freerpg.dimension;

import java.util.Random;
import java.util.function.Supplier;
import mc.carlton.freerpg.dimension.Blueprint.Dir;
import mc.carlton.freerpg.dimension.Blueprint.MarkerKind;
import org.bukkit.Material;

/**
 * Generates the Moonfall boss arena ({@link #moonArena(Random)}). The centre is (0, 0, 0), y = 0 is
 * the first block above the fighting floor (so y = -1 is the floor itself), and nothing reaches
 * further than {@link #MAX_RADIUS} blocks from the centre.
 */
public final class StructureBlueprints {

  /** Maximum horizontal reach from the centre (31x31 total footprint). */
  public static final int MAX_RADIUS = 15;

  private static final Material LANTERN = Material.SOUL_LANTERN;

  /** Eight symmetric octagonal pillar centres at exact distance 13 from (0, 0) (5-12-13). */
  private static final int[][] PILLARS = {
      {12, 5}, {5, 12}, {-5, 12}, {-12, 5},
      {-12, -5}, {-5, -12}, {5, -12}, {12, -5}
  };

  private StructureBlueprints() {
  }

  /** Weathered blackstone brick for walls, walkways and rims. */
  private static Supplier<Material> dark(Random r) {
    return () -> {
      double d = r.nextDouble();
      return d < 0.16 ? Material.CRACKED_POLISHED_BLACKSTONE_BRICKS
          : d < 0.24 ? Material.BLACKSTONE
          : Material.POLISHED_BLACKSTONE_BRICKS;
    };
  }

  /** Weathered deepslate tiles for alternating combat floor sectors. */
  private static Supplier<Material> tiles(Random r) {
    return () -> r.nextDouble() < 0.18 ? Material.CRACKED_DEEPSLATE_TILES : Material.DEEPSLATE_TILES;
  }

  private static Supplier<Material> of(Material m) {
    return () -> m;
  }

  /**
   * The Moonwarden boss arena: a 31x31 sunken circular lunar sanctum with a spacious carved
   * fighting floor, recessed arcane lighting, a stepped ritual dais with four soul braziers and the
   * crying-obsidian altar, a raised perimeter walkway with balustrade, four grand arched gateways,
   * and eight sculpted octagonal pillars linked by weathered overhead arches.
   */
  public static Blueprint moonArena(Random r) {
    Blueprint b = new Blueprint();
    Supplier<Material> stone = dark(r);
    Supplier<Material> tile = tiles(r);

    // ---------------------------------------------------------------- sub-floor & fighting floor
    b.disc(0, 0, -2, 14.6, of(Material.DEEPSLATE));
    b.disc(0, 0, -1, 14.6, stone);

    for (int x = -15; x <= 15; x++) {
      for (int z = -15; z <= 15; z++) {
        double d = Math.hypot(x, z);
        if (d <= 11.2) {
          // Spacious circular combat floor with moon-phase sectors and lunar compass inlays
          Material m;
          if (d > 10.3) {
            m = (Math.abs(x) + Math.abs(z)) % 2 == 0
                ? Material.CHISELED_POLISHED_BLACKSTONE : Material.POLISHED_BLACKSTONE;
          } else if (d > 3.5 && d <= 4.35) {
            m = (Math.abs(x) + Math.abs(z)) % 3 == 0
                ? Material.CALCITE : Material.GILDED_BLACKSTONE;
          } else if (x == 0 || z == 0) {
            m = Math.max(Math.abs(x), Math.abs(z)) % 2 == 0
                ? Material.CALCITE : Material.POLISHED_DEEPSLATE;
          } else if (Math.abs(x) == 1 || Math.abs(z) == 1) {
            m = Material.POLISHED_BLACKSTONE;
          } else if (Math.abs(x) == Math.abs(z)) {
            m = Math.abs(x) % 3 == 0 ? Material.GILDED_BLACKSTONE : Material.POLISHED_BLACKSTONE;
          } else {
            boolean sector = ((int) Math.floor((Math.atan2(z, x) + Math.PI) / (Math.PI / 4))) % 2 == 0;
            m = sector ? tile.get() : stone.get();
          }
          b.set(x, -1, z, m);
        } else if (d <= 12.1) {
          // Smooth slab step up to the raised perimeter walkway
          b.slab(x, 0, z, Material.POLISHED_BLACKSTONE_BRICK_SLAB, false);
        } else if (d <= 13.6) {
          // Raised perimeter walkway
          b.set(x, 0, z, (x + z) % 2 == 0 ? Material.DEEPSLATE_TILES : stone.get());
        } else if (d <= 14.6) {
          // Outer rim wall & low crenellated balustrade
          b.set(x, 0, z, stone.get());
          b.set(x, 1, z, stone.get());
          if ((Math.abs(x) + Math.abs(z)) % 2 == 0) {
            b.set(x, 2, z, Material.POLISHED_BLACKSTONE_BRICK_WALL);
          } else {
            b.slab(x, 2, z, Material.POLISHED_BLACKSTONE_BRICK_SLAB, false);
          }
        }
      }
    }

    // Recessed arcane floor lanterns at radius 7.5 between the compass spokes
    for (int i = 0; i < 8; i++) {
      double ang = i * Math.PI / 4.0 + Math.PI / 8.0;
      int lx = (int) Math.round(Math.cos(ang) * 7.5);
      int lz = (int) Math.round(Math.sin(ang) * 7.5);
      b.set(lx, -2, lz, Material.SEA_LANTERN);
      b.set(lx, -1, lz, Material.PURPLE_STAINED_GLASS);
    }

    // ---------------------------------------------------------------- central ritual dais & altar
    for (int x = -3; x <= 3; x++) {
      for (int z = -3; z <= 3; z++) {
        double d = Math.hypot(x, z);
        if (d <= 2.55) {
          Material m = (Math.abs(x) == 1 && Math.abs(z) == 1) ? Material.AMETHYST_BLOCK
              : (Math.abs(x) == 2 && z == 0) || (x == 0 && Math.abs(z) == 2)
                  ? Material.CHISELED_POLISHED_BLACKSTONE
              : Material.POLISHED_BLACKSTONE_BRICKS;
          b.set(x, 0, z, m);
        } else if (d <= 3.45) {
          b.slab(x, 0, z, Material.POLISHED_BLACKSTONE_BRICK_SLAB, false);
        }
      }
    }
    b.set(0, 0, 0, Material.GILDED_BLACKSTONE);
    b.set(0, 1, 0, Material.CRYING_OBSIDIAN); // the sole boss altar block
    b.set(0, 2, 0, Material.AIR);
    b.set(0, 3, 0, Material.AIR);

    // Four ornate corner braziers framing the altar on the diagonals
    for (int[] c : new int[][] {{2, 2}, {-2, 2}, {2, -2}, {-2, -2}}) {
      b.set(c[0], 0, c[1], Material.CHISELED_POLISHED_BLACKSTONE);
      b.set(c[0], 1, c[1], Material.POLISHED_BLACKSTONE_BRICK_WALL);
      b.set(c[0], 2, c[1], Material.SOUL_CAMPFIRE);
    }

    // ---------------------------------------------------------------- eight sculpted pillars
    // Two opposite-ish pillars are artistically weathered/ruined; six stand full height
    int brokenA = r.nextInt(4);
    int brokenB = brokenA + 4;
    boolean[] intact = new boolean[PILLARS.length];
    for (int i = 0; i < PILLARS.length; i++) {
      int px = PILLARS[i][0];
      int pz = PILLARS[i][1];
      boolean broken = (i == brokenA || i == brokenB);
      intact[i] = !broken;
      int height = broken ? 5 + r.nextInt(3) : 10;

      // Sculpted base plinth
      b.set(px, 0, pz, Material.POLISHED_BLACKSTONE_BRICKS);
      b.set(px, 1, pz, Material.CHISELED_POLISHED_BLACKSTONE);
      b.stair(px + 1, 1, pz, Material.POLISHED_BLACKSTONE_BRICK_STAIRS, Dir.WEST, false);
      b.stair(px - 1, 1, pz, Material.POLISHED_BLACKSTONE_BRICK_STAIRS, Dir.EAST, false);
      b.stair(px, 1, pz + 1, Material.POLISHED_BLACKSTONE_BRICK_STAIRS, Dir.NORTH, false);
      b.stair(px, 1, pz - 1, Material.POLISHED_BLACKSTONE_BRICK_STAIRS, Dir.SOUTH, false);

      // Column shaft with carved & lunar trim bands
      for (int y = 2; y <= height; y++) {
        Material m = y == 4 || y == 8 ? Material.CHISELED_POLISHED_BLACKSTONE
            : y == 6 ? Material.CALCITE
            : stone.get();
        b.set(px, y, pz, m);
      }

      if (broken) {
        // Jagged crumbled top
        b.slab(px, height + 1, pz, Material.POLISHED_BLACKSTONE_BRICK_SLAB, false);
      } else {
        // Flared capital with upside-down stairs, calcite crown, amethyst crystal and lantern
        b.set(px, 9, pz, Material.GILDED_BLACKSTONE);
        b.stair(px + 1, 9, pz, Material.POLISHED_BLACKSTONE_BRICK_STAIRS, Dir.WEST, true);
        b.stair(px - 1, 9, pz, Material.POLISHED_BLACKSTONE_BRICK_STAIRS, Dir.EAST, true);
        b.stair(px, 9, pz + 1, Material.POLISHED_BLACKSTONE_BRICK_STAIRS, Dir.NORTH, true);
        b.stair(px, 9, pz - 1, Material.POLISHED_BLACKSTONE_BRICK_STAIRS, Dir.SOUTH, true);
        b.set(px, 10, pz, Material.CALCITE);
        b.slab(px + 1, 10, pz, Material.POLISHED_BLACKSTONE_BRICK_SLAB, false);
        b.slab(px - 1, 10, pz, Material.POLISHED_BLACKSTONE_BRICK_SLAB, false);
        b.slab(px, 10, pz + 1, Material.POLISHED_BLACKSTONE_BRICK_SLAB, false);
        b.slab(px, 10, pz - 1, Material.POLISHED_BLACKSTONE_BRICK_SLAB, false);
        b.set(px, 11, pz, Material.AMETHYST_BLOCK);
        b.lantern(px, 12, pz, LANTERN, false);

        // Inward hanging soul lantern on a chain
        int ix = px - Integer.signum(px);
        int iz = pz - Integer.signum(pz);
        b.set(ix, 9, iz, Material.POLISHED_BLACKSTONE_BRICK_WALL);
        b.chain(ix, 7, 8, iz);
        b.lantern(ix, 6, iz, LANTERN, true);
      }
    }

    // ---------------------------------------------------------------- overhead arches between diagonal pillar pairs
    // Connects the 4 diagonal spans (0-1, 2-3, 4-5, 6-7) above the rim, leaving cardinal gates open
    for (int pair = 0; pair < 4; pair++) {
      int a = pair * 2;
      int c = pair * 2 + 1;
      int ax = PILLARS[a][0];
      int az = PILLARS[a][1];
      int cx = PILLARS[c][0];
      int cz = PILLARS[c][1];
      int steps = 10;
      for (int s = 1; s < steps; s++) {
        double t = s / (double) steps;
        // If one side is broken, let the arch trail off cleanly on that half
        if (!intact[a] && t < 0.55) {
          continue;
        }
        if (!intact[c] && t > 0.45) {
          continue;
        }
        int x = (int) Math.round(ax + (cx - ax) * t);
        int z = (int) Math.round(az + (cz - az) * t);
        // Curve slightly outward onto the circle of radius 13 and rise gently at the crown
        double d = Math.hypot(x, z);
        if (d > 0.1) {
          x = (int) Math.round(x * (13.0 / d));
          z = (int) Math.round(z * (13.0 / d));
        }
        int archY = (s >= 3 && s <= 7) ? 11 : 10;
        b.set(x, archY, z, s == 5 ? Material.CALCITE : stone.get());
        if (s == 5 && intact[a] && intact[c]) {
          b.chain(x, 8, 10, z);
          b.lantern(x, 7, z, LANTERN, true);
        }
      }
    }

    // ---------------------------------------------------------------- subtle amethyst crystal clusters along diagonal rim
    for (int[] c : new int[][] {{9, 9}, {-9, 9}, {9, -9}, {-9, -9}}) {
      b.set(c[0], 0, c[1], Material.AMETHYST_BLOCK);
      b.set(c[0], 1, c[1], Material.AMETHYST_CLUSTER);
    }

    // ---------------------------------------------------------------- four grand cardinal gateways
    for (Dir dir : Dir.values()) {
      Dir side = dir.left();
      // Clear a 5-wide opening through the rim wall and lay the grand stairway
      for (int w = -2; w <= 2; w++) {
        for (int s = 11; s <= 15; s++) {
          int gx = dir.dx * s + side.dx * w;
          int gz = dir.dz * s + side.dz * w;
          for (int y = 0; y <= 6; y++) {
            b.set(gx, y, gz, Material.AIR);
          }
          b.set(gx, -2, gz, Material.DEEPSLATE);
          b.set(gx, -1, gz, Material.POLISHED_BLACKSTONE_BRICKS);
          if (Math.abs(w) <= 1) {
            if (s == 11) {
              b.slab(gx, 0, gz, Material.POLISHED_BLACKSTONE_BRICK_SLAB, false);
            } else if (s <= 14) {
              b.set(gx, 0, gz, w == 0 ? Material.CALCITE : Material.POLISHED_BLACKSTONE);
            } else {
              b.stair(gx, 0, gz, Material.POLISHED_BLACKSTONE_BRICK_STAIRS, dir.opposite(), false);
            }
          }
        }
      }
      // Twin gateposts at s = 14, w = ±2, bridged by a carved arch lintel
      for (int w : new int[] {-2, 2}) {
        int px = dir.dx * 14 + side.dx * w;
        int pz = dir.dz * 14 + side.dz * w;
        b.set(px, 0, pz, Material.POLISHED_BLACKSTONE_BRICKS);
        b.set(px, 1, pz, Material.CHISELED_POLISHED_BLACKSTONE);
        b.set(px, 2, pz, stone.get());
        b.set(px, 3, pz, stone.get());
        b.set(px, 4, pz, Material.CHISELED_POLISHED_BLACKSTONE);
        b.set(px, 5, pz, Material.POLISHED_BLACKSTONE_BRICKS);
        b.set(px, 6, pz, Material.CALCITE);
        b.lantern(px, 7, pz, LANTERN, false);
      }
      // Arch curve and keystone spanning the 3-wide doorway
      int lx1 = dir.dx * 14 + side.dx;
      int lz1 = dir.dz * 14 + side.dz;
      int lx2 = dir.dx * 14 - side.dx;
      int lz2 = dir.dz * 14 - side.dz;
      int kx = dir.dx * 14;
      int kz = dir.dz * 14;
      b.stair(lx1, 5, lz1, Material.POLISHED_BLACKSTONE_BRICK_STAIRS, side, true);
      b.stair(lx2, 5, lz2, Material.POLISHED_BLACKSTONE_BRICK_STAIRS, side.opposite(), true);
      b.set(lx1, 6, lz1, Material.POLISHED_BLACKSTONE_BRICKS);
      b.set(lx2, 6, lz2, Material.POLISHED_BLACKSTONE_BRICKS);
      b.set(kx, 6, kz, Material.CHISELED_POLISHED_BLACKSTONE);
      b.slab(kx, 7, kz, Material.POLISHED_BLACKSTONE_BRICK_SLAB, false);
      b.lantern(kx, 5, kz, LANTERN, true);
    }

    b.mark(0, 1, 0, MarkerKind.MECHANIC);
    return b;
  }
}

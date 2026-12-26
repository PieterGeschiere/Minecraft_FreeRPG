package mc.carlton.freerpg.dimension;

import java.util.ArrayList;
import java.util.List;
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

  /** Eight symmetric octagonal pillar centres at exact distance 13 from (0, 0) (5-12-13). */
  private static final int[][] PILLARS = {
      {12, 5}, {5, 12}, {-5, 12}, {-12, 5},
      {-12, -5}, {-5, -12}, {5, -12}, {12, -5}
  };

  private StructureBlueprints() {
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
    return moonArena(r, ArenaStyle.SHATTERED);
  }

  static Blueprint moonArena(Random r, ArenaStyle style) {
    Blueprint b = new Blueprint();
    Supplier<Material> stone = style.bricks(r);
    Supplier<Material> tile = style.tiles(r);

    // ---------------------------------------------------------------- sub-floor & fighting floor
    b.disc(0, 0, -2, 14.6, of(style.foundation));
    b.disc(0, 0, -1, 14.6, stone);

    for (int x = -15; x <= 15; x++) {
      for (int z = -15; z <= 15; z++) {
        double d = Math.hypot(x, z);
        if (d <= 11.2) {
          // Spacious circular combat floor with moon-phase sectors and lunar compass inlays
          Material m;
          if (d > 10.3) {
            m = (Math.abs(x) + Math.abs(z)) % 2 == 0
                ? style.chiseled : style.polished;
          } else if (d > 3.5 && d <= 4.35) {
            m = (Math.abs(x) + Math.abs(z)) % 3 == 0
                ? style.trim : Material.GILDED_BLACKSTONE;
          } else if (x == 0 || z == 0) {
            m = Math.max(Math.abs(x), Math.abs(z)) % 2 == 0
                ? style.trim : style.polished;
          } else if (Math.abs(x) == 1 || Math.abs(z) == 1) {
            m = style.polished;
          } else if (Math.abs(x) == Math.abs(z)) {
            m = Math.abs(x) % 3 == 0 ? Material.GILDED_BLACKSTONE : style.polished;
          } else {
            boolean sector = ((int) Math.floor((Math.atan2(z, x) + Math.PI) / (Math.PI / 4))) % 2 == 0;
            m = sector ? tile.get() : stone.get();
          }
          b.set(x, -1, z, m);
        } else if (d <= 12.1) {
          // Smooth slab step up to the raised perimeter walkway
          b.slab(x, 0, z, style.slab, false);
        } else if (d <= 13.6) {
          // Raised perimeter walkway
          b.set(x, 0, z, (x + z) % 2 == 0 ? style.floor : stone.get());
        } else if (d <= 14.6) {
          // Outer rim wall & low crenellated balustrade
          b.set(x, 0, z, stone.get());
          b.set(x, 1, z, stone.get());
          if ((Math.abs(x) + Math.abs(z)) % 2 == 0) {
            b.set(x, 2, z, style.wall);
          } else {
            b.slab(x, 2, z, style.slab, false);
          }
        }
      }
    }

    // Recessed arcane floor lanterns at radius 7.5 between the compass spokes
    for (int i = 0; i < 8; i++) {
      double ang = i * Math.PI / 4.0 + Math.PI / 8.0;
      int lx = (int) Math.round(Math.cos(ang) * 7.5);
      int lz = (int) Math.round(Math.sin(ang) * 7.5);
      lamp(b, lx, lz, style);
    }
    // and eight closer to the dais, on the spokes and the diagonals
    for (int[] c : new int[][] {{6, 0}, {-6, 0}, {0, 6}, {0, -6}, {5, 5}, {-5, 5}, {5, -5}, {-5, -5}}) {
      lamp(b, c[0], c[1], style);
    }

    // ---------------------------------------------------------------- central ritual dais & altar
    for (int x = -3; x <= 3; x++) {
      for (int z = -3; z <= 3; z++) {
        double d = Math.hypot(x, z);
        if (d <= 2.55) {
          Material m = (Math.abs(x) == 1 && Math.abs(z) == 1) ? style.gem
              : (Math.abs(x) == 2 && z == 0) || (x == 0 && Math.abs(z) == 2)
                  ? style.chiseled
              : style.brick;
          b.set(x, 0, z, m);
        } else if (d <= 3.45) {
          b.slab(x, 0, z, style.slab, false);
        }
      }
    }
    b.set(0, 0, 0, Material.GILDED_BLACKSTONE);
    b.set(0, 1, 0, Material.CRYING_OBSIDIAN); // the sole boss altar block
    b.set(0, 2, 0, Material.AIR);
    b.set(0, 3, 0, Material.AIR);

    // Four ornate corner braziers framing the altar on the diagonals
    for (int[] c : new int[][] {{2, 2}, {-2, 2}, {2, -2}, {-2, -2}}) {
      b.set(c[0], 0, c[1], style.chiseled);
      b.set(c[0], 1, c[1], style.wall);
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
      b.set(px, 0, pz, style.brick);
      b.set(px, 1, pz, style.chiseled);
      b.stair(px + 1, 1, pz, style.stairs, Dir.WEST, false);
      b.stair(px - 1, 1, pz, style.stairs, Dir.EAST, false);
      b.stair(px, 1, pz + 1, style.stairs, Dir.NORTH, false);
      b.stair(px, 1, pz - 1, style.stairs, Dir.SOUTH, false);

      // Column shaft with carved & lunar trim bands
      for (int y = 2; y <= height; y++) {
        Material m = y == 4 || y == 8 ? style.chiseled
            : y == 6 ? style.trim
            : stone.get();
        b.set(px, y, pz, m);
      }

      if (broken) {
        // Jagged crumbled top
        b.slab(px, height + 1, pz, style.slab, false);
      } else {
        // Flared capital with upside-down stairs, calcite crown, amethyst crystal and lantern
        b.set(px, 9, pz, Material.GILDED_BLACKSTONE);
        b.stair(px + 1, 9, pz, style.stairs, Dir.WEST, true);
        b.stair(px - 1, 9, pz, style.stairs, Dir.EAST, true);
        b.stair(px, 9, pz + 1, style.stairs, Dir.NORTH, true);
        b.stair(px, 9, pz - 1, style.stairs, Dir.SOUTH, true);
        b.set(px, 10, pz, style.trim);
        b.slab(px + 1, 10, pz, style.slab, false);
        b.slab(px - 1, 10, pz, style.slab, false);
        b.slab(px, 10, pz + 1, style.slab, false);
        b.slab(px, 10, pz - 1, style.slab, false);
        b.set(px, 11, pz, style.crown);
        b.lantern(px, 12, pz, style.lantern, false);

        // Inward hanging soul lantern on a chain
        int ix = px - Integer.signum(px);
        int iz = pz - Integer.signum(pz);
        b.set(ix, 9, iz, style.wall);
        b.chain(ix, 7, 8, iz);
        b.lantern(ix, 6, iz, style.lantern, true);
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
      List<int[]> arch = arch(ax, az, cx, cz);
      int keystone = arch.size() / 2;
      for (int i = 0; i < arch.size(); i++) {
        // next to a broken pillar only the piece that the other pillar carries is left
        if (!intact[a] && i <= keystone || !intact[c] && i >= keystone) {
          continue;
        }
        int[] p = arch.get(i);
        b.set(p[0], p[1], p[2], i == keystone ? style.trim : stone.get());
        if (i == keystone) {
          b.chain(p[0], 8, p[1] - 1, p[2]);
          b.lantern(p[0], 7, p[2], style.lantern, true);
        }
      }
    }

    // ---------------------------------------------------------------- subtle amethyst crystal clusters along diagonal rim
    for (int[] c : new int[][] {{9, 9}, {-9, 9}, {9, -9}, {-9, -9}}) {
      b.set(c[0], 0, c[1], style.crown);
      b.set(c[0], 1, c[1], style.rimTop);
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
          b.set(gx, -2, gz, style.foundation);
          b.set(gx, -1, gz, style.brick);
          if (Math.abs(w) <= 1) {
            if (s == 11) {
              b.slab(gx, 0, gz, style.slab, false);
            } else if (s <= 14) {
              b.set(gx, 0, gz, w == 0 ? style.trim : style.polished);
            } else {
              b.stair(gx, 0, gz, style.stairs, dir.opposite(), false);
            }
          }
        }
      }
      // Twin gateposts at s = 14, w = ±2, bridged by a carved arch lintel
      for (int w : new int[] {-2, 2}) {
        int px = dir.dx * 14 + side.dx * w;
        int pz = dir.dz * 14 + side.dz * w;
        b.set(px, 0, pz, style.brick);
        b.set(px, 1, pz, style.chiseled);
        b.set(px, 2, pz, stone.get());
        b.set(px, 3, pz, stone.get());
        b.set(px, 4, pz, style.chiseled);
        b.set(px, 5, pz, style.brick);
        b.set(px, 6, pz, style.trim);
        b.lantern(px, 7, pz, style.lantern, false);
      }
      // Arch curve and keystone spanning the 3-wide doorway
      int lx1 = dir.dx * 14 + side.dx;
      int lz1 = dir.dz * 14 + side.dz;
      int lx2 = dir.dx * 14 - side.dx;
      int lz2 = dir.dz * 14 - side.dz;
      int kx = dir.dx * 14;
      int kz = dir.dz * 14;
      b.stair(lx1, 5, lz1, style.stairs, side, true);
      b.stair(lx2, 5, lz2, style.stairs, side.opposite(), true);
      b.set(lx1, 6, lz1, style.brick);
      b.set(lx2, 6, lz2, style.brick);
      b.set(kx, 6, kz, style.chiseled);
      b.slab(kx, 7, kz, style.slab, false);
      b.lantern(kx, 5, kz, style.lantern, true);
    }

    b.mark(0, 1, 0, MarkerKind.MECHANIC);
    return b;
  }

  /** A light under coloured glass in the floor. */
  private static void lamp(Blueprint b, int x, int z, ArenaStyle style) {
    b.set(x, -2, z, Material.SEA_LANTERN);
    b.set(x, -1, z, style.glass);
  }

  /**
   * The blocks of an arch between two pillars, along the circle of radius 13 and a block higher in the
   * middle. Every block shares a side with the next, so no piece looks as if it floats.
   */
  static List<int[]> arch(int ax, int az, int cx, int cz) {
    List<int[]> path = new ArrayList<>();
    int[] last = {ax, 10, az};
    int steps = 40;
    for (int s = 1; s <= steps; s++) {
      double t = s / (double) steps;
      double x = ax + (cx - ax) * t;
      double z = az + (cz - az) * t;
      double d = Math.hypot(x, z);
      int[] next = {(int) Math.round(x * 13.0 / d), t > 0.25 && t < 0.75 ? 11 : 10,
          (int) Math.round(z * 13.0 / d)};
      for (int axis : new int[] {1, 0, 2}) {
        if (last[axis] != next[axis]) {
          last = last.clone();
          last[axis] = next[axis];
          path.add(last);
        }
      }
    }
    // the last blocks are the pillar itself
    path.removeIf(p -> p[0] == cx && p[2] == cz || p[0] == ax && p[2] == az);
    return path;
  }
}

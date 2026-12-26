package mc.carlton.freerpg.dimension;

import java.util.Random;
import java.util.function.Supplier;
import mc.carlton.freerpg.dimension.Blueprint.Dir;
import mc.carlton.freerpg.dimension.Blueprint.MarkerKind;
import org.bukkit.Material;

/**
 * The small ruins of the biomes without a boss arena, each with one loot chest (the
 * {@link MarkerKind#CHEST} marker). Same layout rules as {@link StructureBlueprints}: y = 0 is the
 * first block above the ground.
 */
final class RuinBlueprints {

  /** Nothing in a ruin is further than this from its centre. */
  static final int MAX_RADIUS = 6;

  private RuinBlueprints() {
  }

  private static Supplier<Material> brick(Random r) {
    return () -> {
      double d = r.nextDouble();
      return d < 0.3 ? Material.CRACKED_DEEPSLATE_BRICKS
          : d < 0.45 ? Material.COBBLED_DEEPSLATE : Material.DEEPSLATE_BRICKS;
    };
  }

  private static void chest(Blueprint b, int x, int y, int z, Dir facing) {
    b.put(x, y, z, Material.CHEST, "facing=" + facing.id());
    b.set(x, y + 1, z, Material.AIR); // a chest under a solid block does not open
    b.mark(x, y, z, MarkerKind.CHEST);
  }

  /**
   * A round watchtower that lost its top; the chest is inside, across from the doorway. Lamps beside
   * the door, a pale band and a crystal on the highest wall show it from far away.
   */
  static Blueprint tower(Random r) {
    Blueprint b = new Blueprint();
    Supplier<Material> brick = brick(r);
    b.disc(0, 0, -1, 4.5, brick);
    int low = 4 + r.nextInt(2);
    double tilt = r.nextDouble() * Math.PI * 2;
    int[] highest = null;
    for (int x = -4; x <= 4; x++) {
      for (int z = -4; z <= 4; z++) {
        double d = Math.hypot(x, z);
        if (d <= 3.4 || d > 4.5) {
          continue;
        }
        // the wall is highest on one side and crumbles towards the other
        double side = (Math.cos(Math.atan2(z, x) - tilt) + 1) / 2;
        int height = low + (int) Math.round(side * 5) - r.nextInt(2);
        if (z == 4) {
          height = Math.max(height, 5); // the front carries the arch of the door
        }
        for (int y = 0; y < height; y++) {
          b.set(x, y, z, y == 3 ? Material.CALCITE : brick.get());
        }
        if (highest == null || height > highest[1]) {
          highest = new int[] {x, height, z};
        }
        if (r.nextInt(3) == 0) {
          b.slab(x, height, z, Material.DEEPSLATE_BRICK_SLAB, false);
        }
      }
    }
    b.set(highest[0], highest[1], highest[2], Material.AMETHYST_BLOCK);
    b.lantern(highest[0], highest[1] + 1, highest[2], Material.SOUL_LANTERN, false);
    for (int x = -1; x <= 1; x++) { // the doorway to the south
      for (int y = 0; y <= (x == 0 ? 2 : 1); y++) {
        b.set(x, y, 4, Material.AIR);
      }
    }
    b.set(0, 3, 4, Material.CHISELED_DEEPSLATE);
    for (int x : new int[] {-2, 2}) { // a lamp on both sides of it
      b.set(x, 2, 5, Material.DEEPSLATE_BRICK_WALL);
      b.lantern(x, 1, 5, Material.SOUL_LANTERN, true);
    }
    for (int[] c : new int[][] {{0, 0}, {2, 2}, {-2, 2}}) { // lights in the floor
      b.set(c[0], -2, c[1], Material.SEA_LANTERN);
      b.set(c[0], -1, c[1], Material.PURPLE_STAINED_GLASS);
    }
    b.set(-2, 0, -1, Material.AMETHYST_BLOCK);
    b.set(-2, 1, -1, Material.AMETHYST_CLUSTER);
    b.set(2, 0, 1, Material.COBWEB);
    b.lantern(2, 0, -1, Material.SOUL_LANTERN, false);
    chest(b, 0, 0, -2, Dir.SOUTH);
    return b;
  }

  /** Two pillars of a gate that fell apart; the chest is between the rubble. */
  static Blueprint gate(Random r) {
    Blueprint b = new Blueprint();
    Supplier<Material> brick = brick(r);
    b.disc(0, 0, -1, 4.5, brick);
    int broken = r.nextBoolean() ? 1 : -1;
    for (int side : new int[] {-1, 1}) {
      int height = side == broken ? 3 + r.nextInt(2) : 7;
      for (int y = 0; y < height; y++) {
        b.set(3 * side, y, 0, y == 3 ? Material.CALCITE : brick.get());
        if (y < 2) {
          b.set(4 * side, y, 0, brick.get());
        }
      }
    }
    // what is left of the arch hangs on the standing pillar
    int stands = -broken;
    b.set(3 * stands, 7, 0, Material.CHISELED_DEEPSLATE);
    b.set(2 * stands, 7, 0, brick.get());
    b.stair(stands, 7, 0, Material.DEEPSLATE_BRICK_STAIRS, stands > 0 ? Dir.EAST : Dir.WEST, true);
    b.chain(2 * stands, 5, 6, 0);
    b.lantern(2 * stands, 4, 0, Material.SOUL_LANTERN, true);
    for (int i = 0; i < 6; i++) {
      int x = r.nextInt(7) - 3;
      int z = (r.nextBoolean() ? 1 : -1) * (2 + r.nextInt(2));
      if (r.nextBoolean()) {
        b.set(x, 0, z, brick.get());
      } else {
        b.slab(x, 0, z, Material.DEEPSLATE_BRICK_SLAB, false);
      }
    }
    b.set(0, 0, 1, Material.AIR); // the way to the chest stays free
    chest(b, 0, 0, 0, Dir.SOUTH);
    return b;
  }

  /** A sunken moon altar behind low walls. */
  static Blueprint shrine(Random r) {
    Blueprint b = new Blueprint();
    Supplier<Material> brick = brick(r);
    b.fill(-4, -1, -4, 4, -1, 4, brick);
    for (int i = -4; i <= 4; i++) {
      for (int[] c : new int[][] {{i, -4}, {i, 4}, {-4, i}, {4, i}}) {
        boolean corner = Math.abs(c[0]) == 4 && Math.abs(c[1]) == 4;
        boolean door = Math.abs(i) <= 1;
        if (corner) {
          for (int y = 0; y < 4; y++) {
            b.set(c[0], y, c[1], y == 2 ? Material.CALCITE : brick.get());
          }
          b.lantern(c[0], 4, c[1], Material.SOUL_LANTERN, false);
        } else if (!door && r.nextInt(5) > 0) {
          b.set(c[0], 0, c[1], brick.get());
          if (r.nextInt(3) == 0) {
            b.slab(c[0], 1, c[1], Material.DEEPSLATE_BRICK_SLAB, false);
          }
        }
      }
    }
    for (int x = -1; x <= 1; x++) {
      for (int z = -1; z <= 1; z++) {
        b.set(x, -1, z, (x + z) % 2 == 0 ? Material.CALCITE : Material.AMETHYST_BLOCK);
      }
    }
    b.set(-2, 0, -2, Material.AMETHYST_BLOCK);
    b.set(-2, 1, -2, Material.AMETHYST_CLUSTER);
    b.set(2, 0, 2, Material.RESIN_BLOCK);
    chest(b, 0, 0, 0, Dir.SOUTH);
    return b;
  }
}

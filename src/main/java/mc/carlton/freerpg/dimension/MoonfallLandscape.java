package mc.carlton.freerpg.dimension;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;

/**
 * Fits the land around a new structure: trees that would hide it are taken away whole, and the ground
 * around it becomes a slope, so it neither stands on a bare column nor lies in a pit.
 */
final class MoonfallLandscape {

  /** Land this much higher than the floor is a cliff; it stays. */
  private static final int MAX_CUT = 20;
  /** Land this much lower than the floor is too deep to fill. */
  private static final int MAX_FILL = 26;
  /** Half the width of the even path in front of a gate. */
  private static final int PATH = 2;

  /** The measures of one kind of structure, in blocks from its centre. */
  record Shape(double edge, int pathStart, int slopeWidth, int treeRadius) {
    /** Nothing further than this is changed. */
    int reach() {
      return Math.max((int) Math.ceil(edge) + slopeWidth, treeRadius + CANOPY + 1);
    }
  }

  /** How far leaves reach from their trunk. */
  private static final int CANOPY = 6;

  static final Shape ARENA = new Shape(14.6, 15, 9, 17);
  static final Shape RUIN = new Shape(4.6, 4, 5, 9);
  static final Shape LANDING = new Shape(7.6, 7, 7, 13);

  private MoonfallLandscape() {
  }

  static Shape shape(StructureType type) {
    return type.isArena() ? ARENA : RUIN;
  }

  /**
   * How much the ground may differ from the floor at this place (relative to the centre): one block
   * per step in front of a gate, so stairs fit, and steeper the further away it is elsewhere.
   */
  static int allowedStep(Shape shape, int dx, int dz) {
    int along = Math.max(Math.abs(dx), Math.abs(dz));
    if (Math.min(Math.abs(dx), Math.abs(dz)) <= PATH) {
      return Math.max(0, along - shape.pathStart());
    }
    double out = Math.max(0, Math.hypot(dx, dz) - shape.edge());
    double uneven = Math.floorMod(dx * 7 + dz * 13 + dx * dz, 5) / 5.0;
    return (int) Math.floor(out + out * out * 0.12 + uneven);
  }

  /** The new height of a column: the old one when the slope allows it. */
  static int slope(int land, int base, int step) {
    return Math.max(base - step, Math.min(base + step, land));
  }

  /** Changes the land and returns where blocks were taken away (for {@link #tidy}). */
  static Set<Pos> fit(World world, Shape shape, int x, int z, int base) {
    Set<Pos> removed = new HashSet<>();
    fellTrees(world, shape, x, z, base, removed);
    int reach = (int) Math.ceil(shape.edge()) + shape.slopeWidth();
    for (int dx = -reach; dx <= reach; dx++) {
      for (int dz = -reach; dz <= reach; dz++) {
        double distance = Math.hypot(dx, dz);
        if (distance > shape.edge() && distance <= shape.edge() + shape.slopeWidth()) {
          grade(world, x + dx, z + dz, base, allowedStep(shape, dx, dz), removed);
        }
      }
    }
    return removed;
  }

  /**
   * Makes a block air. Skulls and sculk of a new chunk keep data that the server only reads when it is
   * asked for; without that it warns about data without a block later.
   */
  static void empty(Block block) {
    Material type = block.getType();
    if (type.isAir()) {
      return;
    }
    if (hasData(type.name())) {
      block.getState();
    }
    block.setType(Material.AIR, false);
  }

  static boolean hasData(String name) {
    return name.endsWith("_SKULL") || name.endsWith("_HEAD") || name.startsWith("SCULK_")
        || name.equals("CHEST") || name.equals("SPAWNER");
  }

  /** A piece of at most this many blocks that lost its hold is taken away. */
  private static final int MAX_LOOSE = 120;

  /**
   * Takes away small pieces that hang in the air because their neighbours were removed: half a crown, a
   * vine, a corner of a rock. Natural floating rocks that were not touched stay.
   *
   * @param reach nothing further from (x, z) is looked at; what goes on there counts as held
   */
  static void tidy(World world, int x, int z, int reach, Set<Pos> removed) {
    Set<Pos> held = new HashSet<>();
    for (Pos gone : removed) {
      for (int dx = -1; dx <= 1; dx++) {
        for (int dy = -1; dy <= 1; dy++) {
          for (int dz = -1; dz <= 1; dz++) {
            Pos start = new Pos(gone.x() + dx, gone.y() + dy, gone.z() + dz);
            if (!held.contains(start) && isPiece(world, start)) {
              Set<Pos> piece = piece(world, start, x, z, reach, held);
              for (Pos pos : piece) {
                empty(world.getBlockAt(pos.x(), pos.y(), pos.z()));
              }
            }
          }
        }
      }
    }
  }

  /** The loose piece this block belongs to; empty (and remembered as held) when it is part of the land. */
  private static Set<Pos> piece(World world, Pos start, int x, int z, int reach, Set<Pos> held) {
    Set<Pos> piece = new HashSet<>();
    ArrayDeque<Pos> open = new ArrayDeque<>();
    piece.add(start);
    open.add(start);
    while (!open.isEmpty()) {
      Pos pos = open.poll();
      if (piece.size() > MAX_LOOSE || Math.abs(pos.x() - x) >= reach || Math.abs(pos.z() - z) >= reach) {
        held.addAll(piece);
        return Set.of();
      }
      for (int dx = -1; dx <= 1; dx++) {
        for (int dy = -1; dy <= 1; dy++) {
          for (int dz = -1; dz <= 1; dz++) {
            Pos next = new Pos(pos.x() + dx, pos.y() + dy, pos.z() + dz);
            if (held.contains(next)) {
              held.addAll(piece);
              return Set.of();
            }
            if (!piece.contains(next) && isPiece(world, next)) {
              piece.add(next);
              open.add(next);
            }
          }
        }
      }
    }
    return piece;
  }

  private static boolean isPiece(World world, Pos pos) {
    if (pos.y() < world.getMinHeight() || pos.y() >= world.getMaxHeight()) {
      return false;
    }
    Block block = world.getBlockAt(pos.x(), pos.y(), pos.z());
    return !block.getType().isAir() && !block.isLiquid();
  }

  private static void grade(World world, int x, int z, int base, int step,
      Set<Pos> removed) {
    int top = Math.min(world.getMaxHeight() - 1, base + MAX_CUT);
    if (isGround(world.getBlockAt(x, top, z))) {
      return;
    }
    int land = top;
    int bottom = Math.max(world.getMinHeight(), base - MAX_FILL);
    while (land > bottom && !isGround(world.getBlockAt(x, land, z))) {
      land--;
    }
    if (land <= bottom || world.getBlockAt(x, land + 1, z).isLiquid()) {
      return;
    }
    int target = slope(land, base, step);
    if (target == land) {
      return;
    }
    Material surface = world.getBlockAt(x, land, z).getType();
    Material below = world.getBlockAt(x, land - 1, z).getType();
    if (!surface.isOccluding()) {
      surface = below.isOccluding() ? below : Material.DEEPSLATE;
    }
    if (!below.isOccluding()) {
      below = surface;
    }
    for (int y = land + 1; y < target; y++) {
      Block filled = world.getBlockAt(x, y, z);
      empty(filled);
      filled.setType(below, false);
    }
    for (int y = target + 1; y <= land; y++) {
      empty(world.getBlockAt(x, y, z));
      removed.add(new Pos(x, y, z));
    }
    Block at = world.getBlockAt(x, target, z);
    if (target > land || at.getType().isSolid()) {
      empty(at);
      at.setType(surface, false);
    }
    // plants that lost their ground, also the upper half of tall ones
    for (int y = Math.max(land, target) + 1; y <= Math.max(land, target) + 2
        && y < world.getMaxHeight(); y++) {
      Block plant = world.getBlockAt(x, y, z);
      if (!plant.getType().isSolid() && !plant.isLiquid()) {
        empty(plant);
      }
    }
  }

  private static boolean isGround(Block block) {
    return block.getType().isSolid() && !MoonfallStructures.isTree(block.getType().name());
  }

  // ------------------------------------------------------------------ trees

  record Pos(int x, int y, int z) {
  }

  static boolean isLog(String name) {
    return name.endsWith("_LOG") || name.endsWith("_STEM");
  }

  /** Blocks that hang from leaves. */
  static boolean hangs(String name) {
    return name.contains("VINE") || name.equals("PALE_HANGING_MOSS") || name.equals("HANGING_ROOTS")
        || name.equals("SPORE_BLOSSOM") || name.equals("GLOW_LICHEN");
  }

  /** Amber trees carry resin blocks and the red trees wart blocks, which also lie on the ground. */
  private static boolean isCanopy(World world, Block block) {
    String name = block.getType().name();
    if (name.equals("RESIN_BLOCK") || name.equals("NETHER_WART_BLOCK")) {
      return isFloating(world, block);
    }
    return MoonfallStructures.isTree(name) && !isLog(name);
  }

  /** Whether there is air a few blocks below, as under the crown of a tree. */
  static boolean isFloating(World world, Block block) {
    for (int d = 1; d <= 5 && block.getY() - d > world.getMinHeight(); d++) {
      if (!world.getBlockAt(block.getX(), block.getY() - d, block.getZ()).getType().isSolid()) {
        return true;
      }
    }
    return false;
  }

  /** Removes every tree with its trunk near the structure, leaves included; others stay whole. */
  private static void fellTrees(World world, Shape shape, int x, int z, int base,
      Set<Pos> removed) {
    int reach = shape.treeRadius() + CANOPY + 1;
    int bottom = Math.max(world.getMinHeight() + 1, base - 14);
    int top = Math.min(world.getMaxHeight() - 1, base + 40);
    Set<Pos> logs = new HashSet<>();
    ArrayDeque<Pos> open = new ArrayDeque<>();
    Set<Pos> felled = new HashSet<>();
    List<Block> canopy = new ArrayList<>();
    List<Block> hanging = new ArrayList<>();
    for (int bx = x - reach; bx <= x + reach; bx++) {
      for (int bz = z - reach; bz <= z + reach; bz++) {
        for (int y = bottom; y <= top; y++) {
          Block block = world.getBlockAt(bx, y, bz);
          Material type = block.getType();
          if (type.isAir()) {
            continue;
          }
          if (isLog(type.name())) {
            Pos pos = new Pos(bx, y, bz);
            logs.add(pos);
            if (Math.hypot(bx - x, bz - z) <= shape.treeRadius()) {
              felled.add(pos);
              open.add(pos);
            }
          } else if (isCanopy(world, block)) {
            canopy.add(block);
          } else if (hangs(type.name())) {
            hanging.add(block);
          }
        }
      }
    }
    while (!open.isEmpty()) { // the rest of the same trees
      Pos pos = open.poll();
      for (int dx = -1; dx <= 1; dx++) {
        for (int dy = -1; dy <= 1; dy++) {
          for (int dz = -1; dz <= 1; dz++) {
            Pos next = new Pos(pos.x() + dx, pos.y() + dy, pos.z() + dz);
            if (logs.contains(next) && felled.add(next)) {
              open.add(next);
            }
          }
        }
      }
    }
    List<Pos> gone = tops(felled, logs);
    logs.removeAll(felled);
    List<Pos> staying = tops(logs, logs);
    for (Block leaf : canopy) {
      double mine = nearest(gone, leaf);
      if (mine <= CANOPY * CANOPY && mine <= nearest(staying, leaf)) {
        clear(world, leaf.getX(), leaf.getY(), leaf.getZ());
        removed.add(new Pos(leaf.getX(), leaf.getY(), leaf.getZ()));
      }
    }
    // vines also hang from the sides of leaves, far below the crown: only the distance to the trunk counts
    for (Block vine : hanging) {
      double mine = nearestTrunk(gone, vine);
      if (mine <= (CANOPY + 1) * (CANOPY + 1) && mine <= nearestTrunk(staying, vine)) {
        empty(vine);
        removed.add(new Pos(vine.getX(), vine.getY(), vine.getZ()));
      }
    }
    for (Pos log : felled) {
      clear(world, log.x(), log.y(), log.z());
      removed.add(log);
    }
  }

  /** The highest logs of every trunk: the crown is around them. */
  private static List<Pos> tops(Set<Pos> some, Set<Pos> all) {
    List<Pos> tops = new ArrayList<>();
    for (Pos pos : some) {
      if (!all.contains(new Pos(pos.x(), pos.y() + 1, pos.z()))) {
        tops.add(pos);
      }
    }
    return tops;
  }

  private static double nearest(List<Pos> tops, Block block) {
    double best = Double.MAX_VALUE;
    for (Pos pos : tops) {
      double dx = pos.x() - block.getX();
      double dy = pos.y() - block.getY();
      double dz = pos.z() - block.getZ();
      best = Math.min(best, dx * dx + dy * dy + dz * dz);
    }
    return best;
  }

  private static double nearestTrunk(List<Pos> tops, Block block) {
    double best = Double.MAX_VALUE;
    for (Pos pos : tops) {
      double dx = pos.x() - block.getX();
      double dz = pos.z() - block.getZ();
      best = Math.min(best, dx * dx + dz * dz);
    }
    return best;
  }

  /** Removes a block of a tree, the snow on it and what hangs from it. */
  private static void clear(World world, int x, int y, int z) {
    empty(world.getBlockAt(x, y, z));
    if (y + 1 < world.getMaxHeight()) {
      Block above = world.getBlockAt(x, y + 1, z);
      if (above.getType() == Material.SNOW || above.getType().name().endsWith("_CARPET")) {
        above.setType(Material.AIR, false);
      }
    }
    for (int d = 1; y - d > world.getMinHeight(); d++) {
      Block below = world.getBlockAt(x, y - d, z);
      if (!hangs(below.getType().name())) {
        break;
      }
      below.setType(Material.AIR, false);
    }
  }
}

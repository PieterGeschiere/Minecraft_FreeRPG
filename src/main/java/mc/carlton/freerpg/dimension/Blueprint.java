package mc.carlton.freerpg.dimension;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;
import org.bukkit.Material;

/**
 * A structure as a list of blocks around an origin: x and z are relative to the centre, y = 0 is
 * the first block above the ground (so y = -1 replaces the ground). Built by the generators in
 * {@link StructureBlueprints}; it holds no world objects, so it can be tested on its own.
 *
 * <p>A block can carry block state properties (like {@code facing=north,half=top}), written the way
 * the game writes them, for stairs, slabs, lanterns and the like.
 */
public final class Blueprint {

  /** The four horizontal directions. */
  public enum Dir {
    NORTH(0, -1), SOUTH(0, 1), EAST(1, 0), WEST(-1, 0);

    public final int dx;
    public final int dz;

    Dir(int dx, int dz) {
      this.dx = dx;
      this.dz = dz;
    }

    public String id() {
      return name().toLowerCase(Locale.ROOT);
    }

    public Dir opposite() {
      return switch (this) {
        case NORTH -> SOUTH;
        case SOUTH -> NORTH;
        case EAST -> WEST;
        case WEST -> EAST;
      };
    }

    public Dir left() {
      return switch (this) {
        case NORTH -> WEST;
        case WEST -> SOUTH;
        case SOUTH -> EAST;
        case EAST -> NORTH;
      };
    }
  }

  /** One block of the structure; {@code props} is null for a block in its default state. */
  public record Cell(int x, int y, int z, Material material, String props) {
    public Cell(int x, int y, int z, Material material) {
      this(x, y, z, material, null);
    }

    /** The block in the form the game reads it, like {@code minecraft:oak_stairs[facing=north]}. */
    public String blockData() {
      String name = "minecraft:" + material.name().toLowerCase(Locale.ROOT);
      return props == null || props.isEmpty() ? name : name + "[" + props + "]";
    }
  }

  /** What a marker asks the placer to do at a position. */
  public enum MarkerKind {
    /** The block of a structure mechanic (see {@link StructureType}). */
    MECHANIC,
    /** A chest to fill with loot. */
    CHEST
  }

  /** A position that needs more than a block: a chest to fill, a mob to spawn, a mechanic block. */
  public record Marker(int x, int y, int z, MarkerKind kind) {
  }

  private final List<Cell> cells = new ArrayList<>();
  private final List<Marker> markers = new ArrayList<>();

  // ------------------------------------------------------------------ plain blocks

  public Blueprint set(int x, int y, int z, Material material) {
    cells.add(new Cell(x, y, z, material));
    return this;
  }

  /** A block with properties, like {@code facing=north,half=top}. */
  public Blueprint put(int x, int y, int z, Material material, String props) {
    cells.add(new Cell(x, y, z, material, props));
    return this;
  }

  /** Fills the box between two corners (both included). */
  public Blueprint fill(int x1, int y1, int z1, int x2, int y2, int z2, Material material) {
    for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) {
      for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++) {
        for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) {
          set(x, y, z, material);
        }
      }
    }
    return this;
  }

  /** Fills a box with blocks chosen one by one (for weathered walls). */
  public Blueprint fill(int x1, int y1, int z1, int x2, int y2, int z2, Supplier<Material> pick) {
    for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) {
      for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++) {
        for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) {
          set(x, y, z, pick.get());
        }
      }
    }
    return this;
  }

  /** The four walls of a box (no floor, no roof). */
  public Blueprint walls(int x1, int y1, int z1, int x2, int y2, int z2, Material material) {
    return walls(x1, y1, z1, x2, y2, z2, () -> material);
  }

  public Blueprint walls(int x1, int y1, int z1, int x2, int y2, int z2, Supplier<Material> pick) {
    for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) {
      for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++) {
        for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) {
          boolean edge = x == Math.min(x1, x2) || x == Math.max(x1, x2)
              || z == Math.min(z1, z2) || z == Math.max(z1, z2);
          if (edge) {
            set(x, y, z, pick.get());
          }
        }
      }
    }
    return this;
  }

  /** A flat disc (one layer) around (cx, cz). */
  public Blueprint disc(int cx, int cz, int y, double radius, Supplier<Material> pick) {
    int reach = (int) Math.ceil(radius);
    for (int x = -reach; x <= reach; x++) {
      for (int z = -reach; z <= reach; z++) {
        if (Math.sqrt(x * x + z * z) <= radius) {
          set(cx + x, y, cz + z, pick.get());
        }
      }
    }
    return this;
  }

  /** A flat ring: the blocks whose distance from the centre is between the two radii. */
  public Blueprint ring(int cx, int cz, int y, double inner, double outer, Supplier<Material> pick) {
    int reach = (int) Math.ceil(outer);
    for (int x = -reach; x <= reach; x++) {
      for (int z = -reach; z <= reach; z++) {
        double d = Math.sqrt(x * x + z * z);
        if (d >= inner && d <= outer) {
          set(cx + x, y, cz + z, pick.get());
        }
      }
    }
    return this;
  }

  // ------------------------------------------------------------------ shaped blocks

  /** A stair that rises towards {@code facing} (so its tall side is on that side). */
  public Blueprint stair(int x, int y, int z, Material material, Dir facing, boolean upsideDown) {
    return put(x, y, z, material, "facing=" + facing.id() + ",half=" + (upsideDown ? "top" : "bottom"));
  }

  public Blueprint slab(int x, int y, int z, Material material, boolean top) {
    return put(x, y, z, material, "type=" + (top ? "top" : "bottom"));
  }

  /** A lantern hanging from the block above it (or standing, when {@code hanging} is false). */
  public Blueprint lantern(int x, int y, int z, Material lantern, boolean hanging) {
    return put(x, y, z, lantern, "hanging=" + hanging);
  }

  /** A vertical chain from y1 to y2 (both included). */
  public Blueprint chain(int x, int y1, int y2, int z) {
    for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++) {
      put(x, y, z, Material.IRON_CHAIN, "axis=y");
    }
    return this;
  }

  /** A torch on the side of a wall; it points away from the wall in the given direction. */
  public Blueprint wallTorch(int x, int y, int z, Material torch, Dir facing) {
    return put(x, y, z, torch, "facing=" + facing.id());
  }

  public Blueprint mark(int x, int y, int z, MarkerKind kind) {
    markers.add(new Marker(x, y, z, kind));
    return this;
  }

  /** The same structure with its south side towards {@code front}. */
  public Blueprint turned(Dir front) {
    Blueprint turned = this;
    for (Dir side = Dir.SOUTH; side != front; side = side.left().opposite()) {
      turned = turned.quarterTurn();
    }
    return turned;
  }

  /** Clockwise seen from above: south becomes west. */
  private Blueprint quarterTurn() {
    Blueprint turned = new Blueprint();
    for (Cell c : cells) {
      String props = c.props();
      for (Dir dir : props == null ? new Dir[0] : Dir.values()) {
        if (c.props().contains("facing=" + dir.id())) {
          props = c.props().replace("facing=" + dir.id(), "facing=" + dir.left().opposite().id());
        }
      }
      turned.cells.add(new Cell(-c.z(), c.y(), c.x(), c.material(), props));
    }
    for (Marker m : markers) {
      turned.markers.add(new Marker(-m.z(), m.y(), m.x(), m.kind()));
    }
    return turned;
  }

  // ------------------------------------------------------------------ reading it

  public List<Cell> cells() {
    return cells;
  }

  public List<Marker> markers() {
    return markers;
  }

  /** The largest horizontal distance of any block or marker from the centre. */
  public int radius() {
    int radius = 0;
    for (Cell cell : cells) {
      radius = Math.max(radius, Math.max(Math.abs(cell.x()), Math.abs(cell.z())));
    }
    for (Marker marker : markers) {
      radius = Math.max(radius, Math.max(Math.abs(marker.x()), Math.abs(marker.z())));
    }
    return radius;
  }

  public int maxY() {
    int max = 0;
    for (Cell cell : cells) {
      max = Math.max(max, cell.y());
    }
    for (Marker marker : markers) {
      max = Math.max(max, marker.y());
    }
    return max;
  }

  public int minY() {
    int min = 0;
    for (Cell cell : cells) {
      min = Math.min(min, cell.y());
    }
    for (Marker marker : markers) {
      min = Math.min(min, marker.y());
    }
    return min;
  }

  public boolean has(MarkerKind kind) {
    for (Marker marker : markers) {
      if (marker.kind() == kind) {
        return true;
      }
    }
    return false;
  }
}

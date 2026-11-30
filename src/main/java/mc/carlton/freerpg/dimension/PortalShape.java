package mc.carlton.freerpg.dimension;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The shape of a Moonfall portal, found with the same rules as a Nether portal: a rectangular opening
 * between 2 and 21 blocks wide and 3 to 21 blocks high, closed all around by frame blocks (the four
 * corners are not needed). Pure logic: the world is reached through {@link Query}.
 *
 * <p>The opening has its lowest corner at (minX, minY, minZ). When {@code axisX} is true it extends
 * along X, otherwise along Z.
 */
public record PortalShape(boolean axisX, int minX, int minY, int minZ, int width, int height) {

  public static final int MIN_WIDTH = 2;
  public static final int MAX_WIDTH = 21;
  public static final int MIN_HEIGHT = 3;
  public static final int MAX_HEIGHT = 21;

  /** What the finder needs to know about the world. */
  public interface Query {
    /** A frame block (crying obsidian). */
    boolean frame(int x, int y, int z);

    /** A block the portal may fill: air, or the fire that lit it. */
    boolean empty(int x, int y, int z);
  }

  private int dx() {
    return axisX ? 1 : 0;
  }

  private int dz() {
    return axisX ? 0 : 1;
  }

  /** The world position of opening cell (i, j), i along the width and j up. */
  public int[] cell(int i, int j) {
    return new int[] {minX + i * dx(), minY + j, minZ + i * dz()};
  }

  public List<int[]> interior() {
    List<int[]> cells = new ArrayList<>();
    for (int j = 0; j < height; j++) {
      for (int i = 0; i < width; i++) {
        cells.add(cell(i, j));
      }
    }
    return cells;
  }

  /** The frame blocks that must exist (no corners): bottom, top, left and right sides. */
  public List<int[]> frame() {
    List<int[]> blocks = new ArrayList<>();
    for (int i = 0; i < width; i++) {
      int[] bottom = cell(i, 0);
      blocks.add(new int[] {bottom[0], bottom[1] - 1, bottom[2]});
      int[] top = cell(i, height - 1);
      blocks.add(new int[] {top[0], top[1] + 1, top[2]});
    }
    for (int j = 0; j < height; j++) {
      int[] left = cell(0, j);
      blocks.add(new int[] {left[0] - dx(), left[1], left[2] - dz()});
      int[] right = cell(width - 1, j);
      blocks.add(new int[] {right[0] + dx(), right[1], right[2] + dz()});
    }
    return blocks;
  }

  public boolean containsInterior(int x, int y, int z) {
    int j = y - minY;
    int i = axisX ? x - minX : z - minZ;
    boolean sameLine = axisX ? z == minZ : x == minX;
    return sameLine && i >= 0 && i < width && j >= 0 && j < height;
  }

  public boolean containsFrame(int x, int y, int z) {
    for (int[] block : frame()) {
      if (block[0] == x && block[1] == y && block[2] == z) {
        return true;
      }
    }
    return false;
  }

  // ------------------------------------------------------------------ finding

  /**
   * Looks for a portal opening that contains the empty block (x, y, z) and extends along the given
   * axis. Returns empty when the frame is missing, incomplete or too small or too large.
   */
  public static Optional<PortalShape> find(Query q, int x, int y, int z, boolean axisX) {
    int dx = axisX ? 1 : 0;
    int dz = axisX ? 0 : 1;
    if (!q.empty(x, y, z)) {
      return Optional.empty();
    }
    // down to the floor
    int steps = 0;
    while (q.empty(x, y - 1, z) && steps++ < MAX_HEIGHT) {
      y--;
    }
    if (!q.frame(x, y - 1, z)) {
      return Optional.empty();
    }
    // left to the wall
    int cx = x;
    int cz = z;
    steps = 0;
    while (q.empty(cx - dx, y, cz - dz) && q.frame(cx - dx, y - 1, cz - dz)
        && steps++ < MAX_WIDTH) {
      cx -= dx;
      cz -= dz;
    }
    if (!q.frame(cx - dx, y, cz - dz)) {
      return Optional.empty();
    }
    // width up to the right wall
    int width = 1;
    while (width <= MAX_WIDTH && q.empty(cx + width * dx, y, cz + width * dz)
        && q.frame(cx + width * dx, y - 1, cz + width * dz)) {
      width++;
    }
    if (width < MIN_WIDTH || width > MAX_WIDTH
        || !q.frame(cx + width * dx, y, cz + width * dz)) {
      return Optional.empty();
    }
    // height up to the top row
    for (int h = 0; h <= MAX_HEIGHT; h++) {
      if (!q.frame(cx - dx, y + h, cz - dz) && h < MAX_HEIGHT + 1 && !topRow(q, cx, y + h, cz, dx, dz, width)) {
        return Optional.empty(); // a side wall has a hole
      }
      if (topRow(q, cx, y + h, cz, dx, dz, width)) {
        if (h < MIN_HEIGHT) {
          return Optional.empty();
        }
        return Optional.of(new PortalShape(axisX, cx, y, cz, width, h));
      }
      for (int i = 0; i < width; i++) {
        if (!q.empty(cx + i * dx, y + h, cz + i * dz)) {
          return Optional.empty();
        }
      }
      if (!q.frame(cx + width * dx, y + h, cz + width * dz)) {
        return Optional.empty();
      }
    }
    return Optional.empty();
  }

  private static boolean topRow(Query q, int cx, int y, int cz, int dx, int dz, int width) {
    for (int i = 0; i < width; i++) {
      if (!q.frame(cx + i * dx, y, cz + i * dz)) {
        return false;
      }
    }
    return true;
  }

  // ------------------------------------------------------------------ saving

  public String format() {
    return (axisX ? "X" : "Z") + "," + minX + "," + minY + "," + minZ + "," + width + "," + height;
  }

  /** Parses {@link #format()}; empty when the text is not a valid shape. */
  public static Optional<PortalShape> parse(String text) {
    if (text == null) {
      return Optional.empty();
    }
    String[] parts = text.split(",");
    if (parts.length != 6 || !(parts[0].equals("X") || parts[0].equals("Z"))) {
      return Optional.empty();
    }
    try {
      int width = Integer.parseInt(parts[4].trim());
      int height = Integer.parseInt(parts[5].trim());
      if (width < MIN_WIDTH || width > MAX_WIDTH || height < MIN_HEIGHT || height > MAX_HEIGHT) {
        return Optional.empty();
      }
      return Optional.of(new PortalShape(parts[0].equals("X"), Integer.parseInt(parts[1].trim()),
          Integer.parseInt(parts[2].trim()), Integer.parseInt(parts[3].trim()), width, height));
    } catch (NumberFormatException e) {
      return Optional.empty();
    }
  }
}

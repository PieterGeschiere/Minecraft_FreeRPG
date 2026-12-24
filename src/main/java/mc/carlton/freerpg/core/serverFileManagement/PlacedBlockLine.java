package mc.carlton.freerpg.core.serverFileManagement;

import java.util.Arrays;
import java.util.Optional;

/** One line of blockLocations.dat: {@code world,x,y,z}. */
public final class PlacedBlockLine {

  public record Parsed(String world, int x, int y, int z) {

  }

  private PlacedBlockLine() {
  }

  public static String format(String world, int x, int y, int z) {
    return world + "," + x + "," + y + "," + z;
  }

  public static Optional<Parsed> parse(String line) {
    if (line == null || line.isBlank()) {
      return Optional.empty();
    }
    String[] parts = line.split(",");
    int last = parts.length - 1;
    if (last < 3) {
      return Optional.empty();
    }
    try {
      // The coordinates are the last three parts: a world name may contain a comma itself
      return Optional.of(new Parsed(String.join(",", Arrays.copyOf(parts, last - 2)).intern(),
          Integer.parseInt(parts[last - 2]), Integer.parseInt(parts[last - 1]),
          Integer.parseInt(parts[last])));
    } catch (NumberFormatException e) {
      return Optional.empty();
    }
  }
}

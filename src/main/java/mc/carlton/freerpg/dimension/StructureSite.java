package mc.carlton.freerpg.dimension;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

/**
 * Judges a place for a structure: it needs ground nearly everywhere, a floor level that fits the
 * land around it, and gates people can walk through. Pure logic: the land comes from {@link Land}.
 *
 * @param base the ground level to build on (the middle of all measured heights, not just the centre)
 * @param gates the ground just outside the north, south, east and west gate relative to the base;
 *     {@link #NO_GATE} where nobody could walk in
 */
record StructureSite(int x, int z, int base, int[] gates, double badness) {

  /** The height of the top ground block of a column, or {@link #VOID}. */
  interface Land {
    int height(int x, int z);
  }

  static final int VOID = Integer.MIN_VALUE;
  static final int NO_GATE = Integer.MAX_VALUE;
  /** The four gates in the order of {@link Blueprint.Dir}: north, south, east, west. */
  static final Blueprint.Dir[] DIRS = Blueprint.Dir.values();
  private static final int STEP = 3;

  /** How picky a kind of structure is. */
  record Rules(int radius, int gateDistance, int maxGateStep, int minGates, int maxBump,
      double maxBumpy, double maxVoid) {
  }

  int openGates() {
    int open = 0;
    for (int gate : gates) {
      open += gate == NO_GATE ? 0 : 1;
    }
    return open;
  }

  /** The side where the land is most level with the floor; south when nothing is better. */
  Blueprint.Dir easiestSide() {
    Blueprint.Dir best = Blueprint.Dir.SOUTH;
    int off = NO_GATE;
    for (int i = 0; i < DIRS.length; i++) {
      int step = gates[i] == NO_GATE ? NO_GATE : Math.abs(gates[i]);
      if (step < off || step == off && DIRS[i] == Blueprint.Dir.SOUTH) {
        best = DIRS[i];
        off = step;
      }
    }
    return best;
  }

  /** The site with its centre at (x, z), or empty when nothing should be built there. */
  static Optional<StructureSite> rate(Land land, int x, int z, Rules rules) {
    List<Integer> heights = new ArrayList<>();
    int columns = 0;
    for (int dx = -rules.radius(); dx <= rules.radius(); dx += STEP) {
      for (int dz = -rules.radius(); dz <= rules.radius(); dz += STEP) {
        if (Math.hypot(dx, dz) > rules.radius()) {
          continue;
        }
        columns++;
        int height = land.height(x + dx, z + dz);
        if (height != VOID) {
          heights.add(height);
        }
      }
    }
    if (heights.isEmpty() || 1.0 - heights.size() / (double) columns > rules.maxVoid()) {
      return Optional.empty();
    }
    Collections.sort(heights);
    int base = heights.get(heights.size() / 2);
    int bumps = 0;
    double sum = 0;
    for (int height : heights) {
      int off = Math.abs(height - base);
      bumps += off > rules.maxBump() ? 1 : 0;
      sum += Math.min(off, 20);
    }
    if (bumps / (double) heights.size() > rules.maxBumpy()) {
      return Optional.empty();
    }
    int[] gates = new int[DIRS.length];
    double badness = sum / heights.size();
    for (int i = 0; i < DIRS.length; i++) {
      int height = land.height(x + DIRS[i].dx * rules.gateDistance(),
          z + DIRS[i].dz * rules.gateDistance());
      boolean open = height != VOID && Math.abs(height - base) <= rules.maxGateStep();
      gates[i] = open ? height - base : NO_GATE;
      badness += open ? Math.abs(height - base) * 0.5 : 6;
    }
    StructureSite site = new StructureSite(x, z, base, gates, badness);
    return site.openGates() >= rules.minGates() ? Optional.of(site) : Optional.empty();
  }

  /** The best site with its centre at most {@code reach} blocks from (x, z), tried every 4 blocks. */
  static Optional<StructureSite> best(Land land, int x, int z, int reach, Rules rules) {
    StructureSite best = null;
    for (int dx = -reach; dx <= reach; dx += 4) {
      for (int dz = -reach; dz <= reach; dz += 4) {
        StructureSite site = rate(land, x + dx, z + dz, rules).orElse(null);
        if (site != null && (best == null || site.badness() < best.badness())) {
          best = site;
        }
      }
    }
    return Optional.ofNullable(best);
  }
}

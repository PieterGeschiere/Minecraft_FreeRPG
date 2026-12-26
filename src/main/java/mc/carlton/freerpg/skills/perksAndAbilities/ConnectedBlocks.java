package mc.carlton.freerpg.skills.perksAndAbilities;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;

/** Finds everything connected to a starting block, without recursion and with a limit. */
final class ConnectedBlocks {

  private ConnectedBlocks() {
  }

  /**
   * The accepted neighbours of the start, their neighbours, and so on (without the start itself).
   * The search stops as soon as more than {@code limit} are found, so a result larger than the
   * limit means "too many" and not the real number.
   */
  static <T> Set<T> find(T start, Function<T, List<T>> neighbours, Predicate<T> accepted,
      int limit) {
    Set<T> found = new LinkedHashSet<>();
    Deque<T> open = new ArrayDeque<>();
    open.add(start);
    while (!open.isEmpty()) {
      for (T next : neighbours.apply(open.remove())) {
        if (next.equals(start) || found.contains(next) || !accepted.test(next)) {
          continue;
        }
        found.add(next);
        if (found.size() > limit) {
          return found;
        }
        open.add(next);
      }
    }
    return found;
  }
}

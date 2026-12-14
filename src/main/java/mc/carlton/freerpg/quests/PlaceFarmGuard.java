package mc.carlton.freerpg.quests;

import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Stops "place blocks" quests from being farmed by placing and breaking the same blocks. Every
 * counted placement is remembered for a while; when the player breaks one of those blocks again,
 * the next placement is not counted. A place-and-break loop therefore earns nothing, wherever the
 * blocks go. Pure Java (the clock is passed in) so it can be tested.
 */
final class PlaceFarmGuard {

  /** How long a counted placement is remembered. */
  static final long MEMORY_MILLIS = 30L * 60 * 1000;

  /** At most this many placements are remembered per player (the oldest are forgotten first). */
  static final int MAX_SPOTS = 4096;

  private static final class PlayerState {

    private final LinkedHashMap<String, Long> counted = new LinkedHashMap<>();
    private int debt;
  }

  private final Map<UUID, PlayerState> players = new HashMap<>();

  /** A player placed a block; returns whether it counts for the quests. */
  synchronized boolean onPlace(UUID player, String spot, long now) {
    PlayerState state = players.computeIfAbsent(player, id -> new PlayerState());
    prune(state, now);
    // every placement is remembered, also one that only pays back: breaking it again owes again
    state.counted.remove(spot); // re-insert so it is the newest
    state.counted.put(spot, now);
    if (state.counted.size() > MAX_SPOTS) {
      Iterator<String> oldest = state.counted.keySet().iterator();
      oldest.next();
      oldest.remove();
    }
    if (state.debt > 0) {
      state.debt--;
      return false;
    }
    return true;
  }

  /** A player broke a block; if it was one of their counted placements, it is taken back. */
  synchronized void onBreak(UUID player, String spot, long now) {
    PlayerState state = players.get(player);
    if (state == null) {
      return;
    }
    prune(state, now);
    if (state.counted.remove(spot) != null) {
      state.debt++;
    }
  }

  /** On logout; a player who still owes placements keeps that (so relogging does not clear it). */
  synchronized void forget(UUID player) {
    PlayerState state = players.get(player);
    if (state != null && state.debt == 0) {
      players.remove(player);
    }
  }

  private static void prune(PlayerState state, long now) {
    Iterator<Map.Entry<String, Long>> it = state.counted.entrySet().iterator();
    while (it.hasNext()) {
      if (now - it.next().getValue() < MEMORY_MILLIS) {
        break; // ordered oldest first
      }
      it.remove();
    }
  }
}

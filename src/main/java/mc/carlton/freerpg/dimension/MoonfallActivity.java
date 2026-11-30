package mc.carlton.freerpg.dimension;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Tells whether a player is really playing: someone who stands still (an AFK farm) does not count.
 * Every player has a reference point; when they have moved far enough from it the point moves along
 * and they are active for the next window. Pure logic, the caller supplies the positions and time.
 */
public final class MoonfallActivity {

  private record Mark(double x, double y, double z, long tick, boolean active) {
  }

  private final Map<UUID, Mark> marks = new HashMap<>();
  private final long windowTicks;
  private final double minMove;

  /**
   * @param windowTicks how long a player is judged over (1200 = one minute)
   * @param minMove blocks the player must have moved within that window to count as active
   */
  public MoonfallActivity(long windowTicks, double minMove) {
    this.windowTicks = Math.max(1, windowTicks);
    this.minMove = Math.max(0.0, minMove);
  }

  /** Records a position and returns whether the player counts as active. New players do. */
  public boolean update(UUID id, double x, double y, double z, long nowTick) {
    Mark mark = marks.get(id);
    if (mark == null) {
      marks.put(id, new Mark(x, y, z, nowTick, true));
      return true;
    }
    if (nowTick - mark.tick() < windowTicks) {
      return mark.active();
    }
    double dx = x - mark.x();
    double dy = y - mark.y();
    double dz = z - mark.z();
    boolean active = Math.sqrt(dx * dx + dy * dy + dz * dz) >= minMove;
    marks.put(id, new Mark(x, y, z, nowTick, active));
    return active;
  }

  public void forget(UUID id) {
    marks.remove(id);
  }

  public void clear() {
    marks.clear();
  }
}

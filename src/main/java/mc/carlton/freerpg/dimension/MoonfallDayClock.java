package mc.carlton.freerpg.dimension;

/**
 * Counts Moonfall days from the world's game time (which always advances, unlike the day time of a
 * dimension with a fixed sky). Day 0 starts at {@code originTick}.
 */
public final class MoonfallDayClock {

  /** The smallest day length we accept, so a bad config cannot make a day change every tick. */
  public static final long MIN_DAY_LENGTH = 1200L;

  private MoonfallDayClock() {
  }

  public static long sanitizeLength(long dayLength) {
    return Math.max(MIN_DAY_LENGTH, dayLength);
  }

  /** The day number at this game time; 0 before the origin. */
  public static long dayIndex(long gameTime, long originTick, long dayLength) {
    long length = sanitizeLength(dayLength);
    if (gameTime <= originTick) {
      return 0;
    }
    return (gameTime - originTick) / length;
  }

  /** Ticks left of the current day (at least 1). */
  public static long ticksLeft(long gameTime, long originTick, long dayLength) {
    long length = sanitizeLength(dayLength);
    if (gameTime <= originTick) {
      return length;
    }
    return length - ((gameTime - originTick) % length);
  }

  /** Whether a saved origin still fits the world (it does not when the world is new). */
  public static boolean originValid(long gameTime, long originTick) {
    return originTick >= 0 && originTick <= gameTime;
  }
}

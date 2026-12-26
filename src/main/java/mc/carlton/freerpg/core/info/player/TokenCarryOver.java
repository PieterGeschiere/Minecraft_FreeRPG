package mc.carlton.freerpg.core.info.player;

/**
 * Tokens a player holds beyond what their levels gave: from quests, from an administrator, or the
 * starting tokens. When all levels are counted again (after a change of the exp curve) these must
 * be put back, because counting only finds the tokens that come from levels.
 */
final class TokenCarryOver {

  private TokenCarryOver() {
  }

  /** Tokens (spent and unspent) that did not come from levels. Tokens above the cap were converted. */
  static int extra(int held, int earned, int cap) {
    return Math.max(0, held - Math.min(earned, cap));
  }

  /** The tokens a player should hold: those from levels and the extra ones, up to the cap. */
  static int held(int earned, int extra, int cap) {
    return Math.min(cap, earned + extra);
  }

  /** The tokens above the cap, which are converted into something else. */
  static int overflow(int earned, int extra, int cap) {
    return Math.max(0, earned + extra - cap);
  }

  /**
   * The personal exp multiplier after counting again. The converted global tokens are already in
   * the old value, so only the difference is applied; a multiplier set by an administrator stays.
   */
  static double multiplier(double old, int oldOverflow, int newOverflow, double perToken) {
    double changed = old + (newOverflow - oldOverflow) * perToken;
    double lowest = Math.min(old, 1.0);
    return Math.round(Math.max(lowest, changed) * 100000.0) / 100000.0;
  }
}

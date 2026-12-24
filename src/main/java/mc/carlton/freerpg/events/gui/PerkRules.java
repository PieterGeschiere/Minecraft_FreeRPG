package mc.carlton.freerpg.events.gui;

import java.util.List;

/**
 * Which perk a slot of a skill tree stands for, and whether it can be bought. The menus show the
 * same rules with colours, but a click is checked against the player's stats and not the colour.
 */
final class PerkRules {

  /** Returned for a slot that holds no perk. */
  static final int NONE = -1;

  private PerkRules() {
  }

  /** The stat index of a perk slot in the tree of a main (ability) skill. */
  static int mainPerk(int slot) {
    return switch (slot) {
      case 11 -> 7;
      case 29 -> 8;
      case 13 -> 9;
      case 31 -> 10;
      case 7 -> 11;
      case 43 -> 12;
      case 26 -> 13;
      default -> NONE;
    };
  }

  /** The stat index of a perk slot in the tree of a passive skill. */
  static int passivePerk(int slot) {
    return switch (slot) {
      case 20 -> 7;
      case 23 -> 9;
      case 26 -> 13;
      default -> NONE;
    };
  }

  /** The stat index of a perk slot in the global tree. */
  static int globalPerk(int slot) {
    return switch (slot) {
      case 1 -> 2;
      case 19 -> 3;
      case 37 -> 4;
      case 3 -> 5;
      case 21 -> 6;
      case 39 -> 7;
      case 6 -> 8;
      case 24 -> 9;
      case 42 -> 10;
      case 26 -> 11;
      default -> NONE;
    };
  }

  static int skillPerkMax(int perk) {
    return perk <= 10 ? 5 : 1;
  }

  /** Whether the perk is below its maximum and its requirements are met (tokens not included). */
  static boolean canBuySkillPerk(List<Number> stats, int perk) {
    if (perk < 7 || perk > 13) {
      return false;
    }
    int owned = level(stats, perk);
    if (owned >= skillPerkMax(perk)) {
      return false;
    }
    if (owned > 0 || perk <= 8) {
      return true;
    }
    if (perk <= 12) {
      return level(stats, perk - 2) >= 2;
    }
    int total = 0;
    for (int i = 7; i <= 12; i++) {
      total += level(stats, i);
    }
    return total >= 10;
  }

  static boolean canBuyGlobalPerk(List<Number> stats, int perk) {
    if (perk < 2 || perk > 11 || level(stats, perk) > 0) {
      return false;
    }
    return switch (perk) {
      case 2, 3, 4 -> true;
      case 5, 6, 7 -> level(stats, perk - 3) > 0;
      case 9 -> level(stats, 5) > 0 && level(stats, 6) > 0 && level(stats, 7) > 0;
      case 8, 10 -> level(stats, 9) > 0;
      default -> level(stats, 8) > 0 && level(stats, 9) > 0 && level(stats, 10) > 0;
    };
  }

  private static int level(List<Number> stats, int index) {
    return stats.get(index).intValue();
  }
}

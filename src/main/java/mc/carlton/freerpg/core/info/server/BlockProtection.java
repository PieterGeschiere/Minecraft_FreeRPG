package mc.carlton.freerpg.core.info.server;

import org.bukkit.Bukkit;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockBreakEvent;

/**
 * Whether a player may break the extra blocks of an ability (Mega Dig, Timber, Vein Miner, ...).
 * Every protection plugin is asked, by calling the event it already listens to.
 */
public final class BlockProtection {

  /** A question, not a real break: FreeRPG's own listeners must ignore it. */
  public static final class CheckEvent extends BlockBreakEvent {

    CheckEvent(Block block, Player player) {
      super(block, player);
    }
  }

  private BlockProtection() {
  }

  /** Call this right before breaking the block, and only when it will then really be broken. */
  public static boolean canBreak(Player p, Block block) {
    if (!new WorldGuardChecks().canBuild(p, block.getLocation())) {
      return false;
    }
    CheckEvent check = new CheckEvent(block, p);
    Bukkit.getPluginManager().callEvent(check);
    return !check.isCancelled();
  }
}

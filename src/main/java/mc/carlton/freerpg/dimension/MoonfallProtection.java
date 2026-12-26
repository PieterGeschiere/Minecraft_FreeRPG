package mc.carlton.freerpg.dimension;

import java.util.List;
import mc.carlton.freerpg.core.info.server.BlockProtection;
import org.bukkit.GameMode;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;

/**
 * Keeps the landing shrine and the arena altars whole: a hole at the arrival spot would trap
 * everybody who arrives, and an arena without its altar is useless. Admins in creative mode may
 * still build there. The rest of an arena can be mined like any other block.
 */
public final class MoonfallProtection implements Listener {

  static boolean isProtected(Block block) {
    return MoonfallManager.isMoonfall(block.getWorld())
        && (MoonfallConfig.protectLanding() && MoonfallLanding.contains(block)
        || MoonfallConfig.protectAltars() && MoonfallStructures.isArenaAltar(block));
  }

  private static boolean denied(Player player, Block block) {
    return isProtected(block) && !(player.getGameMode() == GameMode.CREATIVE
        && player.hasPermission("freerpg.moonfall.admin"));
  }

  private static void tell(Player player) {
    MoonfallText.send(player, "moonfallProtected");
  }

  // LOW: cancelled before the skills look at the block, so a refused break pays nothing
  @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
  void onBreak(BlockBreakEvent e) {
    if (denied(e.getPlayer(), e.getBlock())) {
      e.setCancelled(true);
      if (!(e instanceof BlockProtection.CheckEvent)) {
        tell(e.getPlayer());
      }
    }
  }

  @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
  void onPlace(BlockPlaceEvent e) {
    if (denied(e.getPlayer(), e.getBlock())) {
      e.setCancelled(true);
      tell(e.getPlayer());
    }
  }

  @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
  void onBucketEmpty(PlayerBucketEmptyEvent e) {
    if (denied(e.getPlayer(), e.getBlock())) {
      e.setCancelled(true);
      tell(e.getPlayer());
    }
  }

  @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
  void onBucketFill(PlayerBucketFillEvent e) {
    if (denied(e.getPlayer(), e.getBlock())) {
      e.setCancelled(true);
      tell(e.getPlayer());
    }
  }

  @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
  void onIgnite(BlockIgniteEvent e) {
    if (e.getPlayer() == null ? isProtected(e.getBlock()) : denied(e.getPlayer(), e.getBlock())) {
      e.setCancelled(true);
    }
  }

  /** Water or lava poured next to the shrine does not run into it. */
  @EventHandler(ignoreCancelled = true)
  void onFlow(BlockFromToEvent e) {
    if (isProtected(e.getToBlock()) && !isProtected(e.getBlock())) {
      e.setCancelled(true);
    }
  }

  /** Endermen, falling blocks and the like. */
  @EventHandler(ignoreCancelled = true)
  void onEntityChange(EntityChangeBlockEvent e) {
    if (e.getEntity() instanceof Player player ? denied(player, e.getBlock())
        : isProtected(e.getBlock())) {
      e.setCancelled(true);
    }
  }

  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  void onExplode(EntityExplodeEvent e) {
    e.blockList().removeIf(MoonfallProtection::isProtected);
  }

  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  void onExplode(BlockExplodeEvent e) {
    e.blockList().removeIf(MoonfallProtection::isProtected);
  }

  @EventHandler(ignoreCancelled = true)
  void onExtend(BlockPistonExtendEvent e) {
    if (isProtected(e.getBlock().getRelative(e.getDirection()))
        || moves(e.getBlocks(), e.getDirection())) {
      e.setCancelled(true);
    }
  }

  @EventHandler(ignoreCancelled = true)
  void onRetract(BlockPistonRetractEvent e) {
    if (moves(e.getBlocks(), e.getDirection())) {
      e.setCancelled(true);
    }
  }

  /** Whether any moved block comes from, or ends up in, a protected place. */
  private static boolean moves(List<Block> blocks, BlockFace direction) {
    for (Block block : blocks) {
      if (isProtected(block) || isProtected(block.getRelative(direction))) {
        return true;
      }
    }
    return false;
  }
}

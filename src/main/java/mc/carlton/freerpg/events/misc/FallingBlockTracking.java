package mc.carlton.freerpg.events.misc;

import java.util.UUID;
import mc.carlton.freerpg.FreeRPG;
import mc.carlton.freerpg.core.info.server.PlacedBlocksManager;
import mc.carlton.freerpg.skills.building.BuildingBlockTracker;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.entity.FallingBlock;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

/**
 * Sand, gravel and the like that a player placed stay "placed by a player" when they fall.
 * Otherwise they would count as natural where they land (exp and treasure again and again), and
 * the spot they left would stay marked. The mark travels on the falling block itself.
 */
public class FallingBlockTracking implements Listener {

  private final NamespacedKey placed = new NamespacedKey(FreeRPG.getPlugin(FreeRPG.class),
      "placed_by_player");
  private final NamespacedKey owner = new NamespacedKey(FreeRPG.getPlugin(FreeRPG.class),
      "building_owner");

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  void onFallingBlock(EntityChangeBlockEvent e) {
    if (!(e.getEntity() instanceof FallingBlock falling)) {
      return;
    }
    // The block is still there when it starts to fall, and not there yet when it lands
    if (e.getBlock().getType() == falling.getBlockData().getMaterial()) {
      startFalling(e.getBlock(), falling.getPersistentDataContainer());
    } else {
      land(e.getBlock(), falling.getPersistentDataContainer());
    }
  }

  private void startFalling(Block block, PersistentDataContainer data) {
    PlacedBlocksManager placedBlocks = new PlacedBlocksManager();
    if (placedBlocks.isBlockTracked(block)) {
      data.set(placed, PersistentDataType.BYTE, (byte) 1);
      placedBlocks.removeBlock(block);
    }
    BuildingBlockTracker building = BuildingBlockTracker.instance();
    UUID world = block.getWorld().getUID();
    UUID builder = building.ownerOf(world, block.getX(), block.getY(), block.getZ());
    if (builder != null) {
      data.set(owner, PersistentDataType.STRING, builder.toString());
      building.untrack(world, block.getX(), block.getY(), block.getZ());
    }
  }

  private void land(Block block, PersistentDataContainer data) {
    if (data.has(placed, PersistentDataType.BYTE)) {
      new PlacedBlocksManager().addBlock(block);
    }
    String builder = data.get(owner, PersistentDataType.STRING);
    if (builder != null) {
      BuildingBlockTracker.instance().track(block.getWorld().getUID(), block.getX(), block.getY(),
          block.getZ(), UUID.fromString(builder));
    }
  }
}

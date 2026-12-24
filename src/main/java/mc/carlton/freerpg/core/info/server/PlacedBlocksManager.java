package mc.carlton.freerpg.core.info.server;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import mc.carlton.freerpg.core.serverFileManagement.PlacedBlockLine;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;

/**
 * The blocks placed by players. They are kept by world name and not by world, so the blocks of a
 * world that is loaded later (Multiverse, a dimension) or unloaded for a while are not lost.
 */
public class PlacedBlocksManager {

  // Thread-safe: the periodic save copies these from an async task while the main thread changes them
  private static volatile Set<PlacedBlockLine.Parsed> blocks = ConcurrentHashMap.newKeySet();

  private static PlacedBlockLine.Parsed recordOf(Location location) {
    World world = location.getWorld();
    return new PlacedBlockLine.Parsed(world == null ? "" : world.getName(), location.getBlockX(),
        location.getBlockY(), location.getBlockZ());
  }

  public boolean isBlockTracked(Block block) {
    return isLocationTracked(block.getLocation());
  }

  public boolean isLocationTracked(Location location) {
    return blocks.contains(recordOf(location));
  }

  /** A copy of every placed block, also those in worlds that are not loaded. */
  public List<PlacedBlockLine.Parsed> getRecords() {
    return List.copyOf(blocks);
  }

  public void setRecords(Collection<PlacedBlockLine.Parsed> records) {
    Set<PlacedBlockLine.Parsed> replacement = ConcurrentHashMap.newKeySet();
    replacement.addAll(records);
    blocks = replacement;
  }

  public void addBlock(Block block) {
    addLocation(block.getLocation());
  }

  public void addLocation(Location location) {
    blocks.add(recordOf(location));
  }

  public void removeBlock(Block block) {
    removeLocation(block.getLocation());
  }

  public void removeLocation(Location location) {
    blocks.remove(recordOf(location));
  }
}

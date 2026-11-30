package mc.carlton.freerpg.dimension;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;

/**
 * The landing platform in Moonfall: a small stone island placed by the plugin (the datapack cannot
 * promise an island at the spawn), with the lit return portal. It is built when the first player
 * arrives (it is built once and kept).
 */
final class MoonfallLanding {

  private static final int RADIUS = 5; // an 11 by 11 platform
  private static final int HEADROOM = 7;

  private MoonfallLanding() {
  }

  /** Makes sure the platform exists and returns where arriving players stand. */
  static Location arrival(World world) {
    int cx = MoonfallConfig.landingX();
    int cz = MoonfallConfig.landingZ();
    int y = Math.max(world.getMinHeight() + 4,
        Math.min(MoonfallConfig.landingY(), world.getMaxHeight() - HEADROOM - 2));
    Location arrival = new Location(world, cx + 0.5, y + 1, cz + 2.5, 180f, 0f);
    if (world.getBlockAt(cx, y, cz).getType() != Material.CHISELED_DEEPSLATE) {
      build(world, cx, y, cz);
    }
    PortalShape portal = new PortalShape(true, cx - 1, y + 1, cz - 4, 2, 3);
    if (world.getBlockAt(cx - 1, y + 1, cz - 4).getType() != Material.NETHER_PORTAL) {
      MoonfallPortals.createLanding(world, portal);
    } else {
      MoonfallPortals.register(world, portal, true);
    }
    world.setSpawnLocation(arrival);
    return arrival;
  }

  private static void build(World world, int cx, int y, int cz) {
    for (int x = cx - RADIUS; x <= cx + RADIUS; x++) {
      for (int z = cz - RADIUS; z <= cz + RADIUS; z++) {
        world.getBlockAt(x, y, z).setType(Material.DEEPSLATE_BRICKS, false);
        world.getBlockAt(x, y - 1, z).setType(Material.DEEPSLATE, false);
        for (int h = 1; h <= HEADROOM; h++) {
          world.getBlockAt(x, y + h, z).setType(Material.AIR, false);
        }
      }
    }
    world.getBlockAt(cx, y, cz).setType(Material.CHISELED_DEEPSLATE, false);
    // the frame of the return portal: an opening of 2 by 3 at z - 4, no corners needed
    PortalShape shape = new PortalShape(true, cx - 1, y + 1, cz - 4, 2, 3);
    for (int[] block : shape.frame()) {
      world.getBlockAt(block[0], block[1], block[2]).setType(Material.CRYING_OBSIDIAN, false);
    }
    // a lantern light at each corner of the platform so it can be found in the dark
    for (int[] corner : new int[][] {{-RADIUS, -RADIUS}, {RADIUS, -RADIUS}, {-RADIUS, RADIUS},
        {RADIUS, RADIUS}}) {
      world.getBlockAt(cx + corner[0], y + 1, cz + corner[1]).setType(Material.SOUL_LANTERN, false);
    }
  }
}

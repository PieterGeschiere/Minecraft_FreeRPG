package mc.carlton.freerpg.dimension;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;

/**
 * The landing shrine in Moonfall: a circular floating lunar island placed by the plugin (the
 * datapack cannot promise an island at the spawn), with a framed return portal. It is built when
 * the first player arrives (built once and kept).
 */
final class MoonfallLanding {

  private static final int RADIUS = 7;
  private static final int HEADROOM = 9;
  private static final int DEPTH = 6;

  private MoonfallLanding() {
  }

  /** Makes sure the platform exists and returns where arriving players stand. */
  static Location arrival(World world) {
    int cx = MoonfallConfig.landingX();
    int cz = MoonfallConfig.landingZ();
    int y = Math.max(world.getMinHeight() + DEPTH + 2,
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
    // Clear circular headroom above the shrine
    for (int dx = -RADIUS; dx <= RADIUS; dx++) {
      for (int dz = -RADIUS; dz <= RADIUS; dz++) {
        if (Math.hypot(dx, dz) > RADIUS + 0.6) {
          continue;
        }
        for (int h = 1; h <= HEADROOM; h++) {
          world.getBlockAt(cx + dx, y + h, cz + dz).setType(Material.AIR, false);
        }
      }
    }

    // Tapered floating-island rock underside
    double[] layerRadii = {6.8, 5.6, 4.3, 3.0, 1.9, 1.0};
    for (int d = 1; d <= DEPTH; d++) {
      double r = layerRadii[d - 1];
      int reach = (int) Math.ceil(r);
      for (int dx = -reach; dx <= reach; dx++) {
        for (int dz = -reach; dz <= reach; dz++) {
          double dist = Math.hypot(dx, dz);
          // Slight organic cragginess on the outer edge of lower layers
          double edge = r - ((Math.abs(dx * 7 + dz * 13 + d * 5) % 5) * 0.14);
          if (dist <= edge) {
            int hash = Math.abs(dx * 31 + dz * 17 + d * 11) % 19;
            Material m = hash == 0 ? Material.AMETHYST_BLOCK
                : hash <= 2 ? Material.CALCITE
                : hash <= 7 ? Material.BLACKSTONE
                : hash <= 11 ? Material.COBBLED_DEEPSLATE
                : Material.DEEPSLATE;
            world.getBlockAt(cx + dx, y - d, cz + dz).setType(m, false);
          }
        }
      }
    }

    // Carved circular lunar deck at y
    for (int dx = -RADIUS; dx <= RADIUS; dx++) {
      for (int dz = -RADIUS; dz <= RADIUS; dz++) {
        double dist = Math.hypot(dx, dz);
        if (dist > RADIUS + 0.25) {
          continue;
        }
        Material floor;
        if (dist > 6.1) {
          floor = (Math.abs(dx) + Math.abs(dz)) % 2 == 0
              ? Material.CHISELED_POLISHED_BLACKSTONE : Material.POLISHED_BLACKSTONE_BRICKS;
        } else if (dx == 0 && dz >= -3) {
          floor = Math.abs(dz) % 2 == 0 ? Material.CALCITE : Material.POLISHED_DEEPSLATE;
        } else if (Math.abs(dx) == 1 && dz >= -3) {
          floor = Material.POLISHED_BLACKSTONE;
        } else if (dist > 2.4 && dist <= 3.3) {
          floor = Material.GILDED_BLACKSTONE;
        } else {
          floor = (dx + dz) % 2 == 0 ? Material.DEEPSLATE_TILES : Material.POLISHED_BLACKSTONE_BRICKS;
        }
        world.getBlockAt(cx + dx, y, cz + dz).setType(floor, false);

        // Low parapet around the rim, leaving the south lookout (-2..2) open
        boolean southOpening = dz >= 5 && Math.abs(dx) <= 2;
        if (dist > 6.2 && !southOpening) {
          if ((Math.abs(dx) + Math.abs(dz)) % 2 == 0) {
            world.getBlockAt(cx + dx, y + 1, cz + dz).setType(Material.POLISHED_BLACKSTONE_BRICK_WALL, false);
          } else {
            setData(world, cx + dx, y + 1, cz + dz, Material.POLISHED_BLACKSTONE_BRICK_SLAB, "type=bottom");
          }
        }
      }
    }

    // Center marker (checked by arrival() to detect an already-built landing shrine)
    world.getBlockAt(cx, y, cz).setType(Material.CHISELED_DEEPSLATE, false);

    // Four recessed arcane floor lights
    for (int[] c : new int[][] {{3, 3}, {-3, 3}, {3, -1}, {-3, -1}}) {
      world.getBlockAt(cx + c[0], y - 1, cz + c[1]).setType(Material.SEA_LANTERN, false);
      world.getBlockAt(cx + c[0], y, cz + c[1]).setType(Material.PURPLE_STAINED_GLASS, false);
    }

    // Four sculpted diagonal lantern / brazier pedestals
    for (int[] c : new int[][] {{5, 4}, {-5, 4}, {5, -4}, {-5, -4}}) {
      world.getBlockAt(cx + c[0], y + 1, cz + c[1]).setType(Material.CHISELED_POLISHED_BLACKSTONE, false);
      world.getBlockAt(cx + c[0], y + 2, cz + c[1]).setType(Material.POLISHED_BLACKSTONE_BRICK_WALL, false);
      world.getBlockAt(cx + c[0], y + 3, cz + c[1]).setType(
          c[1] > 0 ? Material.SOUL_CAMPFIRE : Material.SOUL_LANTERN, false);
    }

    // South lookout steps
    for (int dx = -1; dx <= 1; dx++) {
      setData(world, cx + dx, y, cz + 7, Material.POLISHED_BLACKSTONE_BRICK_STAIRS, "facing=north,half=bottom");
    }

    // The return portal frame (2x3 opening at z - 4)
    PortalShape shape = new PortalShape(true, cx - 1, y + 1, cz - 4, 2, 3);
    for (int[] block : shape.frame()) {
      world.getBlockAt(block[0], block[1], block[2]).setType(Material.CRYING_OBSIDIAN, false);
    }

    // Grand archway framing the return portal
    for (int px : new int[] {cx - 3, cx + 2}) {
      world.getBlockAt(px, y + 1, cz - 4).setType(Material.CHISELED_POLISHED_BLACKSTONE, false);
      world.getBlockAt(px, y + 2, cz - 4).setType(Material.POLISHED_BLACKSTONE_BRICKS, false);
      world.getBlockAt(px, y + 3, cz - 4).setType(Material.POLISHED_BLACKSTONE_BRICKS, false);
      world.getBlockAt(px, y + 4, cz - 4).setType(Material.CHISELED_POLISHED_BLACKSTONE, false);
      world.getBlockAt(px, y + 5, cz - 4).setType(Material.CALCITE, false);
      world.getBlockAt(px, y + 6, cz - 4).setType(Material.AMETHYST_BLOCK, false);
      setData(world, px, y + 7, cz - 4, Material.SOUL_LANTERN, "hanging=false");
    }
    // Arch crown over the portal
    for (int px = cx - 2; px <= cx + 1; px++) {
      world.getBlockAt(px, y + 5, cz - 4).setType(Material.POLISHED_BLACKSTONE_BRICKS, false);
      setData(world, px, y + 6, cz - 4, Material.POLISHED_BLACKSTONE_BRICK_SLAB, "type=bottom");
    }
    world.getBlockAt(cx - 1, y + 5, cz - 4).setType(Material.CHISELED_POLISHED_BLACKSTONE, false);
    world.getBlockAt(cx, y + 5, cz - 4).setType(Material.CHISELED_POLISHED_BLACKSTONE, false);
    setData(world, cx - 2, y + 5, cz - 3, Material.POLISHED_BLACKSTONE_BRICK_STAIRS, "facing=north,half=top");
    setData(world, cx + 1, y + 5, cz - 3, Material.POLISHED_BLACKSTONE_BRICK_STAIRS, "facing=north,half=top");
    setData(world, cx, y + 4, cz - 3, Material.SOUL_LANTERN, "hanging=true");
    world.getBlockAt(cx, y + 5, cz - 3).setType(Material.POLISHED_BLACKSTONE_BRICK_WALL, false);

    // Subtle amethyst clusters flanking the portal pillars
    for (int px : new int[] {cx - 4, cx + 3}) {
      world.getBlockAt(px, y + 1, cz - 4).setType(Material.AMETHYST_BLOCK, false);
      world.getBlockAt(px, y + 2, cz - 4).setType(Material.AMETHYST_CLUSTER, false);
    }

    // Hanging chains & lanterns beneath the cardinal edges of the floating island
    for (int[] c : new int[][] {{6, 0}, {-6, 0}, {0, 6}, {0, -6}}) {
      setData(world, cx + c[0], y - 1, cz + c[1], Material.IRON_CHAIN, "axis=y");
      setData(world, cx + c[0], y - 2, cz + c[1], Material.IRON_CHAIN, "axis=y");
      setData(world, cx + c[0], y - 3, cz + c[1], Material.SOUL_LANTERN, "hanging=true");
    }
  }

  private static void setData(World world, int x, int y, int z, Material material, String props) {
    Block block = world.getBlockAt(x, y, z);
    try {
      block.setBlockData(Bukkit.createBlockData(
          "minecraft:" + material.name().toLowerCase(java.util.Locale.ROOT) + "[" + props + "]"), false);
    } catch (IllegalArgumentException e) {
      block.setType(material, false);
    }
  }
}

package mc.carlton.freerpg.dimension;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;

/**
 * The landing shrine in Moonfall: a circular floating lunar island placed by the plugin (the
 * datapack cannot promise an island at the spawn), with a framed return portal. It is built when
 * the first player arrives (built once and kept), on open land near the configured place when there
 * is any, so players can walk away from it.
 */
final class MoonfallLanding {

  private static final int RADIUS = 7;
  private static final int HEADROOM = 9;
  private static final int DEPTH = 6;

  private MoonfallLanding() {
  }

  /** The height of the deck: the configured one, kept inside the world. */
  private static int deckY(World world) {
    return Math.max(world.getMinHeight() + DEPTH + 2,
        Math.min(MoonfallConfig.landingY(), world.getMaxHeight() - HEADROOM - 2));
  }

  /** The return portal: an opening of 3 by 3 in a frame of 5 by 5, on the middle line of the deck. */
  static PortalShape portalShape(int cx, int y, int cz) {
    return new PortalShape(true, cx - 1, y + 1, cz - 4, 3, 3);
  }

  /** One block of the portal arch, relative to the centre of the deck. */
  record Part(int dx, int dy, int dz, Material material, String props) {
  }

  /** The frame of the return portal and the arch around it: the same on both sides of the middle. */
  static java.util.List<Part> arch() {
    java.util.List<Part> parts = new java.util.ArrayList<>();
    for (int dx = -2; dx <= 2; dx++) {
      for (int dy = 0; dy <= 4; dy++) {
        if (Math.abs(dx) == 2 || dy == 0 || dy == 4) {
          parts.add(new Part(dx, dy, -4, Material.CRYING_OBSIDIAN, null));
        }
      }
      // the crown over the portal
      parts.add(new Part(dx, 5, -4, dx == 0 ? Material.CHISELED_POLISHED_BLACKSTONE
          : Material.POLISHED_BLACKSTONE_BRICKS, null));
      parts.add(new Part(dx, 6, -4, Material.POLISHED_BLACKSTONE_BRICK_SLAB, "type=bottom"));
    }
    for (int side : new int[] {-1, 1}) {
      Material[] pillar = {Material.CHISELED_POLISHED_BLACKSTONE, Material.POLISHED_BLACKSTONE_BRICKS,
          Material.POLISHED_BLACKSTONE_BRICKS, Material.CHISELED_POLISHED_BLACKSTONE,
          Material.CALCITE, Material.AMETHYST_BLOCK};
      for (int i = 0; i < pillar.length; i++) {
        parts.add(new Part(3 * side, i + 1, -4, pillar[i], null));
      }
      parts.add(new Part(3 * side, 7, -4, Material.SOUL_LANTERN, "hanging=false"));
      parts.add(new Part(2 * side, 5, -3, Material.POLISHED_BLACKSTONE_BRICK_STAIRS,
          "facing=north,half=top"));
      parts.add(new Part(4 * side, 1, -4, Material.AMETHYST_BLOCK, null));
      parts.add(new Part(4 * side, 2, -4, Material.AMETHYST_CLUSTER, null));
    }
    // a lantern over the middle of the opening
    parts.add(new Part(0, 5, -3, Material.POLISHED_BLACKSTONE_BRICK_WALL, null));
    parts.add(new Part(0, 4, -3, Material.SOUL_LANTERN, "hanging=true"));
    return parts;
  }

  private static void buildArch(World world, int cx, int y, int cz) {
    for (Part part : arch()) {
      if (part.props() == null) {
        world.getBlockAt(cx + part.dx(), y + part.dy(), cz + part.dz()).setType(part.material(), false);
      } else {
        setData(world, cx + part.dx(), y + part.dy(), cz + part.dz(), part.material(), part.props());
      }
    }
  }

  /** The return portal of older versions: 2 wide, so it stood half a block beside the middle. */
  static PortalShape oldPortalShape(int cx, int y, int cz) {
    return new PortalShape(true, cx - 1, y + 1, cz - 4, 2, 3);
  }

  /** Replaces the off-centre portal of a shrine from an older version. */
  private static void centrePortal(World world, int cx, int y, int cz) {
    for (int[] block : oldPortalShape(cx, y, cz).frame()) {
      if (world.getBlockAt(block[0], block[1], block[2]).getType() != Material.CRYING_OBSIDIAN) {
        return; // the centred portal has its opening where the old one had its right side
      }
    }
    for (int dx = -4; dx <= 4; dx++) {
      for (int dy = 1; dy <= 7; dy++) {
        world.getBlockAt(cx + dx, y + dy, cz - 4).setType(Material.AIR, false);
        world.getBlockAt(cx + dx, y + dy, cz - 3).setType(Material.AIR, false);
      }
    }
    buildArch(world, cx, y, cz);
    MoonfallPortals.createLanding(world, portalShape(cx, y, cz));
  }

  /** The centre of a shrine's deck. */
  record Shrine(int x, int y, int z) {

    static java.util.Optional<Shrine> parse(String text) {
      String[] parts = text.split(";");
      try {
        return parts.length != 3 ? java.util.Optional.empty() : java.util.Optional.of(new Shrine(
            Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2])));
      } catch (NumberFormatException e) {
        return java.util.Optional.empty();
      }
    }

    String format() {
      return x + ";" + y + ";" + z;
    }
  }

  private static final java.util.Set<Shrine> SHRINES = new java.util.LinkedHashSet<>();

  private static void remember(Shrine shrine) {
    if (SHRINES.add(shrine)) {
      MoonfallManager.saveShrines(SHRINES.stream().map(Shrine::format).toList());
    }
  }

  /**
   * Registers the return portals of the shrines that were built before a restart, so they work (and
   * are protected) for players who are already inside. That includes a shrine from before landing.x,
   * y or z was changed. Never builds anything or generates chunks.
   */
  static void restore(World world) {
    java.util.Set<Shrine> known = new java.util.LinkedHashSet<>();
    for (String line : MoonfallManager.savedShrines()) {
      Shrine.parse(line).ifPresent(known::add);
    }
    known.add(configured(world));
    chosen(world).ifPresent(known::add);
    SHRINES.clear();
    for (Shrine shrine : known) {
      if (world.isChunkGenerated(shrine.x() >> 4, shrine.z() >> 4)
          && world.getBlockAt(shrine.x(), shrine.y(), shrine.z()).getType()
          == Material.CHISELED_DEEPSLATE) {
        remember(shrine);
        centrePortal(world, shrine.x(), shrine.y(), shrine.z());
        MoonfallPortals.register(world, portalShape(shrine.x(), shrine.y(), shrine.z()), true);
      }
    }
  }

  /** Whether this block belongs to the shrine: the island, its deck and the air above it. */
  static boolean contains(Block block) {
    for (Shrine shrine : SHRINES) {
      if (inside(block.getX() - shrine.x(), block.getY() - shrine.y(), block.getZ() - shrine.z())) {
        return true;
      }
    }
    return false;
  }

  /** The same for a position relative to the centre of the deck. */
  static boolean inside(int dx, int dy, int dz) {
    return dy >= -DEPTH && dy <= HEADROOM && Math.hypot(dx, dz) <= RADIUS + 0.6;
  }

  /** Repairs the column players arrive in: solid ground, and room to stand. */
  private static void clearArrival(World world, int x, int y, int z) {
    Block floor = world.getBlockAt(x, y, z);
    if (floor.isPassable()) {
      floor.setType(Material.CALCITE, false);
    }
    for (int h = 1; h <= 2; h++) {
      Block room = world.getBlockAt(x, y + h, z);
      if (!room.getType().isAir()) {
        room.setType(Material.AIR, false);
      }
    }
  }

  /** How far from landing.x and landing.z the shrine may be built. */
  static final int SEARCH_REACH = 40;
  private static final StructureSite.Rules SITE_RULES =
      new StructureSite.Rules(9, 12, 4, 1, 3, 0.25, 0.04);

  private static Shrine configured(World world) {
    return new Shrine(MoonfallConfig.landingX(), deckY(world), MoonfallConfig.landingZ());
  }

  /** The shrine that was chosen for the present landing setting. */
  private static java.util.Optional<Shrine> chosen(World world) {
    return chosen(MoonfallManager.savedLanding(), configured(world));
  }

  static java.util.Optional<Shrine> chosen(String saved, Shrine setting) {
    String[] parts = saved.split("=");
    return parts.length == 2 && parts[0].equals(setting.format()) ? Shrine.parse(parts[1])
        : java.util.Optional.empty();
  }

  private static boolean isBuilt(World world, Shrine shrine) {
    return world.getBlockAt(shrine.x(), shrine.y(), shrine.z()).getType() == Material.CHISELED_DEEPSLATE;
  }

  /** Whether a shrine, or the place where the first one will be built, is this close to (x, z). */
  static boolean isNear(int x, int z, double distance) {
    for (Shrine shrine : SHRINES) {
      if (Math.hypot(shrine.x() - (double) x, shrine.z() - (double) z) < distance) {
        return true;
      }
    }
    return false;
  }

  /** The shrine where players arrive now; it is built when it does not exist. */
  private static Shrine current(World world) {
    Shrine setting = configured(world);
    Shrine shrine = chosen(world).filter(s -> isBuilt(world, s)).orElse(null);
    if (shrine != null) {
      return shrine;
    }
    if (isBuilt(world, setting)) { // from before the shrine looked for land
      return setting;
    }
    StructureSite site = MoonfallConfig.landingFindLand() ? findSite(world) : null;
    if (site != null) {
      return buildOnLand(world, site);
    }
    shrine = new Shrine(setting.x(), MoonfallConfig.landingFindLand() ? freeHeight(world, setting)
        : setting.y(), setting.z());
    build(world, shrine.x(), shrine.y(), shrine.z());
    MoonfallManager.saveLanding(setting.format() + "=" + shrine.format());
    return shrine;
  }

  /** Builds a new shrine on better land and lets players arrive there. Returns false without such land. */
  static boolean move(World world) {
    StructureSite site = findSite(world);
    if (site == null) {
      return false;
    }
    buildOnLand(world, site);
    return true;
  }

  private static Shrine buildOnLand(World world, StructureSite site) {
    Shrine shrine = new Shrine(site.x(), site.base(), site.z());
    java.util.Set<MoonfallLandscape.Pos> removed =
        MoonfallLandscape.fit(world, MoonfallLandscape.LANDING, site.x(), site.z(), site.base());
    build(world, shrine.x(), shrine.y(), shrine.z());
    MoonfallStructures.buildRamp(world, site, Blueprint.Dir.SOUTH, RADIUS + 1, 7,
        Material.POLISHED_BLACKSTONE_BRICK_STAIRS, Material.BLACKSTONE);
    MoonfallLandscape.tidy(world, site.x(), site.z(), MoonfallLandscape.LANDING.reach(), removed);
    MoonfallManager.saveLanding(configured(world).format() + "=" + shrine.format());
    return shrine;
  }

  /**
   * Open land near the setting with a way out to the south, where the steps are; the nearest ring that
   * has any wins, so few chunks are loaded. Null when there is none.
   */
  private static StructureSite findSite(World world) {
    int cx = MoonfallConfig.landingX();
    int cz = MoonfallConfig.landingZ();
    for (int ring = 0; ring <= SEARCH_REACH; ring += 8) {
      StructureSite best = null;
      for (int dx = -ring; dx <= ring; dx += 8) {
        for (int dz = -ring; dz <= ring; dz += 8) {
          if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) {
            continue;
          }
          StructureSite site = StructureSite.rate((x, z) -> MoonfallStructures.landHeight(world, x, z),
              cx + dx, cz + dz, SITE_RULES).orElse(null);
          if (site != null && isUsable(world, site)
              && (best == null || site.badness() < best.badness())) {
            best = site;
          }
        }
      }
      if (best != null) {
        return best;
      }
    }
    return null;
  }

  private static boolean isUsable(World world, StructureSite site) {
    int south = java.util.Arrays.asList(StructureSite.DIRS).indexOf(Blueprint.Dir.SOUTH);
    int reach = MoonfallLandscape.LANDING.reach();
    return site.gates()[south] != StructureSite.NO_GATE
        && site.base() + HEADROOM + 2 < world.getMaxHeight()
        && site.base() - DEPTH > world.getMinHeight()
        && !isNear(site.x(), site.z(), 2.0 * reach)
        && !MoonfallStructures.isNearSpot(site.x(), site.z(), reach + 25)
        && !MoonfallStructures.areaHasPlacedBlocks(world, site.x(), site.z(), reach, site.base());
  }

  /** The configured height, or on top of the land when that would be inside rock. */
  private static int freeHeight(World world, Shrine setting) {
    int top = StructureSite.VOID;
    for (int dx = -RADIUS; dx <= RADIUS; dx += 2) {
      for (int dz = -RADIUS; dz <= RADIUS; dz += 2) {
        top = Math.max(top, MoonfallStructures.landHeight(world, setting.x() + dx, setting.z() + dz));
      }
    }
    return top < setting.y() ? setting.y() : Math.min(top, world.getMaxHeight() - HEADROOM - 2);
  }

  /** Makes sure the platform exists and returns where arriving players stand. */
  static Location arrival(World world) {
    Shrine shrine = current(world);
    int cx = shrine.x();
    int cz = shrine.z();
    int y = shrine.y();
    Location arrival = new Location(world, cx + 0.5, y + 1, cz + 2.5, 180f, 0f);
    remember(shrine);
    clearArrival(world, cx, y, cz + 2);
    centrePortal(world, cx, y, cz);
    PortalShape portal = portalShape(cx, y, cz);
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
          MoonfallLandscape.empty(world.getBlockAt(cx + dx, y + h, cz + dz));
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

    buildArch(world, cx, y, cz);

    // Hanging chains & lanterns beneath the cardinal edges, where the island floats
    for (int[] c : new int[][] {{6, 0}, {-6, 0}, {0, 6}, {0, -6}}) {
      if (!world.getBlockAt(cx + c[0], y - 3, cz + c[1]).getType().isAir()) {
        continue;
      }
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

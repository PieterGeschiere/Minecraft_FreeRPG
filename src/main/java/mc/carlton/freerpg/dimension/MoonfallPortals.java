package mc.carlton.freerpg.dimension;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.logging.Level;
import mc.carlton.freerpg.core.info.server.BlockProtection;
import mc.carlton.freerpg.core.serverFileManagement.SafeYaml;
import org.bukkit.Axis;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Orientable;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPhysicsEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityPortalEnterEvent;
import org.bukkit.event.entity.EntityPortalEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;

/**
 * The portals to Moonfall. They work like Nether portals but are framed with crying obsidian (same
 * size limits, see {@link PortalShape}) and are lit with flint and steel or a fire charge. They are
 * filled with Nether portal blocks, so they look and sound the same; the plugin cancels the Nether
 * trip and the block checks of the game and sends the player to Moonfall instead. A portal inside
 * Moonfall (on the landing island) brings the player back.
 */
public final class MoonfallPortals implements Listener {

  /** One portal: where it is and whether it is the return portal of the landing island. */
  record Portal(UUID world, PortalShape shape, boolean landing) {
  }

  private static final List<Portal> PORTALS = new ArrayList<>();
  private static Plugin plugin;

  // ------------------------------------------------------------------ registry

  static void load(Plugin owner) {
    plugin = owner;
    PORTALS.clear();
    File file = new File(owner.getDataFolder(), "moonfall-portals.yml");
    if (!file.exists()) {
      return;
    }
    for (String line : SafeYaml.load(file).getStringList("portals")) {
      int split = line.indexOf(';');
      if (split <= 0) {
        continue;
      }
      try {
        UUID world = UUID.fromString(line.substring(0, split));
        PortalShape.parse(line.substring(split + 1))
            .ifPresent(shape -> PORTALS.add(new Portal(world, shape, false)));
      } catch (IllegalArgumentException ignored) {
        // a bad line is skipped
      }
    }
  }

  private static void save() {
    if (plugin == null) {
      return;
    }
    List<String> lines = new ArrayList<>();
    for (Portal portal : PORTALS) {
      if (!portal.landing()) { // the landing portal is rebuilt with the world
        lines.add(portal.world() + ";" + portal.shape().format());
      }
    }
    YamlConfiguration yaml = new YamlConfiguration();
    yaml.set("portals", lines);
    try {
      SafeYaml.save(yaml, new File(plugin.getDataFolder(), "moonfall-portals.yml"));
    } catch (IOException e) {
      plugin.getLogger().log(Level.WARNING, "Moonfall: could not save the portals", e);
    }
  }

  static void register(World world, PortalShape shape, boolean landing) {
    for (Portal portal : PORTALS) {
      if (portal.world().equals(world.getUID()) && portal.shape().equals(shape)) {
        return;
      }
    }
    PORTALS.add(new Portal(world.getUID(), shape, landing));
    if (!landing) {
      save();
    }
  }

  private static Portal interiorAt(World world, int x, int y, int z) {
    for (Portal portal : PORTALS) {
      if (portal.world().equals(world.getUID()) && portal.shape().containsInterior(x, y, z)) {
        return portal;
      }
    }
    return null;
  }

  private static Portal partAt(Block block) {
    for (Portal portal : PORTALS) {
      if (portal.world().equals(block.getWorld().getUID())
          && (portal.shape().containsInterior(block.getX(), block.getY(), block.getZ())
          || portal.shape().containsFrame(block.getX(), block.getY(), block.getZ()))) {
        return portal;
      }
    }
    return null;
  }

  /** The portal whose opening is at, or right next to, this location. */
  private static Portal near(Location location) {
    World world = location.getWorld();
    if (world == null) {
      return null;
    }
    for (int dx = -1; dx <= 1; dx++) {
      for (int dy = -1; dy <= 2; dy++) {
        for (int dz = -1; dz <= 1; dz++) {
          Portal portal = interiorAt(world, location.getBlockX() + dx, location.getBlockY() + dy,
              location.getBlockZ() + dz);
          if (portal != null) {
            return portal;
          }
        }
      }
    }
    return null;
  }

  // ------------------------------------------------------------------ blocks

  private static void fill(World world, PortalShape shape) {
    Orientable data = (Orientable) Bukkit.createBlockData(Material.NETHER_PORTAL);
    data.setAxis(shape.axisX() ? Axis.X : Axis.Z);
    for (int[] cell : shape.interior()) {
      world.getBlockAt(cell[0], cell[1], cell[2]).setBlockData(data, false);
    }
  }

  /** Switches a portal off: its blocks go, the frame stays. */
  static void destroy(Portal portal) {
    World world = Bukkit.getWorld(portal.world());
    PORTALS.remove(portal);
    if (world != null) {
      for (int[] cell : portal.shape().interior()) {
        Block block = world.getBlockAt(cell[0], cell[1], cell[2]);
        if (block.getType() == Material.NETHER_PORTAL) {
          block.setType(Material.AIR, false);
        }
      }
    }
    if (!portal.landing()) {
      save();
    }
  }

  /** Creates and registers a portal on the landing island (called by {@link MoonfallLanding}). */
  static void createLanding(World world, PortalShape shape) {
    fill(world, shape);
    register(world, shape, true);
  }

  /**
   * Every few seconds: puts back portal blocks the game removed, and switches off portals whose
   * frame is gone (a piston, a command, another plugin).
   */
  static void maintain() {
    for (Portal portal : new ArrayList<>(PORTALS)) {
      World world = Bukkit.getWorld(portal.world());
      if (world == null) {
        continue;
      }
      int[] first = portal.shape().cell(0, 0);
      if (!world.isChunkLoaded(first[0] >> 4, first[2] >> 4)) {
        continue;
      }
      boolean frameIntact = true;
      for (int[] block : portal.shape().frame()) {
        if (world.getBlockAt(block[0], block[1], block[2]).getType() != Material.CRYING_OBSIDIAN) {
          frameIntact = false;
          break;
        }
      }
      if (!frameIntact) {
        if (portal.landing()) {
          for (int[] block : portal.shape().frame()) {
            world.getBlockAt(block[0], block[1], block[2]).setType(Material.CRYING_OBSIDIAN, false);
          }
          fill(world, portal.shape());
        } else {
          destroy(portal);
        }
        continue;
      }
      for (int[] cell : portal.shape().interior()) {
        if (world.getBlockAt(cell[0], cell[1], cell[2]).getType() != Material.NETHER_PORTAL) {
          fill(world, portal.shape());
          break;
        }
      }
    }
  }

  // ------------------------------------------------------------------ lighting

  private static boolean allowedWorld(World world) {
    if (!MoonfallConfig.portalEnabled() || MoonfallManager.isMoonfall(world)) {
      return false;
    }
    List<String> worlds = MoonfallConfig.portalWorlds();
    return worlds.isEmpty() ? world.getEnvironment() == World.Environment.NORMAL
        : worlds.stream().anyMatch(name -> name.equalsIgnoreCase(world.getName()));
  }

  private static PortalShape.Query query(World world) {
    return new PortalShape.Query() {
      @Override
      public boolean frame(int x, int y, int z) {
        return world.getBlockAt(x, y, z).getType() == Material.CRYING_OBSIDIAN;
      }

      @Override
      public boolean empty(int x, int y, int z) {
        Material type = world.getBlockAt(x, y, z).getType();
        return type.isAir() || type == Material.FIRE;
      }
    };
  }

  /** Flint and steel or a fire charge on any inner face of a frame block lights a complete frame. */
  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  void onLight(PlayerInteractEvent e) {
    ItemStack item = e.getItem();
    Block clicked = e.getClickedBlock();
    EquipmentSlot hand = e.getHand();
    if (e.getAction() != Action.RIGHT_CLICK_BLOCK
        || (hand != EquipmentSlot.HAND && hand != EquipmentSlot.OFF_HAND)
        || item == null || clicked == null
        || (item.getType() != Material.FLINT_AND_STEEL && item.getType() != Material.FIRE_CHARGE)
        || clicked.getType() != Material.CRYING_OBSIDIAN || !allowedWorld(clicked.getWorld())) {
      return;
    }
    Block target = clicked.getRelative(e.getBlockFace());
    if (!target.getType().isAir()) {
      return;
    }
    Player player = e.getPlayer();
    if (!player.hasPermission("freerpg.moonfall.portal.create")) {
      return;
    }
    World world = clicked.getWorld();
    PortalShape.Query query = query(world);
    Optional<PortalShape> found = PortalShape.find(query, target.getX(), target.getY(),
        target.getZ(), true);
    if (found.isEmpty()) {
      found = PortalShape.find(query, target.getX(), target.getY(), target.getZ(), false);
    }
    if (found.isEmpty()) {
      return; // not a frame: the game lights an ordinary fire
    }
    if (MoonfallManager.world() == null) {
      MoonfallText.raw(player, MoonfallManager.unavailable(player));
      return;
    }
    e.setCancelled(true);
    fill(world, found.get());
    register(world, found.get(), false);
    world.playSound(target.getLocation(), Sound.ITEM_FLINTANDSTEEL_USE, 1f, 1f);
    if (player.getGameMode() != GameMode.CREATIVE) {
      use(player, hand, item);
    }
  }

  private static void use(Player player, EquipmentSlot hand, ItemStack item) {
    if (item.getType() == Material.FIRE_CHARGE) {
      item.setAmount(item.getAmount() - 1);
      return;
    }
    ItemMeta meta = item.getItemMeta();
    if (meta instanceof Damageable damageable) {
      damageable.setDamage(damageable.getDamage() + 1);
      item.setItemMeta(damageable);
      if (damageable.getDamage() >= item.getType().getMaxDurability()) {
        if (hand == EquipmentSlot.OFF_HAND) {
          player.getInventory().setItemInOffHand(null);
        } else {
          player.getInventory().setItemInMainHand(null);
        }
        player.playSound(player.getLocation(), Sound.ENTITY_ITEM_BREAK, 1f, 1f);
      }
    }
  }

  // ------------------------------------------------------------------ keeping them alive

  /** The game removes a portal block whose frame is not an obsidian frame: ours must stay. */
  @EventHandler(ignoreCancelled = true)
  void onPhysics(BlockPhysicsEvent e) {
    if (e.getBlock().getType() == Material.NETHER_PORTAL && partAt(e.getBlock()) != null) {
      e.setCancelled(true);
    }
  }

  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  void onBreak(BlockBreakEvent e) {
    Portal portal = partAt(e.getBlock());
    if (portal != null) {
      if (portal.landing()) {
        e.setCancelled(true);
        return;
      }
      if (e instanceof BlockProtection.CheckEvent) {
        return; // only a question, the block is not broken now
      }
      Bukkit.getScheduler().runTask(plugin, () -> destroy(portal));
    }
  }

  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  void onExplode(EntityExplodeEvent e) {
    handleExplosion(e.blockList());
  }

  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  void onExplode(BlockExplodeEvent e) {
    handleExplosion(e.blockList());
  }

  private static void handleExplosion(List<Block> blocks) {
    blocks.removeIf(block -> {
      Portal portal = partAt(block);
      if (portal == null) {
        return false;
      }
      if (portal.landing()) {
        return true;
      }
      Bukkit.getScheduler().runTask(plugin, () -> destroy(portal));
      return false;
    });
  }

  /** No piglins from the portal blocks of Moonfall portals. */
  @EventHandler(ignoreCancelled = true)
  void onSpawn(CreatureSpawnEvent e) {
    if (e.getSpawnReason() == CreatureSpawnEvent.SpawnReason.NETHER_PORTAL
        && near(e.getLocation()) != null) {
      e.setCancelled(true);
    }
  }

  // ------------------------------------------------------------------ travel

  /** Stepping into a Moonfall portal: the Nether trip is cancelled and ours takes its place. */
  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  void onPortal(PlayerPortalEvent e) {
    Portal portal = near(e.getFrom());
    if (portal == null) {
      return;
    }
    e.setCancelled(true);
    e.setCanCreatePortal(false);
    travel(e.getPlayer(), portal);
  }

  /** How long a player stands in a portal before the trip, like in a Nether portal. */
  static final long PORTAL_WAIT_TICKS = 80L;

  /** A player standing in a portal: since when, when last seen in it, and whether they travelled. */
  record Stay(long since, long last, boolean done) {

    /** The next state after being seen in the portal at this tick; {@code before} may be null. */
    static Stay next(Stay before, long now) {
      // a gap means they stepped out: the wait starts again
      return before == null || now - before.last() > 5 || now < before.last()
          ? new Stay(now, now, false) : new Stay(before.since(), now, before.done());
    }

    boolean ready(long wait) {
      return !done && last - since >= wait;
    }
  }

  private static final Map<UUID, Stay> STAYS = new HashMap<>();

  static void forget(Player player) {
    STAYS.remove(player.getUniqueId());
  }

  private static boolean netherLoaded() {
    for (World world : Bukkit.getWorlds()) {
      if (world.getKey().toString().equals("minecraft:the_nether")) {
        return true;
      }
    }
    return false;
  }

  /**
   * A server without a Nether never fires the portal event, because the game finds no place to go.
   * There the plugin counts the time in the portal itself.
   */
  @EventHandler
  void onEnter(EntityPortalEnterEvent e) {
    if (!(e.getEntity() instanceof Player player) || netherLoaded()) {
      return;
    }
    Location at = e.getLocation();
    World world = at.getWorld();
    Portal portal = world == null ? null
        : interiorAt(world, at.getBlockX(), at.getBlockY(), at.getBlockZ());
    if (portal == null) {
      return;
    }
    Stay stay = Stay.next(STAYS.get(player.getUniqueId()), world.getGameTime());
    if (!stay.ready(player.getGameMode() == GameMode.CREATIVE ? 1 : PORTAL_WAIT_TICKS)) {
      STAYS.put(player.getUniqueId(), stay);
      return;
    }
    STAYS.put(player.getUniqueId(), new Stay(stay.since(), stay.last(), true));
    // not inside the event: the game is still moving the player
    Bukkit.getScheduler().runTask(plugin, () -> {
      if (player.isOnline() && !player.isDead() && player.getWorld().equals(world)) {
        travel(player, portal);
      }
    });
  }

  private static void travel(Player player, Portal portal) {
    String message;
    if (portal.landing()) {
      message = MoonfallManager.leave(player);
    } else {
      message = MoonfallManager.enter(player, exitSpot(portal, player.getLocation()));
    }
    MoonfallText.raw(player, message);
  }

  @EventHandler(priority = EventPriority.HIGH)
  void onEntityPortal(EntityPortalEvent e) {
    Entity entity = e.getEntity();
    if (near(entity.getLocation()) != null) {
      e.setCancelled(true); // mobs and items do not travel through Moonfall portals
    }
  }

  /** A safe spot just in front of the portal, on the side the player came from. */
  private static Location exitSpot(Portal portal, Location player) {
    PortalShape shape = portal.shape();
    World world = player.getWorld();
    double centerX = shape.minX() + (shape.axisX() ? shape.width() / 2.0 : 0.5);
    double centerZ = shape.minZ() + (shape.axisX() ? 0.5 : shape.width() / 2.0);
    int side = (shape.axisX() ? player.getZ() - centerZ : player.getX() - centerX) >= 0 ? 1 : -1;
    for (int attempt = 0; attempt < 2; attempt++, side = -side) {
      double x = centerX + (shape.axisX() ? 0 : side * 1.5);
      double z = centerZ + (shape.axisX() ? side * 1.5 : 0);
      Block feet = world.getBlockAt((int) Math.floor(x), shape.minY(), (int) Math.floor(z));
      if (feet.isPassable() && feet.getRelative(BlockFace.UP).isPassable()
          && !feet.getRelative(BlockFace.DOWN).isPassable()) {
        return new Location(world, x, shape.minY(), z, side > 0 ? (shape.axisX() ? 0f : -90f)
            : (shape.axisX() ? 180f : 90f), 0f);
      }
    }
    return new Location(world, centerX, shape.minY(), centerZ);
  }
}

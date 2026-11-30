package mc.carlton.freerpg.dimension;

import java.util.Collection;
import java.util.UUID;
import mc.carlton.freerpg.FreeRPG;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.WitherSkeleton;
import org.bukkit.entity.Zombie;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/**
 * The Moonwarden, the boss of Moonfall. One fight at a time. The boss is a large Wither Skeleton
 * with scaled health, a boss bar (a plain shared bar: the plugin's own bars are per player), three
 * phases that call adds, and rewards for everyone who did a fair share of the damage. Rewards have
 * a per-player cooldown and the altar has a server-wide one, so repeating the fight pays nothing.
 */
public final class MoonfallBoss implements Listener {

  private static final long ABANDON_TICKS = 600L; // 30 seconds with nobody near
  private static final double BAR_RANGE = 80.0;

  private static LivingEntity boss;
  private static BossBar bar;
  private static Location home;
  private static int phase;
  private static long aloneTicks;
  private static final MoonfallBossRules.DamageLedger LEDGER = new MoonfallBossRules.DamageLedger();

  private static NamespacedKey bossKey() {
    return new NamespacedKey(FreeRPG.getPlugin(FreeRPG.class), "moonfall_boss");
  }

  private static NamespacedKey addKey() {
    return new NamespacedKey(FreeRPG.getPlugin(FreeRPG.class), "moonfall_spawner_mob");
  }

  public static boolean active() {
    return boss != null && !boss.isDead();
  }

  // ------------------------------------------------------------------ start

  /** Starts the fight at this spot. Returns a message when it is not possible, null when it began. */
  public static String spawn(Location where, boolean byAdmin) {
    if (!MoonfallConfig.bossEnabled()) {
      return "The boss is switched off.";
    }
    World world = where.getWorld();
    if (world == null || !MoonfallManager.isMoonfall(world)) {
      return "The Moonwarden only wakes in Moonfall.";
    }
    if (active()) {
      return "The Moonwarden is already awake.";
    }
    long left = MoonfallBossRules.cooldownLeft(System.currentTimeMillis(),
        MoonfallManager.lastBossKill(), MoonfallConfig.bossRespawnMinutes() * 60_000L);
    if (left > 0 && !byAdmin) {
      return "The altar is cold. It wakes again in " + (left / 60_000 + 1) + " minute(s).";
    }
    int fighters = 0;
    for (Player player : world.getPlayers()) {
      if (player.getLocation().distanceSquared(where) <= 40 * 40) {
        fighters++;
      }
    }
    double health = MoonfallBossRules.scaledHealth(MoonfallConfig.bossHealth(), fighters,
        MoonfallConfig.bossHealthPerExtraPlayer());
    WitherSkeleton skeleton = world.spawn(where, WitherSkeleton.class,
        CreatureSpawnEvent.SpawnReason.CUSTOM, true, null);
    skeleton.setPersistent(false); // never saved: a restart ends the fight
    skeleton.setRemoveWhenFarAway(false);
    skeleton.setCanPickupItems(false);
    skeleton.setCustomName("§5The Moonwarden");
    skeleton.setCustomNameVisible(true);
    skeleton.getPersistentDataContainer().set(bossKey(), PersistentDataType.BYTE, (byte) 1);
    AttributeInstance max = skeleton.getAttribute(Attribute.MAX_HEALTH);
    if (max != null) {
      max.setBaseValue(health);
    }
    skeleton.setHealth(health);
    AttributeInstance scale = skeleton.getAttribute(Attribute.SCALE);
    if (scale != null) {
      scale.setBaseValue(MoonfallConfig.bossScale());
    }
    AttributeInstance knockback = skeleton.getAttribute(Attribute.KNOCKBACK_RESISTANCE);
    if (knockback != null) {
      knockback.setBaseValue(1.0);
    }
    boss = skeleton;
    home = where.clone();
    phase = 0;
    aloneTicks = 0;
    LEDGER.clear();
    bar = Bukkit.createBossBar("§5The Moonwarden", BarColor.PURPLE, BarStyle.SEGMENTED_6);
    for (Player player : world.getPlayers()) {
      bar.addPlayer(player);
      player.sendTitle("§5The Moonwarden", "§7The moon cracks open.", 10, 60, 20);
      player.playSound(player.getLocation(), Sound.ENTITY_WITHER_SPAWN, 0.6f, 0.7f);
    }
    return null;
  }

  // ------------------------------------------------------------------ the fight

  /** Called every 10 ticks by the manager. */
  static void tick(World world) {
    if (boss == null) {
      return;
    }
    if (boss.isDead() || !boss.isValid() || !world.equals(boss.getWorld())) {
      if (!boss.isDead()) {
        cancel("The Moonwarden vanished.");
      }
      return;
    }
    double max = boss.getAttribute(Attribute.MAX_HEALTH) == null ? 1.0
        : boss.getAttribute(Attribute.MAX_HEALTH).getValue();
    double fraction = Math.max(0.0, Math.min(1.0, boss.getHealth() / max));
    bar.setProgress(fraction);
    Collection<Player> near = nearbyPlayers(BAR_RANGE);
    for (Player player : world.getPlayers()) {
      if (near.contains(player)) {
        bar.addPlayer(player);
      } else {
        bar.removePlayer(player);
      }
    }
    aloneTicks = near.isEmpty() ? aloneTicks + 10 : 0;
    if (MoonfallBossRules.abandoned(aloneTicks, ABANDON_TICKS)) {
      cancel("The Moonwarden sank back into the fog.");
      return;
    }
    if (boss.getLocation().getY() < home.getY() - 40) {
      boss.teleport(home); // fell off the island: never lose the boss to the void
    }
    int now = MoonfallBossRules.phaseFor(fraction);
    while (phase < now) {
      phase++;
      enterPhase(phase);
    }
  }

  private static Collection<Player> nearbyPlayers(double range) {
    java.util.List<Player> list = new java.util.ArrayList<>();
    for (Player player : boss.getWorld().getPlayers()) {
      if (player.getGameMode() != org.bukkit.GameMode.SPECTATOR
          && player.getLocation().distanceSquared(boss.getLocation()) <= range * range) {
        list.add(player);
      }
    }
    return list;
  }

  private static void enterPhase(int number) {
    for (Player player : nearbyPlayers(BAR_RANGE)) {
      player.sendMessage("§9[Moonfall] §5The Moonwarden roars (phase " + (number + 1) + ").");
      player.playSound(player.getLocation(), Sound.ENTITY_WITHER_AMBIENT, 0.8f, 0.6f);
    }
    boss.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 20 * 600, number - 1, false, false));
    for (int i = 0; i < MoonfallConfig.bossAddsPerPhase(); i++) {
      Location around = boss.getLocation().add(Math.cos(i * 2.1) * 3, 0, Math.sin(i * 2.1) * 3);
      Zombie add = boss.getWorld().spawn(around, Zombie.class,
          CreatureSpawnEvent.SpawnReason.CUSTOM, true, null);
      add.setPersistent(false);
      add.setBaby(false);
      // adds pay nothing, like spawner mobs
      add.getPersistentDataContainer().set(addKey(), PersistentDataType.BYTE, (byte) 1);
    }
  }

  /** Ends the fight without rewards: the boss and its bar are removed. */
  public static void cancel(String reason) {
    LivingEntity ended = boss;
    boss = null;
    if (bar != null) {
      bar.removeAll();
      bar = null;
    }
    if (ended != null && !ended.isDead()) {
      for (Player player : ended.getWorld().getPlayers()) {
        if (player.getLocation().distanceSquared(ended.getLocation()) <= BAR_RANGE * BAR_RANGE) {
          player.sendMessage("§9[Moonfall] §f" + reason);
        }
      }
      ended.remove();
    }
    LEDGER.clear();
  }

  // ------------------------------------------------------------------ damage and death

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  void onDamage(EntityDamageByEntityEvent e) {
    if (boss == null || !e.getEntity().getUniqueId().equals(boss.getUniqueId())) {
      return;
    }
    Entity damager = e.getDamager();
    if (damager instanceof Projectile projectile && projectile.getShooter() instanceof Entity shooter) {
      damager = shooter;
    }
    if (damager instanceof Player player) {
      // the event runs before the health drops: never count more than what was left
      LEDGER.add(player.getUniqueId(), Math.min(e.getFinalDamage(), boss.getHealth()));
    }
  }

  @EventHandler(priority = EventPriority.HIGH)
  void onDeath(EntityDeathEvent e) {
    if (boss == null || !e.getEntity().getUniqueId().equals(boss.getUniqueId())) {
      return;
    }
    e.getDrops().clear();
    e.setDroppedExp(0);
    World world = boss.getWorld();
    long now = System.currentTimeMillis();
    long cooldown = MoonfallConfig.bossRewardCooldownMinutes() * 60_000L;
    for (UUID id : LEDGER.eligible(MoonfallConfig.bossMinShare())) {
      Player player = Bukkit.getPlayer(id);
      if (player == null || !player.isOnline() || !world.equals(player.getWorld())) {
        continue;
      }
      long left = MoonfallBossRules.cooldownLeft(now, MoonfallProgress.bossRewardAt(id), cooldown);
      if (left > 0) {
        player.sendMessage("§9[Moonfall] §fThe Moonwarden falls. Its reward is spent for "
            + (left / 60_000 + 1) + " more minute(s).");
        continue;
      }
      MoonfallProgress.setBossRewardAt(id, now);
      give(player, MoonfallItems.shard(Math.max(1, MoonfallConfig.bossRewardShards())),
          MoonfallConfig.bossRewardShards() > 0);
      give(player, MoonfallItems.resin(Math.max(1, MoonfallConfig.bossRewardResin())),
          MoonfallConfig.bossRewardResin() > 0);
      player.giveExp(MoonfallConfig.bossRewardExp());
      player.sendMessage("§9[Moonfall] §5The Moonwarden falls. §fYour reward is yours.");
      player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
    }
    MoonfallManager.setLastBossKill(now);
    boss = null;
    if (bar != null) {
      bar.removeAll();
      bar = null;
    }
    LEDGER.clear();
  }

  private static void give(Player player, ItemStack item, boolean wanted) {
    if (!wanted) {
      return;
    }
    for (ItemStack left : player.getInventory().addItem(item).values()) {
      player.getWorld().dropItemNaturally(player.getLocation(), left);
    }
  }

  // ------------------------------------------------------------------ the altar

  /** Right-click the altar block with enough shards in hand to call the boss. */
  @EventHandler(ignoreCancelled = true)
  void onAltar(PlayerInteractEvent e) {
    if (e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getHand() != EquipmentSlot.HAND
        || e.getClickedBlock() == null || !MoonfallConfig.bossEnabled()
        || !MoonfallManager.isMoonfall(e.getClickedBlock().getWorld())
        || !e.getClickedBlock().getType().name().equalsIgnoreCase(MoonfallConfig.bossAltarBlock())) {
      return;
    }
    e.setUseInteractedBlock(Event.Result.DENY);
    Player player = e.getPlayer();
    int cost = MoonfallConfig.bossAltarShards();
    ItemStack hand = player.getInventory().getItemInMainHand();
    if (cost > 0 && (!MoonfallItems.isShard(hand) || hand.getAmount() < cost)) {
      player.sendMessage("§9[Moonfall] §fThe altar wants " + cost
          + " " + MoonfallItems.shardMaterial().name().toLowerCase().replace('_', ' ')
          + "s, held in your hand.");
      return;
    }
    String problem = spawn(e.getClickedBlock().getLocation().add(0.5, 2.0, 0.5), false);
    if (problem != null) {
      player.sendMessage("§9[Moonfall] §f" + problem);
      return;
    }
    // pay only after the boss really woke up
    if (cost > 0) {
      hand.setAmount(hand.getAmount() - cost);
      player.getInventory().setItemInMainHand(hand.getAmount() <= 0 ? null : hand);
    }
  }

  static boolean isBossEntity(Entity entity) {
    return entity != null && entity.getType() == EntityType.WITHER_SKELETON
        && entity.getPersistentDataContainer().has(bossKey(), PersistentDataType.BYTE);
  }
}

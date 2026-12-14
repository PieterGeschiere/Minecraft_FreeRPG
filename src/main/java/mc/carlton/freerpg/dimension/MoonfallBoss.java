package mc.carlton.freerpg.dimension;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import mc.carlton.freerpg.FreeRPG;
import mc.carlton.freerpg.core.info.player.ChangeStats;
import mc.carlton.freerpg.party.XpShareGuard;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.WitherSkeleton;
import org.bukkit.entity.WitherSkull;
import org.bukkit.entity.Zombie;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

/**
 * The Moonwarden, the boss of Moonfall. One fight at a time. Summoned at a Moon Arena altar, the
 * Moonwarden is an armored, scaled Wither Skeleton with three phases, telegraphed lunar abilities
 * (Lunar Shockwave, Shadow Leap, and arena-safe Lunar Wither Bolts), themed Lunar Shade adds, and
 * FreeRPG + vanilla rewards for every fighter who dealt a fair share of damage.
 */
public final class MoonfallBoss implements Listener {

  private static final long ABANDON_TICKS = 600L; // 30 seconds with nobody near
  private static final double BAR_RANGE = 80.0;
  private static final double SHOCKWAVE_RADIUS = 7.5;
  private static final Random RANDOM = new Random();

  private static final List<Enchantment> RARE_ENCHANTS = List.of(
      Enchantment.MENDING,
      Enchantment.UNBREAKING,
      Enchantment.SHARPNESS,
      Enchantment.PROTECTION,
      Enchantment.EFFICIENCY,
      Enchantment.FORTUNE,
      Enchantment.LOOTING,
      Enchantment.FEATHER_FALLING,
      Enchantment.SOUL_SPEED
  );

  private static LivingEntity boss;
  private static BossBar bar;
  private static Location home;
  private static int phase;
  private static long aloneTicks;
  private static long shockwaveCooldown;
  private static boolean shockwaveCharging;
  private static long leapCooldown;
  private static long boltCooldown;
  private static final MoonfallBossRules.DamageLedger LEDGER = new MoonfallBossRules.DamageLedger();
  private static final Set<UUID> ADDS = new HashSet<>();

  private static NamespacedKey bossKey() {
    return new NamespacedKey(FreeRPG.getPlugin(FreeRPG.class), "moonfall_boss");
  }

  private static NamespacedKey addKey() {
    return new NamespacedKey(FreeRPG.getPlugin(FreeRPG.class), "moonfall_spawner_mob");
  }

  private static NamespacedKey projectileKey() {
    return new NamespacedKey(FreeRPG.getPlugin(FreeRPG.class), "moonfall_boss_projectile");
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
        CreatureSpawnEvent.SpawnReason.CUSTOM, true,
        spawned -> spawned.getPersistentDataContainer().set(bossKey(), PersistentDataType.BYTE, (byte) 1));
    skeleton.setPersistent(false); // never saved: a restart ends the fight
    skeleton.setRemoveWhenFarAway(false);
    skeleton.setCanPickupItems(false);
    skeleton.setCustomName("§5The Moonwarden");
    skeleton.setCustomNameVisible(true);
    equipBoss(skeleton);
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
    shockwaveCooldown = 100;
    shockwaveCharging = false;
    leapCooldown = 80;
    boltCooldown = 90;
    LEDGER.clear();
    ADDS.clear();
    bar = Bukkit.createBossBar("§5The Moonwarden", BarColor.PURPLE, BarStyle.SEGMENTED_6);
    spawnRing(where, Particle.SOUL_FIRE_FLAME, 3.5, 28);
    spawnRing(where.clone().add(0, 1.0, 0), Particle.END_ROD, 2.5, 20);
    for (Player player : world.getPlayers()) {
      bar.addPlayer(player);
      player.sendTitle("§5The Moonwarden", "§7The moon cracks open.", 10, 60, 20);
      player.playSound(player.getLocation(), Sound.ENTITY_WITHER_SPAWN, 0.6f, 0.7f);
    }
    return null;
  }

  private static void equipBoss(WitherSkeleton skeleton) {
    EntityEquipment eq = skeleton.getEquipment();
    if (eq == null) {
      return;
    }
    ItemStack sword = new ItemStack(Material.NETHERITE_SWORD);
    sword.addUnsafeEnchantment(Enchantment.SHARPNESS, 2);
    ItemStack helm = new ItemStack(Material.NETHERITE_HELMET);
    helm.addUnsafeEnchantment(Enchantment.PROTECTION, 1);
    ItemStack chest = new ItemStack(Material.NETHERITE_CHESTPLATE);
    chest.addUnsafeEnchantment(Enchantment.PROTECTION, 1);
    ItemStack legs = new ItemStack(Material.NETHERITE_LEGGINGS);
    ItemStack boots = new ItemStack(Material.NETHERITE_BOOTS);
    eq.setItemInMainHand(sword);
    eq.setHelmet(helm);
    eq.setChestplate(chest);
    eq.setLeggings(legs);
    eq.setBoots(boots);
    eq.setItemInMainHandDropChance(0f);
    eq.setHelmetDropChance(0f);
    eq.setChestplateDropChance(0f);
    eq.setLeggingsDropChance(0f);
    eq.setBootsDropChance(0f);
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
    // Ambient lunar aura
    Location center = boss.getLocation().add(0, 1.2, 0);
    world.spawnParticle(Particle.SOUL_FIRE_FLAME, center, 3, 0.5, 0.8, 0.5, 0.01);
    world.spawnParticle(Particle.PORTAL, center, 6, 0.6, 0.9, 0.6, 0.05);
    tickAbilities(world, near);
  }

  private static void tickAbilities(World world, Collection<Player> near) {
    List<Player> fighters = new ArrayList<>();
    for (Player p : near) {
      if (p.getGameMode() == GameMode.SURVIVAL || p.getGameMode() == GameMode.ADVENTURE) {
        fighters.add(p);
      }
    }
    if (fighters.isEmpty()) {
      shockwaveCharging = false;
      return;
    }

    // 1) Telegraphed Lunar Shockwave
    if (shockwaveCharging) {
      shockwaveCharging = false;
      unleashShockwave(world, fighters);
      shockwaveCooldown = Math.max(100, 160 - phase * 30L);
    } else {
      shockwaveCooldown -= 10;
      if (shockwaveCooldown <= 0 && hasPlayerWithin(fighters, SHOCKWAVE_RADIUS + 2.0)) {
        shockwaveCharging = true;
        spawnRing(boss.getLocation().add(0, 0.4, 0), Particle.END_ROD, SHOCKWAVE_RADIUS, 36);
        spawnRing(boss.getLocation().add(0, 1.2, 0), Particle.WITCH, 3.0, 24);
        world.playSound(boss.getLocation(), Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, 1.2f, 0.6f);
      }
    }

    // 2) Shadow Leap against ranged kiting / pillar cheesing
    leapCooldown -= 10;
    if (leapCooldown <= 0 && !shockwaveCharging) {
      Player target = nearest(fighters);
      if (target != null) {
        double distSq = target.getLocation().distanceSquared(boss.getLocation());
        if (distSq >= 9.0 * 9.0 && distSq <= 26.0 * 26.0) {
          performShadowLeap(world, target);
          leapCooldown = Math.max(90, 130 - phase * 20L);
        }
      }
    }

    // 3) Lunar Wither Bolts (Phase 2 & 3, zero block grief)
    if (phase >= 1) {
      boltCooldown -= 10;
      if (boltCooldown <= 0) {
        fireLunarBolts(world, fighters, phase >= 2 ? 2 : 1);
        boltCooldown = phase >= 2 ? 70 : 90;
      }
    }
  }

  private static void unleashShockwave(World world, List<Player> fighters) {
    Location origin = boss.getLocation();
    spawnRing(origin.clone().add(0, 0.5, 0), Particle.SOUL_FIRE_FLAME, SHOCKWAVE_RADIUS, 48);
    world.spawnParticle(Particle.EXPLOSION, origin.clone().add(0, 1.0, 0), 4, 1.5, 0.5, 1.5, 0.0);
    world.playSound(origin, Sound.ENTITY_WARDEN_SONIC_BOOM, 0.9f, 0.7f);
    double damage = 6.0 + phase * 2.0;
    for (Player p : fighters) {
      double dist = p.getLocation().distance(origin);
      if (dist <= SHOCKWAVE_RADIUS) {
        p.damage(damage, boss);
        Vector push = p.getLocation().toVector().subtract(origin.toVector()).setY(0);
        if (push.lengthSquared() < 0.01) {
          push = new Vector(1, 0, 0);
        }
        p.setVelocity(p.getVelocity().add(push.normalize().multiply(0.9).setY(0.45)));
      }
    }
  }

  private static void performShadowLeap(World world, Player target) {
    Location from = boss.getLocation();
    world.spawnParticle(Particle.PORTAL, from.clone().add(0, 1.2, 0), 25, 0.6, 1.0, 0.6, 0.2);
    world.playSound(from, Sound.ENTITY_ENDERMAN_TELEPORT, 1.2f, 0.6f);
    Vector dir = target.getLocation().toVector().subtract(from.toVector());
    double horizontal = Math.max(1.0, Math.hypot(dir.getX(), dir.getZ()));
    Vector launch = new Vector(dir.getX() / horizontal * 1.15,
        Math.min(0.85, Math.max(0.45, dir.getY() / 10.0 + 0.5)),
        dir.getZ() / horizontal * 1.15);
    boss.setVelocity(launch);
  }

  private static void fireLunarBolts(World world, List<Player> fighters, int count) {
    Location eye = boss.getEyeLocation();
    world.playSound(eye, Sound.ENTITY_WITHER_SHOOT, 0.9f, 0.8f);
    for (int i = 0; i < count; i++) {
      Player target = fighters.get(RANDOM.nextInt(fighters.size()));
      Vector aim = target.getEyeLocation().toVector().subtract(eye.toVector()).normalize();
      WitherSkull skull = world.spawn(eye.clone().add(aim.clone().multiply(1.4)), WitherSkull.class);
      skull.setShooter(boss);
      skull.setCharged(false);
      skull.setYield(0f);
      skull.setVelocity(aim.multiply(1.1));
      skull.getPersistentDataContainer().set(projectileKey(), PersistentDataType.BYTE, (byte) 1);
    }
  }

  private static boolean hasPlayerWithin(List<Player> fighters, double radius) {
    double rSq = radius * radius;
    for (Player p : fighters) {
      if (p.getLocation().distanceSquared(boss.getLocation()) <= rSq) {
        return true;
      }
    }
    return false;
  }

  private static Player nearest(List<Player> fighters) {
    Player best = null;
    double bestSq = Double.MAX_VALUE;
    for (Player p : fighters) {
      double d = p.getLocation().distanceSquared(boss.getLocation());
      if (d < bestSq) {
        bestSq = d;
        best = p;
      }
    }
    return best;
  }

  private static void spawnRing(Location center, Particle particle, double radius, int points) {
    World world = center.getWorld();
    if (world == null) {
      return;
    }
    for (int i = 0; i < points; i++) {
      double ang = i * (2.0 * Math.PI / points);
      world.spawnParticle(particle,
          center.getX() + Math.cos(ang) * radius,
          center.getY(),
          center.getZ() + Math.sin(ang) * radius,
          1, 0, 0, 0, 0);
    }
  }

  private static Collection<Player> nearbyPlayers(double range) {
    List<Player> list = new ArrayList<>();
    for (Player player : boss.getWorld().getPlayers()) {
      if (player.getGameMode() != GameMode.SPECTATOR
          && player.getLocation().distanceSquared(boss.getLocation()) <= range * range) {
        list.add(player);
      }
    }
    return list;
  }

  private static void enterPhase(int number) {
    Location at = boss.getLocation();
    spawnRing(at.clone().add(0, 0.8, 0), Particle.SOUL_FIRE_FLAME, 4.5, 36);
    spawnRing(at.clone().add(0, 1.5, 0), Particle.WITCH, 3.0, 24);
    for (Player player : nearbyPlayers(BAR_RANGE)) {
      player.sendMessage("§9[Moonfall] §5The Moonwarden roars — Phase " + (number + 1) + "!");
      player.playSound(player.getLocation(), Sound.ENTITY_WITHER_AMBIENT, 0.8f, 0.6f);
      player.playSound(player.getLocation(), Sound.ENTITY_WARDEN_ROAR, 0.5f, 0.8f);
    }
    boss.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 20 * 600, number - 1, false, false));
    for (int i = 0; i < MoonfallConfig.bossAddsPerPhase(); i++) {
      Location around = at.clone().add(Math.cos(i * 2.1) * 3.2, 0, Math.sin(i * 2.1) * 3.2);
      Zombie add = boss.getWorld().spawn(around, Zombie.class,
          CreatureSpawnEvent.SpawnReason.CUSTOM, true,
          spawned -> spawned.getPersistentDataContainer().set(addKey(), PersistentDataType.BYTE, (byte) 1));
      add.setPersistent(false);
      add.setBaby(false);
      add.setCustomName("§8Lunar Shade");
      add.setCustomNameVisible(true);
      equipShade(add);
      ADDS.add(add.getUniqueId());
    }
  }

  private static void equipShade(Zombie shade) {
    EntityEquipment eq = shade.getEquipment();
    if (eq == null) {
      return;
    }
    ItemStack chest = new ItemStack(Material.LEATHER_CHESTPLATE);
    if (chest.getItemMeta() instanceof LeatherArmorMeta meta) {
      meta.setColor(Color.fromRGB(30, 25, 65));
      chest.setItemMeta(meta);
    }
    eq.setChestplate(chest);
    eq.setItemInMainHand(new ItemStack(Material.IRON_SWORD));
    eq.setChestplateDropChance(0f);
    eq.setItemInMainHandDropChance(0f);
  }

  /** Ends the fight without rewards: the boss and its bar are removed. */
  public static void cancel(String reason) {
    LivingEntity ended = boss;
    boss = null;
    shockwaveCharging = false;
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
    for (UUID addId : ADDS) {
      Entity add = Bukkit.getEntity(addId);
      if (add != null && !add.isDead()) {
        add.remove();
      }
    }
    ADDS.clear();
    LEDGER.clear();
  }

  // ------------------------------------------------------------------ damage, projectiles and death

  /** Prevent Moonwarden projectiles from destroying blocks in the boss arena. */
  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  void onBossProjectileExplode(EntityExplodeEvent e) {
    if (e.getEntity().getPersistentDataContainer().has(projectileKey(), PersistentDataType.BYTE)) {
      e.blockList().clear();
    }
  }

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
    Location deathLoc = boss.getLocation();
    spawnRing(deathLoc.clone().add(0, 1.0, 0), Particle.END_ROD, 4.0, 40);
    spawnRing(deathLoc.clone().add(0, 0.5, 0), Particle.SOUL_FIRE_FLAME, 5.5, 48);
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
      giveRewards(player);
    }
    MoonfallManager.setLastBossKill(now);
    boss = null;
    shockwaveCharging = false;
    if (bar != null) {
      bar.removeAll();
      bar = null;
    }
    ADDS.clear();
    LEDGER.clear();
  }

  private static void giveRewards(Player player) {
    give(player, MoonfallItems.shard(Math.max(1, MoonfallConfig.bossRewardShards())),
        MoonfallConfig.bossRewardShards() > 0);
    give(player, MoonfallItems.resin(Math.max(1, MoonfallConfig.bossRewardResin())),
        MoonfallConfig.bossRewardResin() > 0);
    if (MoonfallConfig.bossRewardExp() > 0) {
      player.giveExp(MoonfallConfig.bossRewardExp());
    }
    List<String> extras = new ArrayList<>();
    int skillExp = MoonfallConfig.bossRewardSkillExp();
    if (skillExp > 0) {
      int first = skillExp / 3;
      int second = (skillExp - first) / 2;
      int third = skillExp - first - second;
      XpShareGuard.share(() -> {
        ChangeStats stats = new ChangeStats(player);
        if (first > 0) {
          stats.changeEXP("swordsmanship", first);
        }
        if (second > 0) {
          stats.changeEXP("defense", second);
        }
        if (third > 0) {
          stats.changeEXP("agility", third);
        }
      });
      extras.add("+" + skillExp + " combat skill XP");
    }
    int globalTokens = MoonfallConfig.bossRewardGlobalTokens();
    if (globalTokens > 0) {
      new ChangeStats(player).increaseTokens("global", "global", globalTokens);
      extras.add("+" + globalTokens + " Global Token" + (globalTokens == 1 ? "" : "s"));
    }
    if (MoonfallConfig.bossRewardEnchantedBook()) {
      give(player, randomRareBook(), true);
      extras.add("a rare Enchanted Book");
    }
    String detail = extras.isEmpty() ? "" : " §7(" + String.join(", ", extras) + ")";
    player.sendMessage("§9[Moonfall] §5The Moonwarden falls! §fClaim your spoils." + detail);
    player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
  }

  static ItemStack randomRareBook() {
    Enchantment enchant = RARE_ENCHANTS.get(RANDOM.nextInt(RARE_ENCHANTS.size()));
    int max = Math.max(1, enchant.getMaxLevel());
    int level = max >= 3 ? max - RANDOM.nextInt(2) : max;
    ItemStack book = new ItemStack(Material.ENCHANTED_BOOK);
    if (book.getItemMeta() instanceof EnchantmentStorageMeta meta) {
      meta.addStoredEnchant(enchant, level, false);
      book.setItemMeta(meta);
    }
    return book;
  }

  private static void give(Player player, ItemStack item, boolean wanted) {
    if (!wanted || item == null) {
      return;
    }
    for (ItemStack left : player.getInventory().addItem(item).values()) {
      player.getWorld().dropItemNaturally(player.getLocation(), left);
    }
  }

  // ------------------------------------------------------------------ the altar

  /** Right-click a registered Moon Arena altar with enough shards in hand to call the boss. */
  @EventHandler(ignoreCancelled = true)
  void onAltar(PlayerInteractEvent e) {
    if (e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getHand() != EquipmentSlot.HAND
        || e.getClickedBlock() == null || !MoonfallConfig.bossEnabled()
        || !MoonfallManager.isMoonfall(e.getClickedBlock().getWorld())
        || !e.getClickedBlock().getType().name().equalsIgnoreCase(MoonfallConfig.bossAltarBlock())
        || !MoonfallStructures.isArenaAltar(e.getClickedBlock())) {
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
    if (cost > 0 && player.getGameMode() != GameMode.CREATIVE) {
      hand.setAmount(hand.getAmount() - cost);
      player.getInventory().setItemInMainHand(hand.getAmount() <= 0 ? null : hand);
    }
  }

  static boolean isBossEntity(Entity entity) {
    return entity != null && entity.getType() == EntityType.WITHER_SKELETON
        && entity.getPersistentDataContainer().has(bossKey(), PersistentDataType.BYTE);
  }

  static boolean isAddEntity(Entity entity) {
    return entity != null && entity.getPersistentDataContainer().has(addKey(), PersistentDataType.BYTE);
  }

  static boolean isBossOrAdd(Entity entity) {
    return isBossEntity(entity) || isAddEntity(entity);
  }
}

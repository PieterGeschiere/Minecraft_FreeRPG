package mc.carlton.freerpg.dimension;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;
import java.util.stream.Stream;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * Runs Moonfall: finds the datapack world, counts its days, picks the daily modifier, applies the
 * per-player rules (Low Gravity, hunger, void rescue) and handles enter and leave.
 *
 * <p>A missing world never breaks anything: Moonfall stays off and {@link #status()} says why.
 */
public final class MoonfallManager {

  /** The list of the files of the bundled datapack (one path per line, below {@code moonfall-datapack/}). */
  private static final String DATAPACK_MANIFEST = "moonfall-datapack/files.txt";

  /** Every file of the bundled datapack, read from the manifest in the jar. */
  static List<String> datapackFiles() {
    List<String> files = new ArrayList<>();
    try (InputStream in = MoonfallManager.class.getClassLoader().getResourceAsStream(DATAPACK_MANIFEST)) {
      if (in != null) {
        for (String line : new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).split("\\R")) {
          if (!line.isBlank()) {
            files.add(line.trim());
          }
        }
      }
    } catch (IOException e) {
      // an empty list: the install reports the missing files
    }
    return files;
  }

  private static final String DATAPACK_NAME = "FreeRPG-Moonfall";
  private static final Random RANDOM = new Random();

  private static Plugin plugin;
  private static BukkitTask task;
  private static MoonfallState state = new MoonfallState();
  private static World world;
  private static String problem = "not started";
  private static int beat;
  private static MoonfallActivity activity = new MoonfallActivity(1200L, 6.0);
  private static final Map<UUID, Long> ENTERED = new HashMap<>();
  private static final Map<UUID, Long> LAST_HURT = new HashMap<>();
  private static final Map<UUID, BukkitTask> PENDING_LEAVE = new HashMap<>();
  private static final Set<UUID> ENTRY_ALLOWED = new HashSet<>();
  private static final Set<UUID> ACTIVE = new HashSet<>();

  private MoonfallManager() {
  }

  // ------------------------------------------------------------------ life cycle

  public static void initialize(Plugin owner) {
    shutdown();
    plugin = owner;
    MoonfallConfig.load(owner);
    state = loadState();
    MoonfallProgress.load(owner);
    MoonfallPortals.load(owner);
    MoonfallStructures.load(owner);
    activity = new MoonfallActivity(1200L, MoonfallConfig.activeMinMove());
    if (!MoonfallConfig.enabled()) {
      problem = "disabled in moonfall.yml";
      return;
    }
    installDatapack();
    resolveWorld();
    Bukkit.getPluginManager().registerEvents(new MoonfallListener(), owner);
    Bukkit.getPluginManager().registerEvents(new MoonfallGameplay(), owner);
    Bukkit.getPluginManager().registerEvents(new MoonfallBoss(), owner);
    Bukkit.getPluginManager().registerEvents(new MoonfallPortals(), owner);
    Bukkit.getPluginManager().registerEvents(new MoonfallStructures(), owner);
    task = Bukkit.getScheduler().runTaskTimer(owner, MoonfallManager::onBeat, 20L, 10L);
  }

  public static void shutdown() {
    if (task != null) {
      task.cancel();
      task = null;
    }
    for (Player player : Bukkit.getOnlinePlayers()) {
      MoonfallGravity.remove(player);
    }
    MoonfallBoss.cancel("The Moonwarden is gone.");
    MoonfallProgress.save();
    MoonfallStructures.shutdown();
    MoonfallEffects.clear();
    MoonfallGameplay.clear();
    ACTIVE.clear();
    activity.clear();
    if (world != null) {
      clearGlow(world);
    }
    world = null;
    ENTERED.clear();
    LAST_HURT.clear();
    for (BukkitTask pending : PENDING_LEAVE.values()) {
      pending.cancel();
    }
    PENDING_LEAVE.clear();
  }

  /** Reloads moonfall.yml without re-registering listeners. */
  public static String reload() {
    if (plugin == null) {
      return "Moonfall is not initialized.";
    }
    MoonfallConfig.load(plugin);
    activity = new MoonfallActivity(1200L, MoonfallConfig.activeMinMove());
    if (!MoonfallConfig.enabled()) {
      problem = "disabled in moonfall.yml";
      return "Reloaded moonfall.yml (Moonfall is disabled in config).";
    }
    resolveWorld();
    return world != null ? "Reloaded moonfall.yml." : "Reloaded moonfall.yml (" + problem + ").";
  }

  // ------------------------------------------------------------------ world and datapack

  /** Copies the datapack next to the main world, unless it is already there (never overwrites). */
  private static void installDatapack() {
    try {
      World main = Bukkit.getWorlds().get(0);
      // the datapacks folder is in the level folder, not in the folder of the overworld (which sits
      // inside "dimensions" on a current Paper server)
      Path target = new java.io.File(Bukkit.getWorldContainer(), main.getName()).toPath()
          .resolve("datapacks").resolve(DATAPACK_NAME);
      if (Files.exists(target)) {
        return;
      }
      List<String> files = datapackFiles();
      if (files.isEmpty()) {
        plugin.getLogger().warning("Moonfall: the datapack list is missing in the jar");
        return;
      }
      for (String file : files) {
        try (InputStream in = plugin.getResource("moonfall-datapack/" + file)) {
          if (in == null) {
            plugin.getLogger().warning("Moonfall: datapack file missing in the jar: " + file);
            deleteTree(target);
            return;
          }
          Path out = target.resolve(file);
          Files.createDirectories(out.getParent());
          Files.copy(in, out, StandardCopyOption.REPLACE_EXISTING);
        }
      }
      plugin.getLogger().info("Moonfall: datapack installed in " + target
          + ". Restart the server once so the dimension is loaded.");
    } catch (IOException | RuntimeException e) {
      plugin.getLogger().log(Level.WARNING, "Moonfall: could not install the datapack", e);
    }
  }

  /** Finds the Moonfall world by its dimension key, then by name. */
  static void resolveWorld() {
    world = null;
    NamespacedKey wanted = NamespacedKey.fromString(MoonfallConfig.dimensionKey());
    for (World candidate : Bukkit.getWorlds()) {
      if (wanted != null && wanted.equals(candidate.getKey())) {
        world = candidate;
        break;
      }
    }
    if (world == null) {
      world = Bukkit.getWorld(MoonfallConfig.worldName());
    }
    problem = world == null
        ? "the Moonfall dimension is not loaded (is the datapack installed? restart once)" : null;
    if (world == null) {
      plugin.getLogger().warning("Moonfall: " + problem);
    }
  }

  public static World world() {
    return world;
  }

  public static boolean isMoonfall(World other) {
    return world != null && other != null && other.getUID().equals(world.getUID());
  }

  /** Null when Moonfall works, otherwise the reason it does not. */
  public static String status() {
    return problem;
  }

  // ------------------------------------------------------------------ the beat

  private static void onBeat() {
    beat++;
    if (world != null && Bukkit.getWorld(world.getUID()) == null) {
      MoonfallBoss.cancel("The Moonwarden is gone.");
      world = null; // unloaded by someone else
      problem = "the Moonfall world was unloaded";
    }
    if (world == null) {
      if (beat % 300 == 0) {
        resolveWorld();
      }
      return;
    }
    try {
      tickDay();
      MoonfallBoss.tick(world);
      MoonfallEffects.beat(world, beat);
      for (Player player : world.getPlayers()) {
        tickPlayer(player);
      }
      if (currentModifier() == MoonfallModifier.GLOWING_MOBS) {
        for (Monster monster : world.getEntitiesByClass(Monster.class)) {
          if (!monster.isGlowing()) {
            monster.setGlowing(true);
          }
        }
      }
      if (beat % 4 == 0) {
        tickSpawns();
      }
      if (beat % 40 == 0) {
        MoonfallPortals.maintain();
      }
      if (beat % 20 == 0) {
        showActionBar();
      }
      if (beat % 600 == 0) {
        MoonfallProgress.save();
        MoonfallStructures.save();
      }
    } catch (RuntimeException e) {
      plugin.getLogger().log(Level.WARNING, "Moonfall beat failed", e);
    }
  }

  /** Every 2 seconds: monsters near active players. */
  private static void tickSpawns() {
    for (Player player : world.getPlayers()) {
      if (player.getGameMode() == GameMode.SPECTATOR || player.getGameMode() == GameMode.CREATIVE) {
        continue;
      }
      Location at = player.getLocation();
      if (!activity.update(player.getUniqueId(), at.getX(), at.getY(), at.getZ(),
          world.getGameTime())) {
        ACTIVE.remove(player.getUniqueId());
        continue;
      }
      ACTIVE.add(player.getUniqueId());
      if (MoonfallConfig.mobsEnabled()) {
        MoonfallSpawner.spawnNear(player);
      }
    }
  }

  /** Above the hotbar: today's modifier and the time left of the day. */
  private static void showActionBar() {
    if (!MoonfallConfig.actionBar() || !MoonfallConfig.modifiersEnabled()) {
      return;
    }
    MoonfallModifier modifier = currentModifier();
    long seconds = ticksLeftInDay() / 20;
    String text = "\u00a79Moonfall \u00a77| \u00a7f" + (modifier == null ? "A quiet day"
        : modifier.displayName()) + " \u00a77| " + seconds / 60 + "m " + seconds % 60 + "s";
    for (Player player : world.getPlayers()) {
      player.spigot().sendMessage(net.md_5.bungee.api.ChatMessageType.ACTION_BAR,
          new net.md_5.bungee.api.chat.TextComponent(text));
    }
  }

  private static void tickDay() {
    if (!MoonfallConfig.modifiersEnabled()) {
      return;
    }
    if (MoonfallBoss.active()) {
      return; // the day waits for the end of the fight: boss rules win
    }
    long now = world.getGameTime();
    if (!MoonfallDayClock.originValid(now, state.originTick)) {
      state.originTick = now;
      state.modifierDay = -1;
    }
    long day = MoonfallDayClock.dayIndex(now, state.originTick, MoonfallConfig.dayLengthTicks());
    if (day != state.modifierDay) {
      rollModifier(day);
    }
  }

  public static MoonfallModifier currentModifier() {
    return MoonfallConfig.modifiersEnabled() ? state.modifier : null;
  }

  static long lastBossKill() {
    return state.lastBossKillMillis;
  }

  static void setLastBossKill(long millis) {
    state.lastBossKillMillis = millis;
    saveState();
  }

  public static long currentDay() {
    return state.modifierDay;
  }

  public static long ticksLeftInDay() {
    if (world == null || state.originTick < 0) {
      return 0;
    }
    return MoonfallDayClock.ticksLeft(world.getGameTime(), state.originTick,
        MoonfallConfig.dayLengthTicks());
  }

  /** Picks the modifier of a new day (never yesterday's) and announces it. */
  static void rollModifier(long day) {
    MoonfallModifier previous = state.modifier;
    MoonfallModifier picked = MoonfallModifierPicker.pick(MoonfallConfig.modifierWeights(),
        previous, MoonfallConfig.noneChance(), RANDOM).orElse(null);
    setModifier(picked, day);
  }

  /** Sets the modifier now (admin command, or the day roll). */
  public static void setModifier(MoonfallModifier modifier, long day) {
    if (world != null && state.modifier == MoonfallModifier.GLOWING_MOBS) {
      clearGlow(world);
    }
    MoonfallEffects.onChange(world, state.modifier, modifier);
    state.modifier = modifier;
    state.modifierDay = day;
    saveState();
    announce(modifier);
  }

  /** Starts the next day right away (admin command). */
  public static void skipDay() {
    if (world == null) {
      return;
    }
    long length = MoonfallConfig.dayLengthTicks();
    long day = Math.max(0, state.modifierDay) + 1;
    state.originTick = world.getGameTime() - day * length;
    rollModifier(day);
  }

  private static void announce(MoonfallModifier modifier) {
    if (world == null) {
      return;
    }
    String title = modifier == null ? "A quiet day" : modifier.displayName();
    String sub = modifier == null ? "No modifier today." : modifier.description();
    for (Player player : world.getPlayers()) {
      player.sendTitle("§9Moonfall: §f" + title, "§7" + sub, 10, 70, 20);
      player.sendMessage("§9[Moonfall] §fToday: " + title + " §7- " + sub);
      player.playSound(player.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 0.8f, 0.8f);
    }
  }

  // ------------------------------------------------------------------ per player

  private static void tickPlayer(Player player) {
    if (player.getGameMode() == GameMode.SPECTATOR) {
      MoonfallGravity.remove(player);
      return;
    }
    MoonfallModifier modifier = currentModifier();
    double gravity = 0.0;
    if (inSlowfall(player)) {
      gravity = MoonfallConfig.slowfallGravity();
    }
    if (modifier == MoonfallModifier.LOW_GRAVITY) {
      gravity = MoonfallGravity.strongest(gravity, MoonfallConfig.clampGravity(
          MoonfallConfig.modifierNumber(modifier, "gravity", -0.5)));
    }
    if (gravity < 0) {
      MoonfallGravity.apply(player, gravity);
    } else {
      MoonfallGravity.remove(player);
    }
    if (modifier == MoonfallModifier.HUNGRY_NIGHT && player.getGameMode() != GameMode.CREATIVE) {
      player.setExhaustion(player.getExhaustion()
          + (float) MoonfallConfig.modifierNumber(modifier, "exhaustionPerBeat", 0.1));
    }
    rescueFromVoid(player, modifier);
  }

  private static boolean inSlowfall(Player player) {
    try {
      NamespacedKey key = player.getLocation().getBlock().getBiome().getKey();
      return key.toString().equals(MoonfallConfig.slowfallBiome());
    } catch (RuntimeException e) {
      return false;
    }
  }

  private static void rescueFromVoid(Player player, MoonfallModifier modifier) {
    if (!MoonfallConfig.voidRescue() || player.getGameMode() == GameMode.CREATIVE) {
      return;
    }
    int y = MoonfallConfig.voidRescueY();
    double damage = MoonfallConfig.voidRescueDamage();
    if (modifier == MoonfallModifier.FOG_SURGE) {
      y += (int) MoonfallConfig.modifierNumber(modifier, "rescueYBonus", 30);
      damage = MoonfallConfig.modifierNumber(modifier, "damage", 8.0);
    }
    if (player.getLocation().getY() >= y) {
      return;
    }
    player.setFallDistance(0f);
    player.teleport(MoonfallLanding.arrival(world));
    // damage last, and never lethal: the rescue must not kill
    player.setHealth(Math.max(1.0, player.getHealth() - damage));
    player.sendMessage("§9[Moonfall] §fThe fog spat you back out.");
  }

  /** Whether the player moved enough recently to count as playing (see {@link MoonfallActivity}). */
  static boolean isActive(Player player) {
    return ACTIVE.contains(player.getUniqueId());
  }

  /** Called when a player is hurt, so leaving can wait a few seconds after a fight. */
  static void markHurt(Player player) {
    LAST_HURT.put(player.getUniqueId(), System.currentTimeMillis());
  }

  static void forget(Player player) {
    UUID id = player.getUniqueId();
    LAST_HURT.remove(id);
    BukkitTask pending = PENDING_LEAVE.remove(id);
    if (pending != null) {
      pending.cancel();
    }
    MoonfallGameplay.forget(player);
  }

  // ------------------------------------------------------------------ enter and leave

  /** Where a player goes when leaving or when evacuated: their bed or the main world spawn. */
  public static Location exitLocation(Player player) {
    Location bed = player.getRespawnLocation();
    if (bed != null && bed.getWorld() != null && !isMoonfall(bed.getWorld())) {
      return bed;
    }
    return Bukkit.getWorlds().get(0).getSpawnLocation();
  }

  /** Admin command: enter without a portal. */
  public static String enter(Player player) {
    return enter(player, null);
  }

  /**
   * Enter Moonfall through a portal. {@code returnSpot} is where leaving brings the player back to.
   * Returns a message for the player when it is not possible, null when it worked.
   */
  public static String enter(Player player, Location returnSpot) {
    if (world == null) {
      return "Moonfall is not available: " + problem;
    }
    if (isMoonfall(player.getWorld())) {
      return "You are already in Moonfall.";
    }
    long now = System.currentTimeMillis();
    long cooldown = MoonfallConfig.entryCooldownSeconds() * 1000L;
    Long last = ENTERED.get(player.getUniqueId());
    if (last != null && now - last < cooldown && !player.hasPermission("freerpg.moonfall.admin")) {
      return "Wait " + ((cooldown - (now - last)) / 1000 + 1) + "s before entering again.";
    }
    ENTERED.put(player.getUniqueId(), now);
    MoonfallProgress.setReturn(player.getUniqueId(),
        returnSpot != null ? returnSpot : player.getLocation());
    ENTRY_ALLOWED.add(player.getUniqueId());
    try {
      player.teleport(MoonfallLanding.arrival(world));
    } finally {
      ENTRY_ALLOWED.remove(player.getUniqueId());
    }
    return null;
  }

  /** True while the plugin itself is sending this player in; any other teleport is refused. */
  static boolean entryAllowed(Player player) {
    return ENTRY_ALLOWED.contains(player.getUniqueId());
  }

  /** Leave Moonfall; waits a few seconds after recent damage. Returns a message for the player. */
  public static String leave(Player player) {
    if (!isMoonfall(player.getWorld())) {
      return "You are not in Moonfall.";
    }
    UUID id = player.getUniqueId();
    long delay = MoonfallConfig.leaveDelaySeconds() * 1000L;
    long wait = remainingCombatWait(id, delay);
    if (wait <= 0) {
      BukkitTask existing = PENDING_LEAVE.remove(id);
      if (existing != null) {
        existing.cancel();
      }
      teleportOut(player);
      return null;
    }
    if (PENDING_LEAVE.containsKey(id)) {
      return "You are already leaving in " + (wait / 1000 + 1) + "s.";
    }
    scheduleLeave(player, wait, delay);
    return "You were in combat. Leaving in " + (wait / 1000 + 1) + "s.";
  }

  private static long remainingCombatWait(UUID id, long delayMs) {
    Long hurt = LAST_HURT.get(id);
    return hurt == null ? 0 : Math.max(0, delayMs - (System.currentTimeMillis() - hurt));
  }

  private static void scheduleLeave(Player player, long waitMs, long delayMs) {
    UUID id = player.getUniqueId();
    long ticks = waitMs / 50 + 1;
    BukkitTask scheduled = Bukkit.getScheduler().runTaskLater(plugin, () -> {
      PENDING_LEAVE.remove(id);
      if (!player.isOnline() || !isMoonfall(player.getWorld())) {
        return;
      }
      long remaining = remainingCombatWait(id, delayMs);
      if (remaining > 0) {
        scheduleLeave(player, remaining, delayMs);
        return;
      }
      teleportOut(player);
    }, ticks);
    PENDING_LEAVE.put(id, scheduled);
  }

  private static void teleportOut(Player player) {
    MoonfallGravity.remove(player);
    Location back = MoonfallProgress.returnLocation(player.getUniqueId());
    player.teleport(back != null ? back : exitLocation(player));
  }

  // ------------------------------------------------------------------ glow

  private static void clearGlow(World target) {
    for (Monster monster : target.getEntitiesByClass(Monster.class)) {
      monster.setGlowing(false);
    }
  }

  private static void deleteTree(Path path) throws IOException {
    if (!Files.exists(path)) {
      return;
    }
    try (Stream<Path> walk = Files.walk(path)) {
      for (Path entry : walk.sorted(Comparator.reverseOrder()).toList()) {
        Files.deleteIfExists(entry);
      }
    }
  }

  // ------------------------------------------------------------------ state file

  private static File stateFile() {
    return new File(plugin.getDataFolder(), "moonfall-state.yml");
  }

  private static MoonfallState loadState() {
    File file = stateFile();
    return file.exists() ? MoonfallState.fromYaml(YamlConfiguration.loadConfiguration(file))
        : new MoonfallState();
  }

  static void saveState() {
    try {
      state.toYaml().save(stateFile());
    } catch (IOException e) {
      plugin.getLogger().log(Level.WARNING, "Moonfall: could not save the state", e);
    }
  }
}

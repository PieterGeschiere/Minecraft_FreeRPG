package mc.carlton.freerpg.dimension;

import java.io.File;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

/** Reads moonfall.yml. Every value has a built-in default, so an old or incomplete file works. */
public final class MoonfallConfig {

  private static YamlConfiguration config = new YamlConfiguration();

  private static boolean loadedOnce;
  private static String lastError;

  private MoonfallConfig() {
  }

  /** Why the last load of moonfall.yml failed, or null when it worked. */
  static String lastError() {
    return lastError;
  }

  public static void load(Plugin plugin) {
    File file = new File(plugin.getDataFolder(), "moonfall.yml");
    if (!file.exists()) {
      plugin.saveResource("moonfall.yml", false);
    }
    YamlConfiguration loaded = new YamlConfiguration();
    try {
      loaded.load(file);
      lastError = null;
    } catch (java.io.IOException | org.bukkit.configuration.InvalidConfigurationException e) {
      // never fall back to the defaults without a word; the file itself is left as it is
      lastError = "moonfall.yml cannot be read, so "
          + (loadedOnce ? "the settings from before are kept" : "DEFAULT SETTINGS are used")
          + ". Fix the file and use /frpg moonfall reload. " + e.getMessage();
      plugin.getLogger().severe("Moonfall: " + lastError);
      if (loadedOnce) {
        return;
      }
      loaded = new YamlConfiguration();
    }
    loadedOnce = true;
    loadFrom(loaded);
  }

  /** Uses an already parsed configuration (also used by the tests). */
  public static void loadFrom(YamlConfiguration loaded) {
    config = loaded;
  }

  public static boolean enabled() {
    return config.getBoolean("enabled", true);
  }

  /** Whether a changed bundled datapack replaces the installed copy. */
  public static boolean datapackAutoUpdate() {
    return config.getBoolean("datapackAutoUpdate", true);
  }

  /** The namespaced key of the dimension the datapack defines. */
  public static String dimensionKey() {
    return config.getString("dimensionKey", "moonfall:moonfall");
  }

  /** The world name to try when the world cannot be found by its key. */
  public static String worldName() {
    return config.getString("worldName", "moonfall");
  }

  public static int entryCooldownSeconds() {
    return Math.max(0, config.getInt("entry.cooldownSeconds", 60));
  }

  /** How long leaving takes after the player took damage (0 = at once). */
  public static int leaveDelaySeconds() {
    return Math.max(0, config.getInt("leave.combatDelaySeconds", 5));
  }

  public static boolean blockBeds() {
    return config.getBoolean("rules.blockBeds", true);
  }

  /** Natural healing is multiplied by this in Moonfall (1.0 = normal). */
  public static double healingMultiplier() {
    return Math.max(0.0, Math.min(1.0, config.getDouble("rules.healingMultiplier", 0.75)));
  }

  /** Whether players in Moonfall see the daily modifier above the hotbar. */
  public static boolean actionBar() {
    return config.getBoolean("dailyModifier.actionBar", true);
  }

  public static boolean elytraAllowed() {
    return config.getBoolean("rules.elytra", true);
  }

  // ------------------------------------------------------------------ void fog

  public static boolean voidRescue() {
    return config.getBoolean("voidFog.rescue", true);
  }

  public static int voidRescueY() {
    return config.getInt("voidFog.rescueY", -20);
  }

  public static double voidRescueDamage() {
    return Math.max(0.0, config.getDouble("voidFog.damage", 4.0));
  }

  // ------------------------------------------------------------------ gravity

  /** Gravity change in the Slowfall Drift biome (negative; -0.5 = half gravity). */
  public static double slowfallGravity() {
    return clampGravity(config.getDouble("slowfall.gravity", -0.5));
  }

  public static String slowfallBiome() {
    return config.getString("slowfall.biome", "moonfall:slowfall_drift");
  }

  public static double clampGravity(double value) {
    return Math.max(-0.9, Math.min(0.0, value));
  }

  // ------------------------------------------------------------------ daily modifier

  public static boolean modifiersEnabled() {
    return config.getBoolean("dailyModifier.enabled", true);
  }

  public static long dayLengthTicks() {
    return MoonfallDayClock.sanitizeLength(config.getLong("dailyModifier.dayLengthTicks", 24000L));
  }

  public static double noneChance() {
    return Math.max(0.0, Math.min(1.0, config.getDouble("dailyModifier.noneChance", 0.0)));
  }

  private static String modifierPath(MoonfallModifier modifier, String key) {
    return "dailyModifier.pool." + modifier.id() + "." + key;
  }

  /** Modifiers that are implemented and switched on, with their weights. */
  public static Map<MoonfallModifier, Integer> modifierWeights() {
    Map<MoonfallModifier, Integer> weights = new EnumMap<>(MoonfallModifier.class);
    for (MoonfallModifier modifier : MoonfallModifier.values()) {
      int weight = Math.max(0,
          config.getInt(modifierPath(modifier, "weight"), modifier.defaultWeight()));
      if (modifier.implemented() && weight > 0
          && config.getBoolean(modifierPath(modifier, "enabled"), true)) {
        weights.put(modifier, weight);
      }
    }
    return weights;
  }

  public static double modifierNumber(MoonfallModifier modifier, String key, double def) {
    return config.getDouble(modifierPath(modifier, key), def);
  }

  // ------------------------------------------------------------------ mobs and elites

  /** Whether the plugin also spawns monsters around players (the biomes already define spawns). */
  public static boolean mobsEnabled() {
    return config.getBoolean("mobs.enabled", false);
  }

  /** The most monsters near one player before no more spawn. */
  public static int mobCapPerPlayer() {
    return Math.max(0, config.getInt("mobs.capPerPlayer", 12));
  }

  /** Players who moved less than this many blocks in a minute are idle: no spawns, no star drops. */
  public static double activeMinMove() {
    return Math.max(0.0, config.getDouble("mobs.activeMinMove", 6.0));
  }

  /** Monster types with their weights (unknown names are skipped). */
  public static Map<String, Integer> mobWeights() {
    Map<String, Integer> weights = new java.util.LinkedHashMap<>();
    org.bukkit.configuration.ConfigurationSection section = config.getConfigurationSection("mobs.types");
    if (section == null) {
      weights.put("ZOMBIE", 4);
      weights.put("SKELETON", 3);
      weights.put("SPIDER", 2);
      weights.put("WITCH", 1);
      weights.put("ENDERMAN", 1);
      return weights;
    }
    for (String name : section.getKeys(false)) {
      int weight = section.getInt(name, 0);
      if (weight > 0) {
        weights.put(name.toUpperCase(Locale.ROOT), weight);
      }
    }
    return weights;
  }

  /** Extra chance (0 to 1) that a natural monster in Moonfall becomes elite, on top of elites.yml. */
  public static double extraEliteChance() {
    return Math.max(0.0, Math.min(1.0, config.getDouble("elites.extraChance", 0.12)));
  }

  // ------------------------------------------------------------------ drops

  public static double shardChance() {
    return clamp01(config.getDouble("drops.shard.chance", 0.04));
  }

  public static double shardEliteChance() {
    return clamp01(config.getDouble("drops.shard.eliteChance", 0.4));
  }

  public static double resinChance() {
    return clamp01(config.getDouble("drops.resin.chance", 0.12));
  }

  private static double clamp01(double value) {
    return Math.max(0.0, Math.min(1.0, value));
  }

  // ------------------------------------------------------------------ items

  /** The vanilla item used as shard (altar cost, vault price, rewards). */
  public static String shardItem() {
    return config.getString("items.shard", "ECHO_SHARD");
  }

  /** The vanilla item used as resin (rewards, resin blocks). */
  public static String resinItem() {
    return config.getString("items.resin", "RESIN_CLUMP");
  }

  // ------------------------------------------------------------------ boss

  public static boolean bossEnabled() {
    return config.getBoolean("boss.enabled", true);
  }

  public static double bossHealth() {
    return Math.max(20.0, config.getDouble("boss.health", 300.0));
  }

  /** Extra health per extra fighter, as a share of the base (0.5 = +50% each). */
  public static double bossHealthPerExtraPlayer() {
    return Math.max(0.0, config.getDouble("boss.healthPerExtraPlayer", 0.5));
  }

  public static double bossScale() {
    return Math.max(1.0, Math.min(4.0, config.getDouble("boss.scale", 1.5)));
  }

  /** The block that starts the fight when right-clicked with enough shards. */
  public static String bossAltarBlock() {
    return config.getString("boss.altarBlock", "CRYING_OBSIDIAN");
  }

  public static int bossAltarShards() {
    return Math.max(0, config.getInt("boss.altarShards", 5));
  }

  /** How long after a kill the altar stays dead, for the whole server. */
  public static int bossRespawnMinutes() {
    return Math.max(0, config.getInt("boss.respawnMinutes", 30));
  }

  /** How long a player must wait between boss rewards. */
  public static int bossRewardCooldownMinutes() {
    return Math.max(0, config.getInt("boss.rewardCooldownMinutes", 60));
  }

  /** The least share of the damage a player must do to be rewarded. */
  public static double bossMinShare() {
    return clamp01(config.getDouble("boss.minDamageShare", 0.05));
  }

  public static int bossRewardShards() {
    return Math.max(0, config.getInt("boss.rewards.shards", 4));
  }

  public static int bossRewardResin() {
    return Math.max(0, config.getInt("boss.rewards.resin", 3));
  }

  public static int bossRewardExp() {
    return Math.max(0, config.getInt("boss.rewards.exp", 500));
  }

  public static int bossRewardSkillExp() {
    return Math.max(0, config.getInt("boss.rewards.skillExp", 2500));
  }

  public static int bossRewardGlobalTokens() {
    return Math.max(0, config.getInt("boss.rewards.globalTokens", 1));
  }

  public static boolean bossRewardEnchantedBook() {
    return config.getBoolean("boss.rewards.enchantedBook", true);
  }

  /** How far the boss may get from the altar before it returns there. */
  public static int bossLeash() {
    return Math.max(16, Math.min(64, config.getInt("boss.leash", 28)));
  }

  /** How long the ring is shown before the shockwave hits. */
  public static int bossShockwaveWarning() {
    return Math.max(10, Math.min(100, config.getInt("boss.shockwaveWarningTicks", 30)));
  }

  /** Resin for the empowered boss; 0 switches it off. */
  public static int empoweredResin() {
    return Math.max(0, config.getInt("boss.empowered.resin", 16));
  }

  public static double empoweredHealth() {
    return Math.max(1.0, Math.min(10.0, config.getDouble("boss.empowered.healthMultiplier", 1.6)));
  }

  public static double empoweredDamage() {
    return Math.max(1.0, Math.min(5.0, config.getDouble("boss.empowered.damageMultiplier", 1.3)));
  }

  public static int empoweredRewards() {
    return Math.max(1, Math.min(10, config.getInt("boss.empowered.rewardMultiplier", 2)));
  }

  public static int empoweredAdds() {
    return Math.max(0, Math.min(6, config.getInt("boss.empowered.extraAdds", 1)));
  }

  public static int bossAddsPerPhase() {
    return Math.max(0, Math.min(12, config.getInt("boss.addsPerPhase", 3)));
  }

  // ------------------------------------------------------------------ portal

  public static boolean portalEnabled() {
    return config.getBoolean("portal.enabled", true);
  }

  /** Worlds where a Moonfall portal can be lit; empty means every normal (overworld type) world. */
  public static List<String> portalWorlds() {
    return config.getStringList("portal.worlds");
  }

  /** Whether only admins in creative mode can change the landing shrine. */
  public static boolean protectLanding() {
    return config.getBoolean("landing.protect", true);
  }

  /** Whether the altar of an arena cannot be broken. */
  public static boolean protectAltars() {
    return config.getBoolean("boss.protectAltar", true);
  }

  public static int landingX() {
    return config.getInt("landing.x", 0);
  }

  public static int landingY() {
    return config.getInt("landing.y", 100);
  }

  public static int landingZ() {
    return config.getInt("landing.z", 0);
  }

  /** Whether a new landing shrine looks for open, walkable land near landing.x and z. */
  public static boolean landingFindLand() {
    return config.getBoolean("landing.findLand", true);
  }

  // ------------------------------------------------------------------ structures

  public static boolean structuresEnabled() {
    return config.getBoolean("structures.enabled", true);
  }

  /** The chance that a new chunk gets a boss arena. */
  public static double structureChance() {
    return clamp01(config.getDouble("structures.chancePerChunk", 0.06));
  }

  /** The chance that a new chunk of a biome without arenas gets a small ruin. */
  public static double ruinChance() {
    return clamp01(config.getDouble("structures.ruinChancePerChunk", 0.02));
  }

  /** How many different items a ruin chest holds. */
  public static int ruinLootRolls() {
    return Math.max(0, Math.min(20, config.getInt("structures.ruinLootRolls", 5)));
  }

  /** The loot list of the ruins: item name to "weight min max". Empty means the built-in list. */
  public static Map<String, String> ruinLoot() {
    Map<String, String> lines = new java.util.LinkedHashMap<>();
    org.bukkit.configuration.ConfigurationSection section =
        config.getConfigurationSection("structures.ruinLoot");
    if (section != null) {
      for (String item : section.getKeys(false)) {
        lines.put(item, section.getString(item));
      }
    }
    return lines;
  }

  // ------------------------------------------------------------------ goals and resin

  public static boolean goalsEnabled() {
    return config.getBoolean("goals.enabled", true);
  }

  public static int goalReward(String goal, String key, int def) {
    return Math.max(0, config.getInt("goals." + goal + "." + key, def));
  }

  /** Resin it costs to find an arena the player has not seen; 0 switches it off. */
  public static int resinCompassCost() {
    return Math.max(0, config.getInt("items.resinCompassCost", 6));
  }

  /** Chunks around the landing island that never get a structure. */
  public static int structureLandingExclusion() {
    return Math.max(0, config.getInt("structures.landingExclusionChunks", 3));
  }

  /** Whether a structure file in plugins/FreeRPG/moonfall-structures replaces the generated one. */
  public static boolean structureFiles() {
    return config.getBoolean("structures.customFiles", true);
  }

  /** The widest a structure file may be (it is placed inside one new chunk and its surroundings). */
  public static int structureFileMaxSize() {
    return Math.max(7, Math.min(47, config.getInt("structures.maxFileSize", 31)));
  }
}

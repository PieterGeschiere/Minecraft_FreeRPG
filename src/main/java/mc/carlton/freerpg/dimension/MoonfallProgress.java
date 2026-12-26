package mc.carlton.freerpg.dimension;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.logging.Level;
import mc.carlton.freerpg.core.serverFileManagement.SafeYaml;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/**
 * Per-player Moonfall progress: the boss reward cooldown, where each player entered, boss kills,
 * found biomes and reached goals. Saved in plugins/FreeRPG/moonfall-players.yml.
 */
public final class MoonfallProgress {

  private static final Map<UUID, Long> BOSS_REWARD = new HashMap<>();
  private static final Map<UUID, String> RETURN_TO = new HashMap<>();
  private static final Map<UUID, String> NAMES = new HashMap<>();
  private static final Map<UUID, Integer> KILLS = new HashMap<>();
  private static final Map<UUID, Set<String>> BIOMES = new HashMap<>();
  private static final Map<UUID, Set<String>> GOALS = new HashMap<>();
  private static final Map<UUID, Set<Long>> ARENAS = new HashMap<>();
  private static Plugin plugin;
  private static boolean dirty;

  private MoonfallProgress() {
  }

  static void load(Plugin owner) {
    plugin = owner;
    BOSS_REWARD.clear();
    RETURN_TO.clear();
    NAMES.clear();
    KILLS.clear();
    BIOMES.clear();
    GOALS.clear();
    ARENAS.clear();
    File file = new File(owner.getDataFolder(), "moonfall-players.yml");
    if (!file.exists()) {
      return;
    }
    YamlConfiguration yaml = SafeYaml.load(file);
    ConfigurationSection players = yaml.getConfigurationSection("players");
    if (players == null) {
      return;
    }
    for (String key : players.getKeys(false)) {
      try {
        UUID id = UUID.fromString(key);
        BOSS_REWARD.put(id, Math.max(0L, players.getLong(key + ".bossRewardAt", 0L)));
        if (players.getString(key + ".name") != null) {
          NAMES.put(id, players.getString(key + ".name"));
        }
        if (players.getInt(key + ".bossKills") > 0) {
          KILLS.put(id, players.getInt(key + ".bossKills"));
        }
        BIOMES.put(id, new TreeSet<>(players.getStringList(key + ".biomes")));
        GOALS.put(id, new TreeSet<>(players.getStringList(key + ".goals")));
        ARENAS.put(id, new TreeSet<>(players.getLongList(key + ".arenas")));
        String back = players.getString(key + ".returnTo");
        if (back != null) {
          RETURN_TO.put(id, back);
        }
      } catch (IllegalArgumentException ignored) {
        // a bad key in the file is skipped
      }
    }
  }

  static void save() {
    if (plugin == null || !dirty) {
      return;
    }
    YamlConfiguration yaml = new YamlConfiguration();
    for (Map.Entry<UUID, Long> entry : BOSS_REWARD.entrySet()) {
      yaml.set("players." + entry.getKey() + ".bossRewardAt", entry.getValue());
    }
    for (Map.Entry<UUID, String> entry : RETURN_TO.entrySet()) {
      yaml.set("players." + entry.getKey() + ".returnTo", entry.getValue());
    }
    NAMES.forEach((id, name) -> yaml.set("players." + id + ".name", name));
    KILLS.forEach((id, kills) -> yaml.set("players." + id + ".bossKills", kills));
    saveSets(yaml, "biomes", BIOMES);
    saveSets(yaml, "goals", GOALS);
    saveSets(yaml, "arenas", ARENAS);
    try {
      SafeYaml.save(yaml, new File(plugin.getDataFolder(), "moonfall-players.yml"));
      dirty = false;
    } catch (IOException e) {
      plugin.getLogger().log(Level.WARNING, "Moonfall: could not save player progress", e);
    }
  }

  private static <T> void saveSets(YamlConfiguration yaml, String key, Map<UUID, Set<T>> sets) {
    sets.forEach((id, set) -> {
      if (!set.isEmpty()) {
        yaml.set("players." + id + "." + key, List.copyOf(set));
      }
    });
  }

  private static <T extends Comparable<T>> boolean add(Map<UUID, Set<T>> sets, UUID id, T value) {
    boolean added = sets.computeIfAbsent(id, k -> new TreeSet<>()).add(value);
    dirty |= added;
    return added;
  }

  /** Each of these returns whether it is new for the player. */
  static boolean addBiome(UUID id, String biome) {
    return add(BIOMES, id, biome);
  }

  static boolean addGoal(UUID id, String goal) {
    return add(GOALS, id, goal);
  }

  static boolean addArena(UUID id, long arena) {
    return add(ARENAS, id, arena);
  }

  static Set<String> biomes(UUID id) {
    return Set.copyOf(BIOMES.getOrDefault(id, Set.of()));
  }

  static Set<Long> arenas(UUID id) {
    return Set.copyOf(ARENAS.getOrDefault(id, Set.of()));
  }

  static int kills(UUID id) {
    return KILLS.getOrDefault(id, 0);
  }

  static void addKill(UUID id, String name) {
    KILLS.merge(id, 1, Integer::sum);
    if (name != null) {
      NAMES.put(id, name);
    }
    dirty = true;
  }

  /** One line of the leaderboard. */
  record Rank(String name, int kills) {
  }

  /** The players with the most boss kills, best first. */
  static List<Rank> top(int limit) {
    return KILLS.entrySet().stream()
        .map(entry -> new Rank(NAMES.getOrDefault(entry.getKey(), "?"), entry.getValue()))
        .sorted(java.util.Comparator.comparingInt(Rank::kills).reversed()
            .thenComparing(Rank::name, String.CASE_INSENSITIVE_ORDER))
        .limit(limit).toList();
  }

  public static long bossRewardAt(UUID id) {
    return BOSS_REWARD.getOrDefault(id, 0L);
  }

  static void setBossRewardAt(UUID id, long millis) {
    BOSS_REWARD.put(id, millis);
    dirty = true; // the boss saves once after all rewards
  }

  /** Remembers where the player entered, so leaving brings them back to that portal. */
  static void setReturn(UUID id, org.bukkit.Location where) {
    if (where == null || where.getWorld() == null) {
      return;
    }
    RETURN_TO.put(id, where.getWorld().getUID() + "," + where.getX() + "," + where.getY() + ","
        + where.getZ() + "," + where.getYaw());
    dirty = true;
  }

  /** The remembered place, or null when none is saved or its world is gone. */
  static org.bukkit.Location returnLocation(UUID id) {
    String text = RETURN_TO.get(id);
    if (text == null) {
      return null;
    }
    String[] parts = text.split(",");
    try {
      org.bukkit.World world = org.bukkit.Bukkit.getWorld(UUID.fromString(parts[0]));
      if (world == null || parts.length != 5) {
        return null;
      }
      return new org.bukkit.Location(world, Double.parseDouble(parts[1]),
          Double.parseDouble(parts[2]), Double.parseDouble(parts[3]),
          Float.parseFloat(parts[4]), 0f);
    } catch (IllegalArgumentException e) {
      return null;
    }
  }

  static void markDirty() {
    dirty = true;
  }
}

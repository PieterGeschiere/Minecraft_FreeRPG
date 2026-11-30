package mc.carlton.freerpg.dimension;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/**
 * Per-player Moonfall progress: the boss reward cooldown and where each player entered. Saved in plugins/FreeRPG/moonfall-players.yml.
 */
public final class MoonfallProgress {

  private static final Map<UUID, Long> BOSS_REWARD = new HashMap<>();
  private static final Map<UUID, String> RETURN_TO = new HashMap<>();
  private static Plugin plugin;
  private static boolean dirty;

  private MoonfallProgress() {
  }

  static void load(Plugin owner) {
    plugin = owner;
    BOSS_REWARD.clear();
    RETURN_TO.clear();
    File file = new File(owner.getDataFolder(), "moonfall-players.yml");
    if (!file.exists()) {
      return;
    }
    YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
    ConfigurationSection players = yaml.getConfigurationSection("players");
    if (players == null) {
      return;
    }
    for (String key : players.getKeys(false)) {
      try {
        UUID id = UUID.fromString(key);
        BOSS_REWARD.put(id, Math.max(0L, players.getLong(key + ".bossRewardAt", 0L)));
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
    try {
      yaml.save(new File(plugin.getDataFolder(), "moonfall-players.yml"));
      dirty = false;
    } catch (IOException e) {
      plugin.getLogger().log(Level.WARNING, "Moonfall: could not save player progress", e);
    }
  }

  public static long bossRewardAt(UUID id) {
    return BOSS_REWARD.getOrDefault(id, 0L);
  }

  static void setBossRewardAt(UUID id, long millis) {
    BOSS_REWARD.put(id, millis);
    dirty = true;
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

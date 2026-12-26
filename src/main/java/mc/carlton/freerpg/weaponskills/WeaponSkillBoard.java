package mc.carlton.freerpg.weaponskills;

import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;

/** The leaderboard of a weapon skill, built from the saved player files and online players. */
public final class WeaponSkillBoard {

  /** One player on a leaderboard. */
  public static final class Entry {

    private final UUID uuid;
    private final String name;
    private final int level;
    private final long experience;

    Entry(UUID uuid, String name, int level, long experience) {
      this.uuid = uuid;
      this.name = name;
      this.level = level;
      this.experience = experience;
    }

    public UUID getUuid() {
      return uuid;
    }

    public String getName() {
      return name;
    }

    public int getLevel() {
      return level;
    }

    public long getExperience() {
      return experience;
    }
  }

  /** What the file of one player says, kept in memory so that a rank needs no file access. */
  record Saved(String name, Map<WeaponSkill, Long> experiences, Map<WeaponSkill, Integer> levels,
               long fileTime) {

    long experience(WeaponSkill skill) {
      return experiences.getOrDefault(skill, 0L);
    }
  }

  private static final Map<UUID, Saved> SAVED = new ConcurrentHashMap<>();

  private WeaponSkillBoard() {
  }

  static Map<UUID, Saved> saved() {
    return SAVED;
  }

  /** Called when a player's file was saved. */
  static void remember(UUID uuid, YamlConfiguration yaml, long fileTime) {
    Map<WeaponSkill, Long> experiences = new EnumMap<>(WeaponSkill.class);
    Map<WeaponSkill, Integer> levels = new EnumMap<>(WeaponSkill.class);
    for (WeaponSkill skill : WeaponSkill.values()) {
      experiences.put(skill, yaml.getLong(skill.getId() + ".experience", 0L));
      levels.put(skill, yaml.getInt(skill.getId() + ".level", 0));
    }
    SAVED.put(uuid, new Saved(yaml.getString("name"), experiences, levels, fileTime));
  }

  /**
   * Reads the files that are new or changed and forgets the ones that are gone. This can take a
   * while on a big server, so it must run outside the main thread.
   */
  static synchronized void refresh(File folder) {
    File[] files = folder == null ? null : folder.listFiles((dir, name) -> name.endsWith(".yml"));
    if (files == null) {
      return;
    }
    Set<UUID> present = new HashSet<>();
    for (File file : files) {
      UUID uuid;
      try {
        uuid = UUID.fromString(file.getName().substring(0, file.getName().length() - 4));
      } catch (IllegalArgumentException e) {
        continue;
      }
      present.add(uuid);
      long fileTime = file.lastModified();
      Saved known = SAVED.get(uuid);
      if (known != null && known.fileTime() == fileTime) {
        continue;
      }
      YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
      if (yaml.getString("name") == null) {
        yaml.set("name", Bukkit.getOfflinePlayer(uuid).getName());
      }
      if (file.lastModified() == fileTime) { // otherwise it was just saved, and is up to date
        remember(uuid, yaml, fileTime);
      }
    }
    // A player who was saved for the first time during this run still has a file
    SAVED.keySet().removeIf(uuid -> !present.contains(uuid)
        && !new File(folder, uuid + ".yml").exists());
  }

  /** All players with their level and experience in the skill, best first. */
  public static List<Entry> getSorted(WeaponSkill skill) {
    List<Entry> entries = new ArrayList<>();
    for (Map.Entry<UUID, Saved> file : SAVED.entrySet()) {
      UUID uuid = file.getKey();
      long experience = file.getValue().experience(skill);
      int level = file.getValue().levels().getOrDefault(skill, 0);
      String name = file.getValue().name();
      Map<WeaponSkill, WeaponSkillData> loaded = WeaponSkillManager.getLoaded(uuid);
      if (loaded != null && loaded.get(skill) != null) { // online players: current values
        experience = loaded.get(skill).getExperience();
        level = loaded.get(skill).getLevel();
        if (Bukkit.getPlayer(uuid) != null) {
          name = Bukkit.getPlayer(uuid).getName();
        }
      }
      if (name == null) {
        name = uuid.toString().substring(0, 8);
      }
      entries.add(new Entry(uuid, name, level, experience));
    }
    entries.sort(Comparator.comparingLong(Entry::getExperience).reversed());
    return entries;
  }

  /** 1-based rank of the player with this name in the skill, or -1 if he is not on the board. */
  public static int getRank(WeaponSkill skill, String playerName) {
    List<Entry> sorted = getSorted(skill);
    for (int i = 0; i < sorted.size(); i++) {
      if (sorted.get(i).getName().equalsIgnoreCase(playerName)) {
        return i + 1;
      }
    }
    return -1;
  }
}

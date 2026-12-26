package mc.carlton.freerpg.core.info.player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import mc.carlton.freerpg.FreeRPG;
import mc.carlton.freerpg.config.ConfigLoad;
import mc.carlton.freerpg.utils.globalVariables.StringsAndOtherData;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;

public class Leaderboards {

  static Map<String, ArrayList<PlayerLeaderboardStat>> leaderboards = new ConcurrentHashMap<>();
  static Map<UUID, Map<String, PlayerLeaderboardStat>> playerUUID_to_personalSkillLeaderboards = new ConcurrentHashMap<>();
  static Map<String, Map<String, PlayerLeaderboardStat>> playerName_to_personalSkillLeaderboards = new ConcurrentHashMap<>();
  static volatile boolean leaderboardsLoaded;
  static List<String> leaderboardNames = new ArrayList<>();
  static volatile boolean leaderboardUpdating;
  /**
   * Guards the lists: the periodic save copies them outside the main thread while the main thread
   * adds players and sorts. Never call other classes while holding it.
   */
  private static final Object LIST_LOCK = new Object();

  private static void addToLeaderboard(String leaderboardName, PlayerLeaderboardStat player) {
    synchronized (LIST_LOCK) {
      leaderboards.get(leaderboardName).add(player);
    }
  }

  /** Best first. The values are read once, because they can change while the list is sorted. */
  static List<PlayerLeaderboardStat> sorted(List<PlayerLeaderboardStat> players) {
    record Ranked(PlayerLeaderboardStat player, double value) {

    }
    List<Ranked> ranked = new ArrayList<>();
    for (PlayerLeaderboardStat player : players) {
      Number value = player.get_sortedStat();
      ranked.add(new Ranked(player, value == null ? 0 : value.doubleValue()));
    }
    ranked.sort(Comparator.comparingDouble(Ranked::value).reversed());
    List<PlayerLeaderboardStat> result = new ArrayList<>();
    for (Ranked entry : ranked) {
      result.add(entry.player());
    }
    return result;
  }

  private static void sortList(String leaderboardName) {
    synchronized (LIST_LOCK) {
      ArrayList<PlayerLeaderboardStat> leaderboard = leaderboards.get(leaderboardName);
      if (leaderboard != null) {
        List<PlayerLeaderboardStat> sorted = sorted(leaderboard);
        leaderboard.clear();
        leaderboard.addAll(sorted);
      }
    }
  }

  private static int positionOf(PlayerLeaderboardStat player, String leaderboardName) {
    synchronized (LIST_LOCK) {
      return leaderboards.get(leaderboardName).indexOf(player) + 1;
    }
  }

  public boolean isLeaderboardsLoaded() {
    return leaderboardsLoaded;
  }

  public void setLeaderboardsLoaded(boolean isLeaderboardsLoaded) {
    Leaderboards.leaderboardsLoaded = isLeaderboardsLoaded;
  }

  public List<String> getLeaderboardNames() {
    return leaderboardNames;
  }

  public void initializeLeaderboards() {
    leaderboardUpdating = false;
    StringsAndOtherData stringsAndOtherData = new StringsAndOtherData();
    ArrayList<String> skillNames = stringsAndOtherData.getSkillNames();
    leaderboardNames.add("playTime");
    leaderboardNames.add("global");
    for (String skillName : skillNames) {
      leaderboardNames.add(skillName);
    }
    for (String leaderboardName : leaderboardNames) {
      leaderboards.put(leaderboardName, new ArrayList<>());
    }
    asyncUpdateLeaderBoards();
  }

  public void initializeNewPlayer(Player p) {
    UUID playerUUID = p.getUniqueId();
    if (leaderboardUpdating) {
      Plugin plugin = FreeRPG.getPlugin(FreeRPG.class);
      new BukkitRunnable() {
        @Override
        public void run() {
          initializeNewPlayer(p);
        }
      }.runTaskLater(plugin, 20);
      return;
    }
    boolean alreadyLoaded = playerUUID_to_personalSkillLeaderboards.containsKey(playerUUID);
    if (alreadyLoaded) {
      updatePlayerName(p); //Updates the player's username if it has changed
    }
    Map<String, PlayerLeaderboardStat> existing =
        playerUUID_to_personalSkillLeaderboards.get(playerUUID);
    PlayerStats playerStats = null;
    for (String leaderBoardName : leaderboardNames) {
      if (existing != null && existing.containsKey(leaderBoardName)) {
        continue;
      }
      if (playerStats == null) {
        playerStats = new PlayerStats(p);
      }
      PlayerLeaderboardStat player;
      if (leaderBoardName.equalsIgnoreCase("global")) {
        int level = (int) playerStats.getPlayerData().get(leaderBoardName).get(0);
        int totalExperience = (int) playerStats.getPlayerData().get(leaderBoardName).get(29);
        player = new PlayerLeaderboardStat(playerUUID, p.getName(), level, totalExperience);

      } else if (leaderBoardName.equalsIgnoreCase("playTime")) {
        long playTime = playerStats.getPlayerPlayTime();
        player = new PlayerLeaderboardStat(playerUUID, p.getName(), playTime);
      } else {
        int exp = (int) playerStats.getPlayerData().get(leaderBoardName).get(1);
        player = new PlayerLeaderboardStat(playerUUID, p.getName(), exp);
      }
      addToLeaderboard(leaderBoardName, player);
      addPlayerLeaderboardProfilePointer(playerUUID, p.getName(), leaderBoardName, player);
    }
  }

  /**
   * Backfills any newly added skills (e.g. building, aeronautics) for players loaded from an
   * older leaderboards.yml so personal skill lookups never return null.
   */
  public void ensureAllSkillsForLoadedPlayers() {
    for (Map.Entry<UUID, Map<String, PlayerLeaderboardStat>> entry
        : playerUUID_to_personalSkillLeaderboards.entrySet()) {
      UUID playerUUID = entry.getKey();
      Map<String, PlayerLeaderboardStat> personal = entry.getValue();
      if (personal == null || personal.isEmpty()) {
        continue;
      }
      String playerName = null;
      for (PlayerLeaderboardStat stat : personal.values()) {
        if (stat != null && stat.get_pName() != null) {
          playerName = stat.get_pName();
          break;
        }
      }
      if (playerName == null) {
        continue;
      }
      for (String leaderBoardName : leaderboardNames) {
        if (personal.containsKey(leaderBoardName)) {
          continue;
        }
        if (leaderBoardName.equalsIgnoreCase("global")) {
          addPlayerGlobalStat(playerUUID, playerName, 0, 0);
        } else if (leaderBoardName.equalsIgnoreCase("playTime")) {
          addPlayerTimeStat(playerUUID, playerName, 0L);
        } else {
          addPlayerSkillStat(playerUUID, playerName, 0, leaderBoardName);
        }
      }
    }
  }

  public void addPlayerSkillStat(UUID playerUUID, String playerName, int experience,
      String skillName) {
    PlayerLeaderboardStat player = new PlayerLeaderboardStat(playerUUID, playerName, experience);
    if (!leaderboards.containsKey(skillName)) {
      return; // a skill that no longer exists, left over in an old leaderboards.yml
    }
    addToLeaderboard(skillName, player);
    addPlayerLeaderboardProfilePointer(playerUUID, playerName, skillName, player);

  }

  public void addPlayerGlobalStat(UUID playerUUID, String playerName, int totalLevel,
      int totalExperience) {
    PlayerLeaderboardStat player = new PlayerLeaderboardStat(playerUUID, playerName, totalLevel,
        totalExperience);
    addToLeaderboard("global", player);
    addPlayerLeaderboardProfilePointer(playerUUID, playerName, "global", player);
  }

  public void addPlayerTimeStat(UUID playerUUID, String playerName, long timePlayed) {
    PlayerLeaderboardStat player = new PlayerLeaderboardStat(playerUUID, playerName, timePlayed);
    addToLeaderboard("playTime", player);
    addPlayerLeaderboardProfilePointer(playerUUID, playerName, "playTime", player);
  }

  public void sortAllLeaderBoards() {
    ConfigLoad configLoad = new ConfigLoad();
    if (!configLoad.isLeaderboardDyanmicUpdate()) {
      return;
    }
    for (String leaderBoardName : leaderboardNames) {
      sortLeaderBoard(leaderBoardName);
    }
  }

  public void sortAllLeaderBoards(boolean forceSort) {
    if (!forceSort) {
      sortAllLeaderBoards();
      return;
    }
    for (String leaderBoardName : leaderboardNames) {
      sortLeaderBoard(leaderBoardName, forceSort);
    }
  }

  public void sortLeaderBoard(String skillName) {
    ConfigLoad configLoad = new ConfigLoad();
    if (!configLoad.isLeaderboardDyanmicUpdate()) {
      return;
    }
    if (skillName.equalsIgnoreCase(
        "playTime")) { //PlayTime doesn't update dynamically like the others,
      updateLeaderboard("playTime");
    }
    sortList(skillName);
  }

  public void sortLeaderBoard(String skillName, boolean forceSort) {
    if (!forceSort) {
      sortLeaderBoard(skillName);
      return;
    }
    if (skillName.equalsIgnoreCase(
        "playTime")) { //PlayTime doesn't update dynamically like the others,
      updateLeaderboard("playTime");
    }
    sortList(skillName);
  }

  public void updateAllLeaderboards() {
    updateOnlinePlayers(leaderboardNames);
  }

  public void updateLeaderboard(String leaderboardName) {
    ConfigLoad configLoad = new ConfigLoad();
    if (!configLoad.isLeaderboardDyanmicUpdate()) {
      return;
    }
    updateOnlinePlayers(List.of(leaderboardName));
  }

  public void updateLeaderboard(String leaderboardName, boolean forceUpdate) {
    if (!forceUpdate) {
      updateLeaderboard(leaderboardName);
      return;
    }
    updateOnlinePlayers(List.of(leaderboardName));
  }

  /** Copies the current stats of the online players to these leaderboards. */
  private void updateOnlinePlayers(List<String> names) {
    for (Map.Entry<UUID, Map<String, PlayerLeaderboardStat>> entry
        : playerUUID_to_personalSkillLeaderboards.entrySet()) {
      Player online = Bukkit.getPlayer(entry.getKey());
      if (online == null || !online.isOnline()) {
        continue;
      }
      PlayerStats playerStats = new PlayerStats(entry.getKey());
      Map<String, ArrayList<Number>> pStats = playerStats.getPlayerData();
      if (pStats == null) {
        continue; // still logging in, or just left
      }
      for (String leaderboardName : names) {
        PlayerLeaderboardStat stat = entry.getValue().get(leaderboardName);
        if (stat == null) {
          continue;
        }
        if (leaderboardName.equalsIgnoreCase("playTime")) {
          stat.set_sortedStat(playerStats.getNewPlayTime());
        } else if (leaderboardName.equalsIgnoreCase("global")) {
          stat.set_sortedStat(pStats.get(leaderboardName).get(0));
          stat.set_stat2(pStats.get(leaderboardName).get(29));
        } else {
          stat.set_stat2(pStats.get(leaderboardName).get(0));
          stat.set_sortedStat(pStats.get(leaderboardName).get(1));
        }
      }
    }
  }

  public void asyncUpdateLeaderBoards() {
    ConfigLoad configLoad = new ConfigLoad();
    if (configLoad.isLeaderboardDyanmicUpdate()) {
      return;
    }
    Plugin plugin = FreeRPG.getPlugin(FreeRPG.class);
    int ticksWait = 20 * configLoad.getLeaderboardUpdateTimer();
    new BukkitRunnable() {
      @Override
      public void run() {
        if (leaderboardsLoaded) {
          leaderboardUpdating = true;
          try {
            updateAllLeaderboards();
            sortAllLeaderBoards(true);
          } finally {
            leaderboardUpdating = false; //New players wait for this
          }
        }
      }
    }.runTaskTimerAsynchronously(plugin, ticksWait, ticksWait);
  }

  /** A copy of one leaderboard, so it can be read while the real one changes. */
  public ArrayList<PlayerLeaderboardStat> getLeaderboard(String skillName) {
    synchronized (LIST_LOCK) {
      ArrayList<PlayerLeaderboardStat> leaderboard = leaderboards.get(skillName);
      return leaderboard == null ? new ArrayList<>() : new ArrayList<>(leaderboard);
    }
  }

  /** A copy of all leaderboards. */
  public Map<String, ArrayList<PlayerLeaderboardStat>> getLeaderboards() {
    synchronized (LIST_LOCK) {
      Map<String, ArrayList<PlayerLeaderboardStat>> copy = new HashMap<>();
      leaderboards.forEach((name, players) -> copy.put(name, new ArrayList<>(players)));
      return copy;
    }
  }

  public void addPlayerLeaderboardProfilePointer(UUID playerUUID, String playerName,
      String skillName, PlayerLeaderboardStat player) {
    if (!playerUUID_to_personalSkillLeaderboards.containsKey(playerUUID)) {
      Map<String, PlayerLeaderboardStat> initialMap = new ConcurrentHashMap<>();
      initialMap.put(skillName, player);
      playerUUID_to_personalSkillLeaderboards.put(playerUUID, initialMap);
    } else {
      Map<String, PlayerLeaderboardStat> map = playerUUID_to_personalSkillLeaderboards.get(
          playerUUID);
      map.put(skillName, player);
      playerUUID_to_personalSkillLeaderboards.put(playerUUID, map);
    }
    if (playerName == null) {
      return;
    }
    if (!playerName_to_personalSkillLeaderboards.containsKey(playerName)) {
      Map<String, PlayerLeaderboardStat> initialMap = new ConcurrentHashMap<>();
      initialMap.put(skillName, player);
      playerName_to_personalSkillLeaderboards.put(playerName, initialMap);
    } else {
      Map<String, PlayerLeaderboardStat> map = playerName_to_personalSkillLeaderboards.get(
          playerName);
      map.put(skillName, player);
      playerName_to_personalSkillLeaderboards.put(playerName, map);
    }
  }

  public void removeForbiddenUUIDs(HashSet<UUID> allPlayerUUIDs) {
    synchronized (LIST_LOCK) {
      for (ArrayList<PlayerLeaderboardStat> players : leaderboards.values()) {
        players.removeIf(player -> !allPlayerUUIDs.contains(player.get_playerUUID()));
      }
    }
  }

  public void updatePlayerStats(Player p, String skillName, Number sortedStat, Object stat2) {
    UUID playerUUID = p.getUniqueId();
    updatePlayerStats(playerUUID, skillName, sortedStat, stat2);
  }

  public void updatePlayerStats(UUID playerUUID, String skillName, Number sortedStat,
      Object stat2) {
    Map<String, PlayerLeaderboardStat> personal =
        playerUUID_to_personalSkillLeaderboards.get(playerUUID);
    if (personal == null) {
      return;
    }
    PlayerLeaderboardStat player = personal.get(skillName);
    if (player != null) {
      player.updateStats(sortedStat, stat2);
    }
  }

  public PlayerLeaderboardStat getPlayerStatAtLeaderBoardPosition(String leaderboardName,
      int position) {
    if (!leaderboards.containsKey(leaderboardName)) {
      return null;
    }
    sortLeaderBoard(leaderboardName);
    ArrayList<PlayerLeaderboardStat> leaderboard = getLeaderboard(leaderboardName);
    if (leaderboard.isEmpty()) {
      return null;
    }

    if (position < 1) {
      position = 1;
    } else if (position > leaderboard.size()) {
      position = leaderboard.size();
    }
    return leaderboard.get(position - 1);
  }

  /** The total level of a player on the global leaderboard, 0 when the player is not on it. */
  public int getGlobalLevel(UUID playerUUID) {
    Map<String, PlayerLeaderboardStat> profile =
        playerUUID_to_personalSkillLeaderboards.get(playerUUID);
    PlayerLeaderboardStat stat = profile == null ? null : profile.get("global");
    return stat == null || stat.get_sortedStat() == null ? 0 : stat.get_sortedStat().intValue();
  }

  public int getLeaderboardPosition(Player p, String leaderboardName) {
    UUID playerUUID = p.getUniqueId();
    return getLeaderboardPosition(playerUUID, leaderboardName);
  }

  public int getLeaderboardPosition(UUID playerUUID, String leaderboardName) {
    sortLeaderBoard(leaderboardName);
    if (!leaderboards.containsKey(leaderboardName)) {
      return -1;
    }
    return positionOf(getPlayerStat(playerUUID, leaderboardName), leaderboardName);
  }

  public int getLeaderboardPosition(String playerName, String leaderboardName) {
    sortLeaderBoard(leaderboardName);
    if (!leaderboards.containsKey(leaderboardName)) {
      return -1;
    }
    return positionOf(getPlayerStat(playerName, leaderboardName), leaderboardName);
  }

  public int getLeaderboardSize(String leaderboardName) {
    if (!leaderboards.containsKey(leaderboardName)) {
      return -1;
    }
    synchronized (LIST_LOCK) {
      return leaderboards.get(leaderboardName).size();
    }
  }

  public PlayerLeaderboardStat getPlayerStat(String playerName, String leaderboardName) {
    if (playerName_to_personalSkillLeaderboards.containsKey(playerName)) {
      return playerName_to_personalSkillLeaderboards.get(playerName).get(leaderboardName);
    } else {
      return null;
    }
  }

  public PlayerLeaderboardStat getPlayerStat(UUID playerUUID, String leaderboardName) {
    if (playerUUID_to_personalSkillLeaderboards.containsKey(playerUUID)) {
      return playerUUID_to_personalSkillLeaderboards.get(playerUUID).get(leaderboardName);
    } else {
      return null;
    }
  }

  public boolean isPlayerOnLeaderboards(String playerName) {
    if (playerName_to_personalSkillLeaderboards.containsKey(playerName)) {
      return true;
    } else {
      return false;
    }
  }

  private void updatePlayerName(Player p) {
    /*
     * This method uses a general approach. I.e it does not make some assumptions that should be true.
     * Notably, it does NOT assume that each PlayerLeaderBoardStat Object in the playerLeaderboardStats has the same player Name. (this should be true)
     * However, it does assume that each PlayerLeaderBoardStat Object in the playerLeaderboardStats does indeed belond to the player UUID.
     */
    UUID playerUUID = p.getUniqueId();
    if (playerUUID_to_personalSkillLeaderboards.containsKey(
        playerUUID)) { //Player is already loaded in (i.e not new)
      String currentName = p.getName();
      String oldName = currentName;
      Map<String, PlayerLeaderboardStat> playerLeaderboardStats = playerUUID_to_personalSkillLeaderboards.get(
          playerUUID);
      for (String leaderboadName : playerLeaderboardStats.keySet()) {
        PlayerLeaderboardStat playerLeaderboardStat = playerLeaderboardStats.get(leaderboadName);
        String recordedName = playerLeaderboardStat.get_pName();
        if (recordedName != null && !recordedName.equals(currentName)) {
          if (!recordedName.equals(oldName)) {
            playerName_to_personalSkillLeaderboards.remove(recordedName);
            oldName = recordedName;
          }
          playerLeaderboardStat.set_pName(currentName);
        }
      }
      playerName_to_personalSkillLeaderboards.put(currentName,
          playerLeaderboardStats); //finally, we change playerName_to_personalSkillLeaderboards so it contains the new player name
    }
  }


}

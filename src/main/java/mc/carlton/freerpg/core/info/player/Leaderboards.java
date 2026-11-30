package mc.carlton.freerpg.core.info.player;

import java.util.ArrayList;
import java.util.Comparator;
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
  static boolean leaderboardsLoaded;
  static List<String> leaderboardNames = new ArrayList<>();
  static volatile boolean leaderboardUpdating;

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
      ArrayList<PlayerLeaderboardStat> leaderboard = leaderboards.get(leaderBoardName);
      leaderboard.add(player);
      leaderboards.put(leaderBoardName, leaderboard);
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
    ArrayList<PlayerLeaderboardStat> leaderboard = leaderboards.get(skillName);
    if (leaderboard == null) {
      return; // a skill that no longer exists, left over in an old leaderboards.yml
    }
    leaderboard.add(player);
    leaderboards.put(skillName, leaderboard);
    addPlayerLeaderboardProfilePointer(playerUUID, playerName, skillName, player);

  }

  public void addPlayerGlobalStat(UUID playerUUID, String playerName, int totalLevel,
      int totalExperience) {
    PlayerLeaderboardStat player = new PlayerLeaderboardStat(playerUUID, playerName, totalLevel,
        totalExperience);
    ArrayList<PlayerLeaderboardStat> leaderboard = leaderboards.get("global");
    leaderboard.add(player);
    leaderboards.put("global", leaderboard);
    addPlayerLeaderboardProfilePointer(playerUUID, playerName, "global", player);
  }

  public void addPlayerTimeStat(UUID playerUUID, String playerName, long timePlayed) {
    PlayerLeaderboardStat player = new PlayerLeaderboardStat(playerUUID, playerName, timePlayed);
    ArrayList<PlayerLeaderboardStat> leaderboard = leaderboards.get("playTime");
    leaderboard.add(player);
    leaderboards.put("playTime", leaderboard);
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
    ArrayList<PlayerLeaderboardStat> leaderboard = leaderboards.get(skillName);
    leaderboard.sort((o1, o2) -> Double.compare(
        o2.get_sortedStat().doubleValue(), o1.get_sortedStat().doubleValue()));
    leaderboards.put(skillName, leaderboard);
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
    ArrayList<PlayerLeaderboardStat> leaderboard = leaderboards.get(skillName);
    leaderboard.sort((o1, o2) -> Double.compare(
        o2.get_sortedStat().doubleValue(), o1.get_sortedStat().doubleValue()));
  }

  public void updateAllLeaderboards() {
    for (UUID playerUUID : playerUUID_to_personalSkillLeaderboards.keySet()) {
      if (Bukkit.getPlayer(playerUUID) != null) {
        if (Bukkit.getPlayer(playerUUID).isOnline()) {
          PlayerStats playerStats = new PlayerStats(playerUUID);
          Map<String, ArrayList<Number>> pStats = playerStats.getPlayerData();
          for (String leaderboardName : leaderboardNames) {
            if (leaderboardName.equalsIgnoreCase("global")) {
              playerUUID_to_personalSkillLeaderboards.get(playerUUID).get(leaderboardName)
                  .set_sortedStat(pStats.get(leaderboardName).get(0));
              playerUUID_to_personalSkillLeaderboards.get(playerUUID).get(leaderboardName)
                  .set_stat2(pStats.get(leaderboardName).get(29));
            } else if (leaderboardName.equalsIgnoreCase("playTime")) {
              long playTime = playerStats.getNewPlayTime();
              playerUUID_to_personalSkillLeaderboards.get(playerUUID).get(leaderboardName)
                  .set_sortedStat(playTime);
            } else {
              playerUUID_to_personalSkillLeaderboards.get(playerUUID).get(leaderboardName)
                  .set_stat2(pStats.get(leaderboardName).get(0));
              playerUUID_to_personalSkillLeaderboards.get(playerUUID).get(leaderboardName)
                  .set_sortedStat(pStats.get(leaderboardName).get(1));
            }
          }
        }
      }
    }
  }

  public void updateLeaderboard(String leaderboardName) {
    ConfigLoad configLoad = new ConfigLoad();
    if (!configLoad.isLeaderboardDyanmicUpdate()) {
      return;
    }
    for (UUID playerUUID : playerUUID_to_personalSkillLeaderboards.keySet()) {
      if (Bukkit.getPlayer(playerUUID) != null) {
        if (Bukkit.getPlayer(playerUUID).isOnline()) {
          PlayerStats playerStats = new PlayerStats(playerUUID);
          Map<String, ArrayList<Number>> pStats = playerStats.getPlayerData();
          if (leaderboardName.equalsIgnoreCase("global")) {
            playerUUID_to_personalSkillLeaderboards.get(playerUUID).get(leaderboardName)
                .set_sortedStat(pStats.get(leaderboardName).get(0));
            playerUUID_to_personalSkillLeaderboards.get(playerUUID).get(leaderboardName)
                .set_stat2(pStats.get(leaderboardName).get(29));
          } else if (leaderboardName.equalsIgnoreCase("playTime")) {
            long playTime = playerStats.getNewPlayTime();
            playerUUID_to_personalSkillLeaderboards.get(playerUUID).get(leaderboardName)
                .set_sortedStat(playTime);
          } else {
            playerUUID_to_personalSkillLeaderboards.get(playerUUID).get(leaderboardName)
                .set_stat2(pStats.get(leaderboardName).get(0));
            playerUUID_to_personalSkillLeaderboards.get(playerUUID).get(leaderboardName)
                .set_sortedStat(pStats.get(leaderboardName).get(1));
          }
        }
      }
    }
  }

  public void updateLeaderboard(String leaderboardName, boolean forceUpdate) {
    if (!forceUpdate) {
      updateLeaderboard(leaderboardName);
      return;
    }
    for (UUID playerUUID : playerUUID_to_personalSkillLeaderboards.keySet()) {
      if (Bukkit.getPlayer(playerUUID) != null) {
        if (Bukkit.getPlayer(playerUUID).isOnline()) {
          PlayerStats playerStats = new PlayerStats(playerUUID);
          Map<String, ArrayList<Number>> pStats = playerStats.getPlayerData();
          if (leaderboardName.equalsIgnoreCase("global")) {
            playerUUID_to_personalSkillLeaderboards.get(playerUUID).get(leaderboardName)
                .set_sortedStat(pStats.get(leaderboardName).get(0));
            playerUUID_to_personalSkillLeaderboards.get(playerUUID).get(leaderboardName)
                .set_stat2(pStats.get(leaderboardName).get(29));
          } else if (leaderboardName.equalsIgnoreCase("playTime")) {
            long playTime = playerStats.getNewPlayTime();
            playerUUID_to_personalSkillLeaderboards.get(playerUUID).get(leaderboardName)
                .set_sortedStat(playTime);
          } else {
            playerUUID_to_personalSkillLeaderboards.get(playerUUID).get(leaderboardName)
                .set_stat2(pStats.get(leaderboardName).get(0));
            playerUUID_to_personalSkillLeaderboards.get(playerUUID).get(leaderboardName)
                .set_sortedStat(pStats.get(leaderboardName).get(1));
          }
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
          updateAllLeaderboards();

          sortAllLeaderBoards(true);
          leaderboardUpdating = false;
        }
      }
    }.runTaskTimerAsynchronously(plugin, ticksWait, ticksWait);
  }

  public ArrayList<PlayerLeaderboardStat> getLeaderboard(String skillName) {
    return leaderboards.get(skillName);
  }

  public Map<String, ArrayList<PlayerLeaderboardStat>> getLeaderboards() {
    return leaderboards;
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
    for (String skillName : leaderboards.keySet()) {
      ArrayList<PlayerLeaderboardStat> forbiddenLeaderBoardStats = new ArrayList<>();
      ArrayList<PlayerLeaderboardStat> players = leaderboards.get(skillName);
      for (PlayerLeaderboardStat player : players) {
        if (!allPlayerUUIDs.contains(player.get_playerUUID())) {
          forbiddenLeaderBoardStats.add(player);
        }
      }
      players.removeAll(forbiddenLeaderBoardStats);
      leaderboards.put(skillName, players);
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
    ArrayList<PlayerLeaderboardStat> leaderboard = leaderboards.get(leaderboardName);
    if (leaderboard == null || leaderboard.isEmpty()) {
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
    PlayerLeaderboardStat playerStat = playerUUID_to_personalSkillLeaderboards.get(playerUUID)
        .get(leaderboardName);
    int position = leaderboards.get(leaderboardName).indexOf(playerStat) + 1;
    return position;
  }

  public int getLeaderboardPosition(String playerName, String leaderboardName) {
    sortLeaderBoard(leaderboardName);
    if (!leaderboards.containsKey(leaderboardName)) {
      return -1;
    }
    PlayerLeaderboardStat playerStat = playerName_to_personalSkillLeaderboards.get(playerName)
        .get(leaderboardName);
    int position = leaderboards.get(leaderboardName).indexOf(playerStat) + 1;
    return position;
  }

  public int getLeaderboardSize(String leaderboardName) {
    if (!leaderboards.containsKey(leaderboardName)) {
      return -1;
    }
    return leaderboards.get(leaderboardName).size();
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

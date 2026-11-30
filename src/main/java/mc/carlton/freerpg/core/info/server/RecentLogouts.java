package mc.carlton.freerpg.core.info.server;

import java.io.File;
import java.util.ArrayList;
import java.util.UUID;
import mc.carlton.freerpg.FreeRPG;
import mc.carlton.freerpg.config.ConfigLoad;
import mc.carlton.freerpg.core.info.player.OfflinePlayerStatLoadIn;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

public class RecentLogouts {

  static final Object LOCK = new Object();
  static ArrayList<UUID> lastLogouts = new ArrayList<>();
  private int maxPlayersStored;

  public RecentLogouts() {
    ConfigLoad configLoad = new ConfigLoad();
    maxPlayersStored = configLoad.getPlayerStatFilesLoadedInOnStartup();
  }

  public ArrayList<UUID> getLastLogouts() {
    synchronized (LOCK) {
      return new ArrayList<>(lastLogouts);
    }
  }

  public void setLastLogouts(ArrayList<UUID> lastLogouts) {
    synchronized (LOCK) {
      RecentLogouts.lastLogouts = new ArrayList<>(lastLogouts);
      if (RecentLogouts.lastLogouts.size() < maxPlayersStored) {
        fillLastLogoutSlots();
      } else if (RecentLogouts.lastLogouts.size() > maxPlayersStored) {
        removeLastEntries(false);
      }
    }
  }

  public void playerLogout(Player p, boolean disablePlugin) {
    UUID playerUUID = p.getUniqueId();
    synchronized (LOCK) {
      lastLogouts.remove(playerUUID);
      removeLastEntries(
          disablePlugin); //Ensure the recent logout list never exceeds a specified limit (maxPlayerStored)
      lastLogouts.add(0, playerUUID); //Adds this player as the most recent logout
    }
  }

  public void removeLastEntries(boolean disablePlugin) {
    synchronized (LOCK) {
      int playersStored = lastLogouts.size();
      if (playersStored >= maxPlayersStored) {
        OfflinePlayerStatLoadIn offlinePlayerStatLoadIn = new OfflinePlayerStatLoadIn();
        for (int i = 0; i <= (playersStored - maxPlayersStored); i++) {
          if (lastLogouts.isEmpty()) {
            return;
          }
          UUID removedPlayerUUID = lastLogouts.get(lastLogouts.size() - 1);
          if (!disablePlugin) {
            offlinePlayerStatLoadIn.unloadOfflinePlayer(removedPlayerUUID);
          }
          lastLogouts.remove(lastLogouts.size() - 1);
        }
      }
    }
  }

  public void fillLastLogoutSlots() {
    Plugin plugin = FreeRPG.getPlugin(FreeRPG.class);
    File userdata = new File(plugin.getDataFolder(), File.separator + "PlayerDatabase");
    File[] allUsers = userdata.listFiles();
    if (allUsers == null) {
      return;
    }
    synchronized (LOCK) {
      for (File f : allUsers) {
        if (!f.isFile() || !f.getName().endsWith(".yml")) {
          continue;
        }
        try {
          UUID playerUUID = UUID.fromString(f.getName().replace(".yml", ""));
          if (!lastLogouts.contains(playerUUID)) {
            lastLogouts.add(playerUUID);
          }
          if (lastLogouts.size() >= maxPlayersStored) {
            break;
          }
        } catch (IllegalArgumentException ignored) {
          // Skip stray non-UUID files
        }
      }
    }
  }


}

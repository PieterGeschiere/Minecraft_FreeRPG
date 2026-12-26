package mc.carlton.freerpg.core.serverFileManagement;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import mc.carlton.freerpg.FreeRPG;
import mc.carlton.freerpg.core.info.server.RecentLogouts;
import org.apache.logging.log4j.Level;
import org.bukkit.plugin.Plugin;

public class RecentPlayersFileManager {

  static File recentPlayersDat;

  public void initializeRecentPlayers() {
    RecentLogouts recentLogouts = new RecentLogouts();
    ArrayList<UUID> lastLogoutUUIDs = recentLogouts.getLastLogouts();
    File f = recentPlayersDat;
    if (f.exists()) {
      try {
        lastLogoutUUIDs.addAll(read(f));
        recentLogouts.setLastLogouts(lastLogoutUUIDs);
      } catch (IOException error) {
        FreeRPG.log(Level.ERROR, error.getMessage());
      }
    }
  }

  /** Reads the player ids. Damaged lines are skipped: this list only speeds up loading. */
  static List<UUID> read(File file) throws IOException {
    List<UUID> uuids = new ArrayList<>();
    int damaged = 0;
    String content = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
    for (String line : content.split("\\R")) {
      String text = line.trim();
      if (text.isEmpty()) {
        continue;
      }
      UUID uuid = parse(text);
      if (uuid == null) {
        damaged++;
      } else if (!uuids.contains(uuid)) {
        uuids.add(uuid);
      }
    }
    if (damaged > 0) {
      FreeRPG.log(Level.WARN, "[FreeRPG] Skipped " + damaged + " damaged line(s) in "
          + file.getPath());
    }
    return uuids;
  }

  /** The id, or null. UUID.fromString also accepts ids that were cut off, those are damaged too. */
  private static UUID parse(String text) {
    try {
      UUID uuid = UUID.fromString(text);
      return uuid.toString().equalsIgnoreCase(text) ? uuid : null;
    } catch (IllegalArgumentException e) {
      return null;
    }
  }

  static void write(File file, List<UUID> uuids) throws IOException {
    StringBuilder content = new StringBuilder();
    for (UUID uuid : uuids) {
      content.append(uuid).append('\n');
    }
    SafeYaml.writeAtomically(file.getAbsoluteFile().toPath(),
        content.toString().getBytes(StandardCharsets.UTF_8));
  }

  public void writeRecentPlayers() {
    synchronized (mc.carlton.freerpg.core.serverFileManagement.SaveLock.LOCK) {
      writeRecentPlayersUnlocked();
    }
  }

  private void writeRecentPlayersUnlocked() {
    File f = recentPlayersDat;
    RecentLogouts recentLogouts = new RecentLogouts();
    ArrayList<UUID> lastLogouts = new ArrayList<>(recentLogouts.getLastLogouts()); //We copy here to avoid concurrent modification exception
    try {
      write(f, lastLogouts);
    } catch (IOException error) {
      FreeRPG.log(Level.ERROR, error.getMessage());
    }
  }

  public void initializeRecentPlayersFile() {
    Plugin plugin = FreeRPG.getPlugin(FreeRPG.class);
    File serverData = new File(plugin.getDataFolder(), File.separator + "ServerData");
    File f = new File(serverData, "recentPlayers.dat");
    f.setReadable(true, false);
    f.setWritable(true, false);
    recentPlayersDat = f;
    //When  file is created for the first time...
    try {
      if (!f.exists()) {
        f.createNewFile();
      }
    } catch (IOException error) {
      FreeRPG.log(Level.ERROR, error.getMessage());
    }

  }

}

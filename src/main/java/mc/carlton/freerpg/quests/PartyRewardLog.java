package mc.carlton.freerpg.quests;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import mc.carlton.freerpg.FreeRPG;
import mc.carlton.freerpg.core.serverFileManagement.SafeYaml;
import org.apache.logging.log4j.Level;
import org.bukkit.configuration.file.YamlConfiguration;

/**
 * Remembers who already got the party quest prize of the day, also over a restart. Without it a
 * player could get the prize of several parties on one day.
 */
final class PartyRewardLog {

  private final File file;
  private final Map<UUID, String> claimedDay = new HashMap<>();

  PartyRewardLog(File file) {
    this.file = file;
    if (!file.exists()) {
      return;
    }
    YamlConfiguration yaml = SafeYaml.load(file);
    for (String key : yaml.getKeys(false)) {
      try {
        claimedDay.put(UUID.fromString(key), yaml.getString(key, ""));
      } catch (IllegalArgumentException ignored) {
        // not a player id, skip
      }
    }
  }

  /** Marks the prize of this day as given. False when the player already had it. */
  synchronized boolean claim(UUID player, String day) {
    if (day.equals(claimedDay.get(player))) {
      return false;
    }
    claimedDay.values().removeIf(claimed -> !claimed.equals(day)); // earlier days are not needed
    claimedDay.put(player, day);
    YamlConfiguration yaml = new YamlConfiguration();
    claimedDay.forEach((uuid, claimed) -> yaml.set(uuid.toString(), claimed));
    try {
      SafeYaml.save(yaml, file);
    } catch (IOException e) {
      FreeRPG.log(Level.ERROR, "[FreeRPG] Could not save " + file.getName() + ": "
          + e.getMessage());
    }
    return true;
  }
}

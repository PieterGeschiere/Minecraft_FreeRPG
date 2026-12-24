package mc.carlton.freerpg.core.serverFileManagement;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import mc.carlton.freerpg.FreeRPG;
import org.apache.logging.log4j.Level;
import org.bukkit.configuration.file.YamlConfiguration;

/**
 * The items the Better Resurrection perk keeps between a death and the respawn. They are written to
 * disk at once, so they survive a restart or crash while the player is on the death screen.
 */
public final class SavedDropsStore {

  private final File file;
  private YamlConfiguration yaml;

  public SavedDropsStore(File file) {
    this.file = file;
  }

  private YamlConfiguration yaml() {
    if (yaml == null) {
      yaml = SafeYaml.load(file);
    }
    return yaml;
  }

  /** Adds to what is already kept, so nothing is lost when a player dies twice in a row. */
  public synchronized void add(UUID player, List<?> items) {
    if (items.isEmpty()) {
      return;
    }
    List<Object> all = new ArrayList<>(yaml().getList(player.toString(), List.of()));
    all.addAll(items);
    yaml().set(player.toString(), all);
    save();
  }

  /** Returns the kept items and forgets them. */
  public synchronized List<Object> take(UUID player) {
    List<?> items = yaml().getList(player.toString());
    if (items == null) {
      return List.of();
    }
    yaml().set(player.toString(), null);
    save();
    return new ArrayList<>(items);
  }

  private void save() {
    try {
      SafeYaml.save(yaml(), file);
    } catch (IOException e) {
      FreeRPG.log(Level.ERROR,
          "[FreeRPG] Could not save " + file.getName() + ": " + e.getMessage());
    }
  }
}

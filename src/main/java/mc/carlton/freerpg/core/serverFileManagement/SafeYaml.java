package mc.carlton.freerpg.core.serverFileManagement;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import mc.carlton.freerpg.FreeRPG;
import org.apache.logging.log4j.Level;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

/**
 * Loads and saves YAML files that hold player data.
 *
 * <p>{@code YamlConfiguration.loadConfiguration} returns an empty configuration for a damaged file,
 * and saving that wipes the player. Here a damaged file is first copied to the {@code backups}
 * folder next to it, and the last good copy is used in its place. Files are written to a temporary
 * file first, so a crash cannot leave a half-written one.
 */
public final class SafeYaml {

  static final String BACKUP_FOLDER = "backups";

  /** The copy made of a damaged file, so that reading it twice does not copy it twice. */
  private static final Map<String, Preserved> PRESERVED = new ConcurrentHashMap<>();
  /** Damaged files that could not be copied to the backups folder: these are never overwritten. */
  private static final Set<String> UNPRESERVED = ConcurrentHashMap.newKeySet();

  private record Preserved(File copy, long modified, long size) {

  }

  private SafeYaml() {
  }

  /** The last good copy of a file (it does not have to exist). */
  static File backupOf(File file) {
    return new File(new File(file.getAbsoluteFile().getParentFile(), BACKUP_FOLDER),
        file.getName());
  }

  /** Whether the file can be parsed. A missing file counts as valid. */
  public static boolean isValid(File file) {
    try {
      parse(file);
      return true;
    } catch (IOException | InvalidConfigurationException e) {
      return false;
    }
  }

  private static YamlConfiguration parse(File file)
      throws IOException, InvalidConfigurationException {
    YamlConfiguration yaml = new YamlConfiguration();
    if (file.exists()) {
      yaml.load(file);
    }
    return yaml;
  }

  /** Loads a file. A damaged one is kept in the backups folder and its last good copy is used. */
  public static YamlConfiguration load(File file) {
    synchronized (SaveLock.LOCK) {
      String reason;
      try {
        YamlConfiguration yaml = parse(file);
        // A crash can also leave a file of zero bytes ("{}" is a normal file without content)
        if (file.length() > 0 || !file.exists() || !backupOf(file).exists()) {
          UNPRESERVED.remove(file.getAbsolutePath());
          return yaml;
        }
        reason = "the file is empty";
      } catch (IOException | InvalidConfigurationException e) {
        reason = e.getMessage();
      }
      FreeRPG.log(Level.ERROR, "[FreeRPG] " + file.getPath() + " is damaged: " + reason);
      File kept = preserve(file);
      if (kept != null) {
        FreeRPG.log(Level.ERROR, "[FreeRPG] The damaged file was kept as " + kept.getPath());
      }
      return loadBackup(file);
    }
  }

  private static YamlConfiguration loadBackup(File file) {
    File backup = backupOf(file);
    try {
      YamlConfiguration yaml = parse(backup);
      if (!yaml.getKeys(false).isEmpty()) {
        FreeRPG.log(Level.WARN, "[FreeRPG] Using the last good copy: " + backup.getPath());
        return yaml;
      }
    } catch (IOException | InvalidConfigurationException e) {
      FreeRPG.log(Level.ERROR, "[FreeRPG] The last good copy is damaged too: " + e.getMessage());
    }
    FreeRPG.log(Level.ERROR, "[FreeRPG] There is no good copy of " + file.getName()
        + ", so it starts again with default values.");
    return new YamlConfiguration();
  }

  /** Copies a damaged file to the backups folder. Returns the copy, or null when that failed. */
  public static File preserve(File file) {
    Preserved before = PRESERVED.get(file.getAbsolutePath());
    if (before != null && before.copy().exists() && before.modified() == file.lastModified()
        && before.size() == file.length()) {
      return before.copy();
    }
    File backup = backupOf(file);
    try {
      Files.createDirectories(backup.getParentFile().toPath());
      File kept = new File(backup.getPath() + ".damaged-" + System.currentTimeMillis());
      Files.copy(file.toPath(), kept.toPath(), StandardCopyOption.REPLACE_EXISTING);
      UNPRESERVED.remove(file.getAbsolutePath());
      PRESERVED.put(file.getAbsolutePath(), new Preserved(kept, file.lastModified(), file.length()));
      return kept;
    } catch (IOException e) {
      UNPRESERVED.add(file.getAbsolutePath());
      FreeRPG.log(Level.ERROR, "[FreeRPG] Could not copy the damaged file " + file.getPath()
          + ", it will not be overwritten: " + e.getMessage());
      return null;
    }
  }

  /** Saves a file, keeping the previous version as the last good copy. */
  public static void save(FileConfiguration yaml, File file) throws IOException {
    synchronized (SaveLock.LOCK) {
      boolean damaged = !isValid(file) || UNPRESERVED.contains(file.getAbsolutePath());
      if (damaged && preserve(file) == null) {
        throw new IOException(file.getPath() + " is damaged and could not be copied, not saved");
      }
      Path target = file.getAbsoluteFile().toPath();
      Files.createDirectories(target.getParent());
      Path backup = backupOf(file).toPath();
      if (!Files.exists(target)) {
        Files.deleteIfExists(backup); // the file was removed on purpose, do not bring it back later
      } else if (!damaged && Files.size(target) > 0) {
        Files.createDirectories(backup.getParent());
        Files.copy(target, backup, StandardCopyOption.REPLACE_EXISTING);
      }
      String content = yaml.saveToString();
      // An empty configuration is saved as "{}", so that a file of zero bytes always means damage
      writeAtomically(target, (content.isEmpty() ? "{}\n" : content).getBytes(StandardCharsets.UTF_8));
    }
  }

  /** Writes to a temporary file and moves it over the target. */
  static void writeAtomically(Path target, byte[] content) throws IOException {
    Path temp = target.resolveSibling(target.getFileName() + ".tmp");
    Files.write(temp, content);
    Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
  }
}

package mc.carlton.freerpg.core.serverFileManagement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SafeYamlTest {

  private static final String BROKEN = "digging:\n  level: 500\n bad indent: [";

  @TempDir
  Path folder;

  private File file() {
    return folder.resolve("player.yml").toFile();
  }

  private void saveLevel(int level) throws IOException {
    YamlConfiguration yaml = SafeYaml.load(file());
    yaml.set("digging.level", level);
    SafeYaml.save(yaml, file());
  }

  private List<Path> damagedCopies() throws IOException {
    Path backups = folder.resolve(SafeYaml.BACKUP_FOLDER);
    if (!Files.exists(backups)) {
      return List.of();
    }
    try (Stream<Path> files = Files.list(backups)) {
      return files.filter(p -> p.getFileName().toString().contains(".damaged-")).toList();
    }
  }

  @Test
  void damagedFileUsesTheLastGoodCopyAndIsKept() throws IOException {
    saveLevel(499);
    saveLevel(500);
    Files.writeString(file().toPath(), BROKEN);

    YamlConfiguration loaded = SafeYaml.load(file());

    assertEquals(499, loaded.getInt("digging.level"));
    assertEquals(1, damagedCopies().size());
    assertEquals(BROKEN, Files.readString(damagedCopies().getFirst()));
  }

  @Test
  void damagedFileWithoutGoodCopyIsStillKept() throws IOException {
    Files.writeString(file().toPath(), BROKEN);
    saveLevel(0); // what a login does: load, fill in the defaults, save
    assertEquals(BROKEN, Files.readString(damagedCopies().getFirst()));
  }

  @Test
  void savingOverADamagedFileKeepsItAndTheGoodCopy() throws IOException {
    saveLevel(1);
    saveLevel(2);
    YamlConfiguration memory = SafeYaml.load(file());
    Files.writeString(file().toPath(), BROKEN);
    SafeYaml.save(memory, file());

    assertEquals(2, SafeYaml.load(file()).getInt("digging.level"));
    assertEquals(1, damagedCopies().size());
    assertTrue(SafeYaml.isValid(SafeYaml.backupOf(file())));
  }

  @Test
  void truncatedFileUsesTheLastGoodCopy() throws IOException {
    saveLevel(7);
    saveLevel(8);
    Files.write(file().toPath(), new byte[0]);
    assertEquals(7, SafeYaml.load(file()).getInt("digging.level"));
  }

  @Test
  void deletedFileStartsFreshAndForgetsTheOldCopy() throws IOException {
    saveLevel(7);
    saveLevel(8);
    Files.delete(file().toPath());
    assertTrue(SafeYaml.load(file()).getKeys(false).isEmpty());
    saveLevel(0);
    assertFalse(SafeYaml.backupOf(file()).exists());
  }

  @Test
  void syntaxErrorsAreRecognised() throws IOException {
    assertTrue(SafeYaml.isValid(file())); // missing
    Files.writeString(file().toPath(), "a: 1\n");
    assertTrue(SafeYaml.isValid(file()));
    Files.writeString(file().toPath(), BROKEN);
    assertFalse(SafeYaml.isValid(file()));
  }

  @Test
  void keptDropsSurviveARestartAndAreGivenOnce() {
    UUID player = UUID.randomUUID();
    File drops = folder.resolve("resurrectionItems.yml").toFile();
    new SavedDropsStore(drops).add(player, List.of("sword"));
    new SavedDropsStore(drops).add(player, List.of("bow"));

    assertEquals(List.of("sword", "bow"), new SavedDropsStore(drops).take(player));
    assertEquals(List.of(), new SavedDropsStore(drops).take(player));
  }

  @Test
  void onlyPlayerFilesHaveAUuid() {
    UUID player = UUID.randomUUID();
    assertEquals(player, PlayerFilesManager.uuidOf(new File(player + ".yml")).orElseThrow());
    for (String name : List.of("backups", "notes.yml", player + ".yml.tmp", player + ".yml.bak",
        "zzzzzzzz-zzzz-zzzz-zzzz-zzzzzzzzzzzz.yml")) {
      assertTrue(PlayerFilesManager.uuidOf(new File(name)).isEmpty(), name);
    }
  }
}

package mc.carlton.freerpg.weaponskills;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.File;
import java.nio.file.Files;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class WeaponSkillBoardTest {

  @TempDir
  File folder;

  private File write(UUID uuid, long exp) throws Exception {
    File file = new File(folder, uuid + ".yml");
    String id = WeaponSkill.values()[0].getId();
    Files.writeString(file.toPath(),
        "name: tester\n" + id + ":\n  experience: " + exp + "\n  level: 3\n");
    return file;
  }

  @Test
  void filesAreReadAgainOnlyWhenTheyChangeAndForgottenWhenGone() throws Exception {
    UUID uuid = UUID.randomUUID();
    WeaponSkill skill = WeaponSkill.values()[0];
    File file = write(uuid, 100);
    assertEquals(true, file.setLastModified(1_000_000));
    Files.writeString(new File(folder, "notes.yml").toPath(), "x: 1");
    WeaponSkillBoard.refresh(folder);
    assertEquals(100, WeaponSkillBoard.saved().get(uuid).experience(skill));

    write(uuid, 250);
    assertEquals(true, file.setLastModified(2_000_000));
    WeaponSkillBoard.refresh(folder);
    assertEquals(250, WeaponSkillBoard.saved().get(uuid).experience(skill));

    Files.delete(file.toPath());
    WeaponSkillBoard.refresh(folder);
    assertFalse(WeaponSkillBoard.saved().containsKey(uuid));
  }
}

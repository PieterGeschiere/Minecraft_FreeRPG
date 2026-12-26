package mc.carlton.freerpg.core.serverFileManagement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class YMLManagerTest {

  private static YamlConfiguration yaml(String text) throws Exception {
    YamlConfiguration yaml = new YamlConfiguration();
    yaml.loadFromString(text);
    return yaml;
  }

  @Test
  void extraKeysAreNoReasonToRewriteTheFile() throws Exception {
    YamlConfiguration defaults = yaml("a: 1\nb:\n  c: 2\n");
    assertFalse(YMLManager.needsUpdate(yaml("a: 5\nb:\n  c: 3\n  mine: 4\n"), defaults));
    assertTrue(YMLManager.needsUpdate(yaml("a: 5\nmine: 4\n"), defaults));
  }

  @Test
  void anAddedLanguageNeedsEveryEnglishText() throws Exception {
    YamlConfiguration defaults = yaml("lang:\n  enUs:\n    x: hi\n    y: bye\n");
    assertTrue(YMLManager.needsUpdate(
        yaml("lang:\n  enUs:\n    x: hi\n    y: bye\n  mine:\n    x: hoi\n"), defaults));
    assertFalse(YMLManager.needsUpdate(
        yaml("lang:\n  enUs:\n    x: hi\n    y: bye\n  mine:\n    x: hoi\n    y: doei\n"),
        defaults));
  }

  @Test
  void theBundledFilesDoNotAskForAnUpdateOfThemselves() {
    for (String name : new String[]{"config.yml", "advancedConfig.yml", "languages.yml"}) {
      YamlConfiguration file = YamlConfiguration.loadConfiguration(
          new File("src/main/resources", name));
      assertFalse(file.getKeys(false).isEmpty(), name);
      assertFalse(YMLManager.needsUpdate(file, file), name);
    }
  }

  @Test
  void settingsOfTheAdministratorAreKept() throws Exception {
    YamlConfiguration updated = yaml("a: 1\nplain: 7\nnewKey: 3\n");
    assertTrue(YMLManager.keepExtraKeys(
        yaml("a: 5\nplain:\n  below: 1\nextra:\n  list: [x, y]\n"), updated));
    assertEquals(1, updated.getInt("a")); // known keys are copied elsewhere
    assertEquals(7, updated.getInt("plain")); // a plain value is not turned into a section
    assertEquals(java.util.List.of("x", "y"), updated.getStringList("extra.list"));
    assertFalse(YMLManager.keepExtraKeys(yaml("a: 5\n"), updated));
  }
}

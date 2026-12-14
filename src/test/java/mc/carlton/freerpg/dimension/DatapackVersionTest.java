package mc.carlton.freerpg.dimension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class DatapackVersionTest {

  private static Map<String, byte[]> pack(String... pairs) {
    Map<String, byte[]> map = new LinkedHashMap<>();
    for (int i = 0; i < pairs.length; i += 2) {
      map.put(pairs[i], pairs[i + 1].getBytes(StandardCharsets.UTF_8));
    }
    return map;
  }

  @Test
  void sameFilesGiveTheSameVersion() {
    assertEquals(MoonfallManager.datapackVersion(pack("a.json", "{}", "b.json", "[1]")),
        MoonfallManager.datapackVersion(pack("a.json", "{}", "b.json", "[1]")));
  }

  @Test
  void lineEndingsDoNotCount() {
    assertEquals(MoonfallManager.datapackVersion(pack("a.json", "{\n}\n")),
        MoonfallManager.datapackVersion(pack("a.json", "{\r\n}\r\n")));
  }

  @Test
  void changedContentOrNameGivesANewVersion() {
    String base = MoonfallManager.datapackVersion(pack("a.json", "{}"));
    assertNotEquals(base, MoonfallManager.datapackVersion(pack("a.json", "{ }")));
    assertNotEquals(base, MoonfallManager.datapackVersion(pack("b.json", "{}")));
    assertNotEquals(base, MoonfallManager.datapackVersion(pack("a.json", "{}", "c.json", "")));
  }
}

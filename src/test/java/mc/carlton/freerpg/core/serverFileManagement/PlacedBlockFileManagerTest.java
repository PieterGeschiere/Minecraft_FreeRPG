package mc.carlton.freerpg.core.serverFileManagement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import mc.carlton.freerpg.core.info.server.PlacedBlocksManager;
import org.bukkit.Location;
import org.bukkit.World;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PlacedBlockFileManagerTest {

  @TempDir
  Path folder;

  private final PlacedBlocksManager manager = new PlacedBlocksManager();

  @AfterEach
  void reset() {
    manager.setRecords(List.of());
  }

  private static World world(String name) {
    return (World) Proxy.newProxyInstance(World.class.getClassLoader(), new Class<?>[]{World.class},
        (proxy, method, args) -> switch (method.getName()) {
          case "getName" -> name;
          case "hashCode" -> name.hashCode();
          case "equals" -> proxy == args[0];
          default -> null;
        });
  }

  @Test
  void blocksOfAWorldThatIsNotLoadedAreTrackedAndSavedAgain() throws IOException {
    File file = folder.resolve("blockLocations.dat").toFile();
    Files.writeString(file.toPath(), "world,1,2,3\nlate_world,-5,64,9\n");

    manager.setRecords(PlacedBlockFileManager.read(file)); // no world exists at this point
    PlacedBlockFileManager.write(file, manager.getRecords());

    assertEquals(Set.of("world,1,2,3", "late_world,-5,64,9"),
        Set.copyOf(Files.readAllLines(file.toPath())));
    assertTrue(manager.isLocationTracked(new Location(world("late_world"), -5, 64, 9)));
    assertFalse(manager.isLocationTracked(new Location(world("world"), -5, 64, 9)));
  }

  @Test
  void worldNameWithACommaIsRead() {
    assertEquals(new PlacedBlockLine.Parsed("a,b", 1, 2, 3),
        PlacedBlockLine.parse(PlacedBlockLine.format("a,b", 1, 2, 3)).orElseThrow());
  }
}

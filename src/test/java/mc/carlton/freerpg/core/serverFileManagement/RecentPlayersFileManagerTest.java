package mc.carlton.freerpg.core.serverFileManagement;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RecentPlayersFileManagerTest {

  private static final UUID A = UUID.fromString("11111111-2222-3333-4444-555555555555");
  private static final UUID B = UUID.fromString("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee");

  @TempDir
  Path folder;

  private File file() {
    return folder.resolve("recentPlayers.dat").toFile();
  }

  @Test
  void damagedLinesAreSkippedAndGoodOnesKept() throws Exception {
    Files.writeString(file().toPath(), A + "\r\n\nnot-a-uuid\n\0\0\0\n" + B + "\n"
        + A.toString().substring(0, 30));
    assertEquals(List.of(A, B), RecentPlayersFileManager.read(file()));
  }

  @Test
  void emptyFileGivesNoPlayers() throws Exception {
    Files.writeString(file().toPath(), "");
    assertEquals(List.of(), RecentPlayersFileManager.read(file()));
  }

  @Test
  void writtenListIsReadBackInOrderWithoutLeftovers() throws Exception {
    RecentPlayersFileManager.write(file(), List.of(A));
    RecentPlayersFileManager.write(file(), List.of(B, A));
    assertEquals(List.of(B, A), RecentPlayersFileManager.read(file()));
    assertArrayEquals(new String[] {"recentPlayers.dat"}, folder.toFile().list());
  }
}

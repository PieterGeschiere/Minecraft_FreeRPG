package mc.carlton.freerpg.core.serverFileManagement;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import mc.carlton.freerpg.FreeRPG;
import mc.carlton.freerpg.core.info.server.PlacedBlocksManager;
import org.apache.logging.log4j.Level;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.plugin.Plugin;

public class PlacedBlockFileManager {

  static File placedBlocksDat;


  public void initializePlacedBlocks() {
    try {
      new PlacedBlocksManager().setRecords(read(placedBlocksDat));
    } catch (IOException error) {
      FreeRPG.log(Level.ERROR, "[FreeRPG] Could not read the placed blocks: " + error.getMessage());
      SafeYaml.preserve(placedBlocksDat); // the next save replaces the file
    }
  }

  public void writePlacedBlocks() {
    try {
      write(placedBlocksDat, new PlacedBlocksManager().getRecords());
    } catch (IOException error) {
      FreeRPG.log(Level.ERROR, "[FreeRPG] Could not save the placed blocks: " + error.getMessage());
    }
  }

  static List<PlacedBlockLine.Parsed> read(File file) throws IOException {
    List<PlacedBlockLine.Parsed> records = new ArrayList<>();
    if (!file.exists()) {
      return records;
    }
    try (BufferedReader reader = Files.newBufferedReader(file.toPath())) {
      String line = reader.readLine();
      while (line != null) {
        PlacedBlockLine.parse(line).ifPresent(records::add);
        line = reader.readLine();
      }
    }
    return records;
  }

  static void write(File file, Collection<PlacedBlockLine.Parsed> records) throws IOException {
    synchronized (SaveLock.LOCK) {
      File temp = new File(file.getPath() + ".tmp");
      try (BufferedWriter writer = Files.newBufferedWriter(temp.toPath())) {
        for (PlacedBlockLine.Parsed record : records) {
          writer.write(PlacedBlockLine.format(record.world(), record.x(), record.y(), record.z()));
          writer.write("\n");
        }
      }
      Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
    }
  }

  public void initializePlacedBlocksFile() {
    Plugin plugin = FreeRPG.getPlugin(FreeRPG.class);
    File serverData = new File(plugin.getDataFolder(), File.separator + "ServerData");
    File f = new File(serverData, "blockLocations.dat");
    f.setReadable(true, false);
    f.setWritable(true, false);
    placedBlocksDat = f;
    String path = f.getPath();
    World world = Bukkit.getServer().getWorlds().get(0);
    String worldName = world.getName();
    //When BlocksPlacedData file is created for the first time...
    try {
      if (!f.exists()) {
        f.createNewFile();
        try (FileWriter fileWriter = new FileWriter(path)) {
          fileWriter.write(worldName + ",0,0,0");
          fileWriter.write("\n");
          fileWriter.write(worldName + ",1,1,1");
        } catch (IOException exception) {
          exception.printStackTrace();
        }
      }
    } catch (IOException error) {
      FreeRPG.log(Level.ERROR, error.getMessage());
    }

  }
}

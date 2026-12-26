package mc.carlton.freerpg.dimension;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** /frpg moonfall enter | leave | status, and the admin commands. */
public final class MoonfallCommands {

  private static final String PREFIX = "§9[Moonfall] §f";
  private static final String ADMIN = "freerpg.moonfall.admin";

  private MoonfallCommands() {
  }

  public static boolean handle(CommandSender sender, String[] args) {
    // args[0] is "moonfall"
    String sub = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "status";
    switch (sub) {
      case "enter" -> {
        if (!(sender instanceof Player player)) {
          return say(sender, "Only players can enter Moonfall.");
        }
        if (!sender.hasPermission(ADMIN)) {
          MoonfallText.send(player, "moonfallPortalOnly");
          return true;
        }
        MoonfallText.raw(player, MoonfallManager.enter(player));
      }
      case "leave" -> {
        if (!(sender instanceof Player player)) {
          return say(sender, "Only players can leave Moonfall.");
        }
        MoonfallText.raw(player, MoonfallManager.leave(player));
      }
      case "status", "info" -> status(sender);
      case "progress", "goals" -> {
        if (!(sender instanceof Player player)) {
          return say(sender, "Only players have progress.");
        }
        MoonfallGoals.show(player);
      }
      case "top" -> MoonfallGoals.top(sender);
      case "modifier" -> {
        if (!sender.hasPermission(ADMIN)) {
          return say(sender, "You are not allowed to do that.");
        }
        modifier(sender, args);
      }
      case "boss" -> {
        if (!sender.hasPermission(ADMIN)) {
          return say(sender, "You are not allowed to do that.");
        }
        String action = args.length > 2 ? args[2].toLowerCase(Locale.ROOT) : "status";
        if (action.equals("spawn")) {
          if (!(sender instanceof Player player)) {
            return say(sender, "Only players can spawn the Moonwarden at their location.");
          }
          boolean strong = args.length > 3 && args[3].equalsIgnoreCase("empowered");
          String problem = MoonfallBoss.spawn(player.getLocation(), player, true, strong);
          say(sender, problem == null ? "The Moonwarden wakes." : problem);
        } else if (action.equals("cancel")) {
          MoonfallBoss.cancel("moonfallBossSentAway");
          say(sender, "Boss fight cancelled.");
        } else {
          say(sender, MoonfallBoss.active() ? "The Moonwarden is awake." : "The Moonwarden sleeps.");
        }
      }
      case "reload" -> {
        if (!sender.hasPermission(ADMIN)) {
          return say(sender, "You are not allowed to do that.");
        }
        say(sender, MoonfallManager.reload());
      }
      case "debug" -> {
        if (!sender.hasPermission(ADMIN)) {
          return say(sender, "You are not allowed to do that.");
        }
        debug(sender, args);
      }
      case "landing" -> {
        if (!sender.hasPermission(ADMIN)) {
          return say(sender, "You are not allowed to do that.");
        }
        landing(sender, args);
      }
      case "structure", "structures" -> {
        if (!sender.hasPermission(ADMIN)) {
          return say(sender, "You are not allowed to do that.");
        }
        structure(sender, args);
      }
      default -> say(sender, "Use: /frpg moonfall leave | status | progress | top"
          + (sender.hasPermission(ADMIN) ? " | enter | modifier set <id> | modifier skip | boss spawn [empowered]|cancel | structure | landing [find] | reload" : ""));
    }
    return true;
  }

  /** Shows where players arrive, or moves that to better land ({@code find}). */
  private static void landing(CommandSender sender, String[] args) {
    if (MoonfallManager.world() == null) {
      status(sender);
      return;
    }
    if (args.length > 2 && args[2].equalsIgnoreCase("find")) {
      say(sender, MoonfallLanding.move(MoonfallManager.world())
          ? "Players now arrive at a new landing shrine. The old one stays and its portal still works."
          : "There is no better land within " + MoonfallLanding.SEARCH_REACH
              + " blocks of landing.x and landing.z in moonfall.yml. Change those and try again.");
    }
    org.bukkit.Location at = MoonfallLanding.arrival(MoonfallManager.world());
    say(sender, "Players arrive at " + at.getBlockX() + ", " + at.getBlockY() + ", " + at.getBlockZ() + ".");
  }

  private static void status(CommandSender sender) {
    Player player = sender instanceof Player p ? p : null;
    String problem = MoonfallManager.status();
    if (problem != null) {
      if (player != null) {
        MoonfallText.raw(player, MoonfallManager.unavailable(player));
      } else {
        say(sender, "Moonfall is off: " + problem);
      }
      return;
    }
    say(sender, MoonfallText.text(player, "moonfallOpen"));
    if (MoonfallConfig.modifiersEnabled()) {
      MoonfallModifier modifier = MoonfallManager.currentModifier();
      long seconds = MoonfallManager.ticksLeftInDay() / 20;
      say(sender, MoonfallText.text(player, "moonfallToday", "name",
          "@" + MoonfallManager.nameKey(modifier), "info", "@" + MoonfallManager.infoKey(modifier))
          + " (" + seconds / 60 + "m " + seconds % 60 + "s)");
    }
  }

  private static void modifier(CommandSender sender, String[] args) {
    String action = args.length > 2 ? args[2].toLowerCase(Locale.ROOT) : "info";
    if (MoonfallManager.world() == null && !action.equals("info")) {
      say(sender, "Moonfall is not loaded.");
      return;
    }
    switch (action) {
      case "skip" -> {
        MoonfallManager.skipDay();
        say(sender, "Started the next Moonfall day.");
      }
      case "set" -> {
        MoonfallModifier chosen = args.length > 3 ? MoonfallModifier.parse(args[3]).orElse(null)
            : null;
        if (chosen == null) {
          say(sender, "Unknown modifier. Options: " + String.join(", ", ids()));
          return;
        }
        MoonfallManager.setModifier(chosen, Math.max(0, MoonfallManager.currentDay()));
        say(sender, "Today's modifier is now " + chosen.displayName() + ".");
      }
      default -> status(sender);
    }
  }

  private static void structure(CommandSender sender, String[] args) {
    String action = args.length > 2 ? args[2].toLowerCase(Locale.ROOT) : "list";
    if (action.equals("place")) {
      StructureType type = args.length > 3 ? StructureType.parse(args[3]).orElse(null) : null;
      int[] at = spot(sender, args, 4);
      if (type == null) {
        say(sender, "Give a structure: " + String.join(", ", structureIds()));
      } else if (at == null) {
        say(sender, "Stand inside Moonfall, or add the coordinates: structure place <type> <x> <z>.");
      } else {
        boolean placed = MoonfallStructures.place(MoonfallManager.world(), type, at[0], at[1],
            new java.util.Random());
        say(sender, placed ? type.displayName() + " placed at " + at[0] + ", " + at[1] + "."
            : "It could not be placed there (no ground).");
      }
      return;
    }
    if (action.equals("export")) {
      StructureType type = args.length > 3 ? StructureType.parse(args[3]).orElse(null) : null;
      int[] at = spot(sender, args, 4);
      if (type == null || !type.isArena()) {
        say(sender, "Only the arena can be exported: structure export moonArena");
      } else if (at == null) {
        say(sender, "Stand inside Moonfall, or add the coordinates: structure export <type> <x> <z>.");
      } else {
        try {
          java.io.File file = MoonfallStructures.export(MoonfallManager.world(), type, at[0], at[1]);
          say(sender, file == null ? "It could not be built there (no ground)."
              : "Saved " + file.getPath() + ". Edit it with structure blocks and put it back here to "
              + "replace the generated version.");
        } catch (java.io.IOException | RuntimeException e) {
          say(sender, "Saving failed: " + e.getMessage());
        }
      }
      return;
    }
    say(sender, "Structures with a mechanic in the world:");
    MoonfallStructures.counts().forEach((type, count) ->
        sender.sendMessage("  " + type.displayName() + ": " + count));
    say(sender, "Place one with /frpg moonfall structure place <type>.");
  }

  /** The x and z to build at: given as arguments, or 12 blocks east of a player inside Moonfall. */
  private static int[] spot(CommandSender sender, String[] args, int from) {
    if (MoonfallManager.world() == null) {
      return null;
    }
    if (args.length > from + 1) {
      try {
        return new int[] {Integer.parseInt(args[from]), Integer.parseInt(args[from + 1])};
      } catch (NumberFormatException e) {
        return null;
      }
    }
    if (sender instanceof Player player && MoonfallManager.isMoonfall(player.getWorld())) {
      return new int[] {player.getLocation().getBlockX() + 12, player.getLocation().getBlockZ()};
    }
    return null;
  }

  /**
   * /frpg moonfall debug survey [x z radius step]: prints a map of the terrain (top block height, one
   * digit per 10 blocks, "." for void) and the biomes (their first letter), and some numbers.
   */
  private static void debug(CommandSender sender, String[] args) {
    org.bukkit.World world = MoonfallManager.world();
    if (args.length > 0 && args[args.length - 1].startsWith("@")) {
      String wanted = args[args.length - 1].substring(1);
      args = java.util.Arrays.copyOf(args, args.length - 1);
      world = null;
      for (org.bukkit.World candidate : org.bukkit.Bukkit.getWorlds()) {
        if (candidate.getKey().toString().equals(wanted)) {
          world = candidate;
        }
      }
    }
    if (world == null) {
      say(sender, "Moonfall is not loaded.");
      return;
    }
    if (args.length > 2 && args[2].equalsIgnoreCase("slice")) {
      slice(sender, world, args);
      return;
    }
    if (args.length > 2 && args[2].equalsIgnoreCase("census")) {
      census(sender, world, args);
      return;
    }
    if (args.length > 2 && args[2].equalsIgnoreCase("landing")) {
      org.bukkit.Location at = MoonfallLanding.arrival(world);
      say(sender, "Landing platform ready, arrival at " + at.getBlockX() + ", " + at.getBlockY() + ", "
          + at.getBlockZ() + ".");
      return;
    }
    int cx = 0;
    int cz = 0;
    int radius = 96;
    int step = 8;
    try {
      if (args.length > 3) {
        cx = Integer.parseInt(args[3]);
        cz = Integer.parseInt(args[4]);
      }
      if (args.length > 5) {
        radius = Math.max(8, Math.min(256, Integer.parseInt(args[5])));
      }
      if (args.length > 6) {
        step = Math.max(2, Math.min(32, Integer.parseInt(args[6])));
      }
    } catch (RuntimeException e) {
      say(sender, "Use: debug survey <x> <z> [radius] [step]");
      return;
    }
    java.util.Map<String, Integer> biomes = new java.util.TreeMap<>();
    java.util.Map<String, java.util.Map<String, Integer>> tops = new java.util.TreeMap<>();
    boolean summary = args.length > 7 && args[7].equalsIgnoreCase("summary");
    StringBuilder heights = new StringBuilder();
    StringBuilder biomeMap = new StringBuilder();
    int columns = 0;
    int solid = 0;
    int min = Integer.MAX_VALUE;
    int max = Integer.MIN_VALUE;
    for (int z = cz - radius; z <= cz + radius; z += step) {
      for (int x = cx - radius; x <= cx + radius; x += step) {
        int ground = MoonfallStructures.findGround(world, x, z);
        columns++;
        if (ground == Integer.MIN_VALUE) {
          heights.append('.');
          biomeMap.append('.');
          continue;
        }
        solid++;
        min = Math.min(min, ground);
        max = Math.max(max, ground);
        heights.append(Character.forDigit(Math.max(0, Math.min(15, ground / 16)), 16));
        String biome = world.getBlockAt(x, ground, z).getBiome().getKey().getKey();
        biomes.merge(biome, 1, Integer::sum);
        tops.computeIfAbsent(biome, k -> new java.util.HashMap<>())
            .merge(world.getBlockAt(x, ground, z).getType().name().toLowerCase(), 1, Integer::sum);
        biomeMap.append(biome.charAt(0));
      }
      heights.append('\n');
      biomeMap.append('\n');
    }
    if (!summary) {
      sender.sendMessage("heights (1 hex digit = 16 blocks, . = void), step " + step + ":\n" + heights);
      sender.sendMessage("biomes by first letter:\n" + biomeMap);
    }
    StringBuilder tally = new StringBuilder("top blocks per biome:\n");
    for (java.util.Map.Entry<String, java.util.Map<String, Integer>> entry : tops.entrySet()) {
      tally.append(entry.getKey()).append(':');
      entry.getValue().entrySet().stream().sorted((l, r) -> r.getValue() - l.getValue()).limit(5)
          .forEach(e -> tally.append(' ').append(e.getKey()).append('=').append(e.getValue()));
      tally.append('\n');
    }
    sender.sendMessage(tally.toString());
    sender.sendMessage("columns " + columns + ", with ground " + solid + " (" + (100 * solid / Math.max(1, columns))
        + "%), top y " + (solid == 0 ? "-" : min + ".." + max) + ", biomes " + biomes);
  }

  /** debug census <x> <z> <radius> [biome]: counts the blocks of an area (every second column), without the plain rock. */
  private static void census(CommandSender sender, org.bukkit.World world, String[] args) {
    int cx;
    int cz;
    int radius;
    try {
      cx = Integer.parseInt(args[3]);
      cz = Integer.parseInt(args[4]);
      radius = Math.max(8, Math.min(160, Integer.parseInt(args[5])));
    } catch (RuntimeException e) {
      say(sender, "Use: debug census <x> <z> <radius> [biome]");
      return;
    }
    String onlyBiome = args.length > 6 ? args[6] : null;
    java.util.Map<String, Integer> counts = new java.util.HashMap<>();
    int columns = 0;
    for (int x = cx - radius; x <= cx + radius; x += 2) {
      for (int z = cz - radius; z <= cz + radius; z += 2) {
        if (onlyBiome != null && !world.getBlockAt(x, 120, z).getBiome().getKey().getKey().equals(onlyBiome)) {
          continue;
        }
        columns++;
        for (int y = 60; y <= 235; y++) {
          org.bukkit.Material m = world.getBlockAt(x, y, z).getType();
          if (m.isAir() || m == org.bukkit.Material.DEEPSLATE || m == org.bukkit.Material.TUFF) {
            continue;
          }
          counts.merge(m.name().toLowerCase(), 1, Integer::sum);
        }
      }
    }
    StringBuilder out = new StringBuilder("census of " + columns + " columns" + (onlyBiome == null ? "" : " in " + onlyBiome) + ":\n");
    counts.entrySet().stream().sorted((l, r) -> r.getValue() - l.getValue()).limit(60)
        .forEach(e -> out.append(e.getKey()).append('=').append(e.getValue()).append(' '));
    sender.sendMessage(out.toString());
  }

  /** debug slice <z> <x0> <x1>: a side view (x across, y up, one row per 4 blocks) of a strip of the world. */
  private static void slice(CommandSender sender, org.bukkit.World world, String[] args) {
    int z;
    int x0;
    int x1;
    try {
      z = Integer.parseInt(args[3]);
      x0 = Integer.parseInt(args[4]);
      x1 = Integer.parseInt(args[5]);
    } catch (RuntimeException e) {
      say(sender, "Use: debug slice <z> <x0> <x1>");
      return;
    }
    int step = Math.max(1, (x1 - x0) / 72);
    int total = 0;
    int filled = 0;
    StringBuilder out = new StringBuilder();
    for (int y = world.getMaxHeight() - 1; y >= world.getMinHeight(); y -= 8) {
      out.append(String.format("%3d|", y));
      for (int x = x0; x <= x1; x += step) {
        org.bukkit.Material m = world.getBlockAt(x, y, z).getType();
        total++;
        if (!m.isAir()) {
          filled++;
        }
        out.append(m.isAir() ? ' ' : m == org.bukkit.Material.TUFF ? 't' : m.isSolid() ? '#' : '~');
      }
      out.append('\n');
    }
    sender.sendMessage("slice at z=" + z + ", x " + x0 + ".." + x1 + " (1 column = " + step + " blocks), "
        + (100 * filled / Math.max(1, total)) + "% solid:\n" + out);
  }

  private static List<String> structureIds() {
    List<String> ids = new ArrayList<>();
    for (StructureType type : StructureType.values()) {
      ids.add(type.id());
    }
    return ids;
  }

  private static boolean say(CommandSender sender, String text) {
    sender.sendMessage(PREFIX + text);
    return true;
  }

  private static List<String> ids() {
    List<String> ids = new ArrayList<>();
    for (MoonfallModifier modifier : MoonfallModifier.values()) {
      if (modifier.implemented()) {
        ids.add(modifier.id());
      }
    }
    return ids;
  }

  /** Tab completion. */
  public static List<String> complete(CommandSender sender, String[] args) {
    List<String> options = new ArrayList<>();
    boolean admin = sender.hasPermission(ADMIN);
    if (args.length == 2) {
      options.addAll(List.of("leave", "status", "progress", "top"));
      if (admin) {
        options.addAll(List.of("enter", "modifier", "boss", "structure", "landing", "reload", "debug"));
      }
    } else if (admin && args.length == 3 && args[1].equalsIgnoreCase("modifier")) {
      options.addAll(List.of("set", "skip", "info"));
    } else if (admin && args.length == 3 && args[1].equalsIgnoreCase("boss")) {
      options.addAll(List.of("spawn", "cancel", "status"));
    } else if (admin && args.length == 3 && args[1].equalsIgnoreCase("landing")) {
      options.add("find");
    } else if (admin && args.length == 3 && (args[1].equalsIgnoreCase("structure")
        || args[1].equalsIgnoreCase("structures"))) {
      options.addAll(List.of("list", "place", "export"));
    } else if (admin && args.length == 3 && args[1].equalsIgnoreCase("debug")) {
      options.addAll(List.of("survey", "slice", "census", "landing"));
    } else if (admin && args.length == 4
        && (args[1].equalsIgnoreCase("structure") || args[1].equalsIgnoreCase("structures"))
        && (args[2].equalsIgnoreCase("place") || args[2].equalsIgnoreCase("export"))) {
      options.addAll(structureIds());
    } else if (admin && args.length == 4 && args[1].equalsIgnoreCase("modifier")
        && args[2].equalsIgnoreCase("set")) {
      options.addAll(ids());
    }
    String last = args[args.length - 1].toLowerCase(Locale.ROOT);
    options.removeIf(option -> !option.toLowerCase(Locale.ROOT).startsWith(last));
    return options;
  }
}

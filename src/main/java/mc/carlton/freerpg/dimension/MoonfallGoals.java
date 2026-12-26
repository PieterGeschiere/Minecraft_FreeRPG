package mc.carlton.freerpg.dimension;

import java.util.List;
import java.util.UUID;
import mc.carlton.freerpg.core.info.player.ChangeStats;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

/**
 * The goals of Moonfall: the first visit, the first Moonwarden and all biomes. Each pays once per
 * player. Also keeps which arenas a player has seen, for the resin compass.
 */
final class MoonfallGoals {

  /** Every biome of the datapack (a test checks this list against the dimension file). */
  static final List<String> BIOMES = List.of("moonfall:ashen_shelf", "moonfall:bonewash_dunes",
      "moonfall:chainfall_reach", "moonfall:cinder_rim", "moonfall:frostveil_heights",
      "moonfall:gloam_marsh", "moonfall:hushwood", "moonfall:moonwell_basin",
      "moonfall:pale_orchard", "moonfall:resin_deep", "moonfall:shattered_moon_plains",
      "moonfall:slowfall_drift", "moonfall:starshard_fields", "moonfall:sunken_vaults",
      "moonfall:veilglass_fen");

  private static final double ARENA_SEEN_DISTANCE = 32.0;

  enum Goal {
    FIRST_ENTRY("firstEntry", "moonfallGoalEntry", 100, 0),
    FIRST_KILL("firstKill", "moonfallGoalKill", 0, 1),
    ALL_BIOMES("allBiomes", "moonfallGoalBiomes", 1000, 2);

    final String id;
    final String textKey;
    final int defaultExp;
    final int defaultTokens;

    Goal(String id, String textKey, int defaultExp, int defaultTokens) {
      this.id = id;
      this.textKey = textKey;
      this.defaultExp = defaultExp;
      this.defaultTokens = defaultTokens;
    }
  }

  private MoonfallGoals() {
  }

  /** Marks a goal as reached and pays it, unless the player had it already. */
  static void reach(Player player, Goal goal) {
    if (!MoonfallConfig.goalsEnabled() || !MoonfallProgress.addGoal(player.getUniqueId(), goal.id)) {
      return;
    }
    MoonfallProgress.save(); // paid once, also after a crash
    int exp = MoonfallConfig.goalReward(goal.id, "exp", goal.defaultExp);
    int tokens = MoonfallConfig.goalReward(goal.id, "globalTokens", goal.defaultTokens);
    String detail = "";
    if (exp > 0) {
      player.giveExp(exp);
      detail += " &7+" + exp + " XP";
    }
    if (tokens > 0) {
      new ChangeStats(player).increaseTokens("global", "global", tokens);
      detail += " &7" + MoonfallText.text(player, "moonfallSpoilToken", "amount", tokens);
    }
    MoonfallText.raw(player, MoonfallText.text(player, "moonfallGoalReached", "goal",
        "@" + goal.textKey) + org.bukkit.ChatColor.translateAlternateColorCodes('&', detail));
    player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1.2f);
  }

  /** Every 2 seconds for each player inside: new biomes and arenas. */
  static void look(Player player) {
    if (!MoonfallConfig.goalsEnabled() || player.getGameMode() == GameMode.SPECTATOR
        || player.isDead()) {
      return;
    }
    UUID id = player.getUniqueId();
    Location at = player.getLocation();
    MoonfallStructures.arenaWithin(at.getBlockX(), at.getBlockZ(), ARENA_SEEN_DISTANCE)
        .ifPresent(arena -> MoonfallProgress.addArena(id, arena));
    String biome = at.getBlock().getBiome().getKey().toString();
    if (!BIOMES.contains(biome) || !MoonfallProgress.addBiome(id, biome)) {
      return;
    }
    int found = MoonfallProgress.biomes(id).size();
    MoonfallText.send(player, "moonfallBiomeFound", "biome", MoonfallText.biome(biome),
        "found", found, "total", BIOMES.size());
    if (found >= BIOMES.size()) {
      reach(player, Goal.ALL_BIOMES);
    }
  }

  /** /frpg moonfall progress */
  static void show(Player player) {
    UUID id = player.getUniqueId();
    java.util.Set<String> found = MoonfallProgress.biomes(id);
    MoonfallText.send(player, "moonfallProgress", "found", found.size(), "total", BIOMES.size(),
        "kills", MoonfallProgress.kills(id), "arenas", MoonfallProgress.arenas(id).size());
    List<String> missing = BIOMES.stream().filter(biome -> !found.contains(biome))
        .map(MoonfallText::biome).toList();
    if (!missing.isEmpty()) {
      MoonfallText.send(player, "moonfallMissing", "biomes", String.join(", ", missing));
    }
  }

  /** /frpg moonfall top */
  static void top(org.bukkit.command.CommandSender sender) {
    Player player = sender instanceof Player p ? p : null;
    List<MoonfallProgress.Rank> ranks = MoonfallProgress.top(10);
    sender.sendMessage(MoonfallText.text(player, "moonfallPrefix")
        + MoonfallText.text(player, ranks.isEmpty() ? "moonfallTopEmpty" : "moonfallTop"));
    int place = 1;
    for (MoonfallProgress.Rank rank : ranks) {
      sender.sendMessage(MoonfallText.text(player, "moonfallTopEntry", "place", place++,
          "name", rank.name(), "kills", rank.kills()));
    }
  }
}

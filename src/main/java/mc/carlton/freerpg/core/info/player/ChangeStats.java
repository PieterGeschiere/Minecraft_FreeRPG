package mc.carlton.freerpg.core.info.player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import mc.carlton.freerpg.FreeRPG;
import mc.carlton.freerpg.config.ConfigLoad;
import mc.carlton.freerpg.core.leaveAndJoin.LogoutProcedure;
import mc.carlton.freerpg.events.gui.MaxPassiveLevels;
import mc.carlton.freerpg.skills.SkillRegistry;
import mc.carlton.freerpg.skills.perksAndAbilities.Agility;
import mc.carlton.freerpg.skills.perksAndAbilities.Defense;
import mc.carlton.freerpg.skills.perksAndAbilities.Farming;
import mc.carlton.freerpg.skills.perksAndAbilities.Fishing;
import mc.carlton.freerpg.skills.perksAndAbilities.Global;
import mc.carlton.freerpg.utils.game.ActionBarMessages;
import mc.carlton.freerpg.utils.game.BossBarStorage;
import mc.carlton.freerpg.utils.game.LanguageSelector;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.GameMode;
import org.bukkit.Sound;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;

public class ChangeStats {

  /** The most tokens that can be used; tokens above it are converted. */
  private static final int MAX_SKILL_TOKENS = 23;
  private static final int MAX_PASSIVE_SKILL_TOKENS = 11;
  private static final int MAX_GLOBAL_TOKENS = 10;

  static Map<Player, Boolean> isPlayerFlashingText = new ConcurrentHashMap<>();
  static Map<Player, Integer> playerRemoveEXPBarTaskIdMap = new ConcurrentHashMap<>();
  ArrayList<Double> multipliers;
  ArrayList<Double> tokensInfo;
  ArrayList<Double> levelingInfo;
  Map<String, Integer> maxLevels;
  ActionBarMessages actionMessage;
  Map<String, Boolean> allowedSkillsMap = new HashMap<>();
  Map<String, Boolean> allowedSkillGainEXPMap = new HashMap<>();
  String beginnerLevelUpMessage;
  int maxLevelForBeginnerMessage;
  private Player p;
  private UUID uuid;
  private boolean isCommand;
  private boolean isSilent;
  private boolean isResync; //Exp the player already owns is being counted again

  public ChangeStats(Player p) {
    this.p = p;
    this.uuid = p.getUniqueId();
    ConfigLoad loadConfig = new ConfigLoad();
    maxLevels = loadConfig.getMaxLevels();
    multipliers = loadConfig.getMultipliers();
    tokensInfo = loadConfig.getTokensInfo();
    levelingInfo = loadConfig.getLevelingInfo();
    this.isCommand = false;
    this.isSilent = false;
    this.actionMessage = new ActionBarMessages(p);
    this.allowedSkillsMap = loadConfig.getAllowedSkillsMap();
    this.allowedSkillGainEXPMap = loadConfig.getAllowedSkillGainEXPMap();
    this.beginnerLevelUpMessage = loadConfig.getBeginnerLevelUpMessage();
    this.maxLevelForBeginnerMessage = loadConfig.getMaxLevelForBeginnerMessage();
  }

  public void set_isCommand(boolean isFromCommand) {
    this.isCommand = isFromCommand;
  }

  public void set_silent(boolean isSilentExectuion) {
    this.isSilent = isSilentExectuion;
  }

  public boolean checkPerms(String skillName) {
    boolean hasPerms = true;
    String perm = "freeRPG." + skillName + "EXP";
    if (!p.hasPermission(perm)) {
      hasPerms = false;
    }
    return hasPerms;
  }

  /** Adds exp without running over the largest number, which would make it negative. */
  static int addExp(int exp, int change) {
    return (int) Math.min((long) exp + change, Integer.MAX_VALUE);
  }

  public void changeEXP(String skillName, int expChange) {
    if (!isResync && !checkPerms(skillName)) {
      return;
    }
    if (p.getGameMode() == GameMode.CREATIVE && !isCommand) {
      return;
    }
    if (expChange <= 0) {
      return;
    }
    if (!skillName.equals("global")) {
      LanguageSelector lang = new LanguageSelector(p);
      String[] titles_0 = SkillRegistry.labelsWithGlobal().stream().map(lang::getString)
          .toArray(String[]::new);
      String[] labels_0 = SkillRegistry.labelArrayWithGlobal();
      List<String> labels_arr = Arrays.asList(labels_0);
      String skillTitle = titles_0[labels_arr.indexOf(skillName)];

      //Check if gaining skill EXP is disabled or the skill is disabled
      if (!isResync && (!allowedSkillGainEXPMap.get(skillName)
          || !allowedSkillsMap.get(skillName))) {
        return;
      }

      //Get stats
      PlayerStats pStatClass = new PlayerStats(p);
      Map<UUID, Map<String, ArrayList<Number>>> statAll = pStatClass.getData();
      Map<String, ArrayList<Number>> pStatAll = statAll.get(uuid);
      ArrayList<Number> pStats = pStatAll.get(skillName);
      ArrayList<Number> pGlobalStats = pStatAll.get("global");

      //Party members nearby get a share of the base exp (not shared again when it is a share)
      if (!isCommand) {
        mc.carlton.freerpg.party.PartyXpShare.onMainSkillExp(p, skillName, expChange);
        if (!mc.carlton.freerpg.party.XpShareGuard.isSharing()) {
          mc.carlton.freerpg.quests.Quests.onSkillExp(p, skillName, expChange);
        }
      }

      //Multipliers
      if (!isCommand) {
        expChange = (int) Math.ceil(
            expChange * getSkillMultiplier(skillName)); //multiplies exp by all mutlipliers
      }

      //Get Corresponding maxLevel
      int maxLevel = getMaxLevel(skillName);

      //TokensInfo
      double autoPassive = tokensInfo.get(0);
      double levelsPerPassive = tokensInfo.get(1);
      double levelsPerSkill = tokensInfo.get(2);
      double levelsPerGlobal = tokensInfo.get(3);

      // get old stats
      int exp = pStats.get(1).intValue();
      int oldLevel = pStats.get(0).intValue();
      int oldGlobalLevel = pGlobalStats.get(0).intValue();
      int tokens_S = (int) pStats.get(3);
      int tokens_P = (int) pStats.get(2);
      int tokens_G = (int) pGlobalStats.get(1);

      //If currently level is already maxed, do nothing
      if (oldLevel >= maxLevel) {
        ConfigLoad configLoad = new ConfigLoad();
        if (!configLoad.isEarnExperiencePastMaxLevel()) {
          return;
        }
      }

      // set new stats
      exp = addExp(exp, expChange);
      int totalEXP = addExp((int) pGlobalStats.get(29), expChange);
      int level = 0;
      int newTokens_S = 0;
      int newTokens_P = 0;
      int newTokens_G = 0;
      level = getLevelfromEXP(exp);

      //if new level is greater than the max level, set it to the max level
      boolean isMaxLevel = false;
      if (level >= maxLevel) {
        level = maxLevel;
        isMaxLevel = true;
      }

      //EXP bar
      setupBossBar(exp, oldLevel, level, skillTitle, skillName, expChange, isMaxLevel);

      int levelChange = level - oldLevel;
      int globalLevel = oldGlobalLevel + levelChange;
      if (levelChange > 0) {
        newTokens_S = LevelCurve.tokensGained(oldLevel, level, levelsPerSkill);
        newTokens_G = LevelCurve.tokensGained(oldGlobalLevel, globalLevel, levelsPerGlobal);

        int extraSkillTokens = -100;
        int extraGlobalTokens = -100;
        boolean gainedGlobalToken = false;
        int passiveBoost = 0;
        if (newTokens_S > 0) {
          extraSkillTokens = areSkillsMaxed(skillName, newTokens_S);
          if (extraSkillTokens >= 0) {
            newTokens_S -= extraSkillTokens;
          }
        }
        if (newTokens_G > 0) {
          gainedGlobalToken = true;
          extraGlobalTokens = areGlobalPerksMaxed(newTokens_G);
          if (extraGlobalTokens >= 0) {
            newTokens_G -= extraGlobalTokens;
            ConfigLoad loadConfig = new ConfigLoad();
            double multiplierIncrease = extraGlobalTokens * loadConfig.getTokensInfo().get(8);
            changeStat("global", 23, multiplierIncrease);
          }
        }
        if (!SkillRegistry.isPassive(skillName)) {
          newTokens_P = LevelCurve.tokensGained(oldLevel, level, levelsPerPassive);

          if (extraSkillTokens > 0) {
            ConfigLoad loadConfig = new ConfigLoad();
            newTokens_P += (int) (extraSkillTokens * loadConfig.getTokensInfo().get(7));
          }
        } else {
          if (extraSkillTokens > 0) {
            ConfigLoad loadConfig = new ConfigLoad();
            passiveBoost += (int) (extraSkillTokens * loadConfig.getTokensInfo().get(7));
          }
        }
        tokens_S += newTokens_S;
        tokens_P += newTokens_P;
        tokens_G += newTokens_G;
        String bars = "------------------------------------------------";
        String levelUpMessage = skillTitle + " " + lang.getString("level") + " " + level + "!";
        String sbSpace = "";
        int spaces = bars.length() - levelUpMessage.length();
        if (!(spaces % 2 == 0)) {
          bars += "-";
          spaces -= 1;
        }
        for (int i = 0; i < spaces / 2.0; i++) {
          sbSpace += " ";
        }
        if ((int) pGlobalStats.get(21) > 0 && !isSilent) { //Level Up Message Toggle Conditional
          if (gainedGlobalToken) {
            LevelCelebration.globalTokenCue(p);
            if (newTokens_G > 0 && extraGlobalTokens <= 0) {
              p.sendTitle(ChatColor.DARK_PURPLE + lang.getString("globalPassiveTitle0") + " " + "+"
                      + newTokens_G,
                  ChatColor.YELLOW + lang.getString("try0") + " /frpg skillTree global", 5, 40, 20);
            } else {
              ConfigLoad loadConfig = new ConfigLoad();
              double multiplierIncrease = extraGlobalTokens * loadConfig.getTokensInfo().get(8);
              String percentageIncreaseString = String.valueOf(multiplierIncrease * 100) + "%";
              p.sendTitle(ChatColor.DARK_PURPLE + lang.getString("expIncrease") + " +"
                      + percentageIncreaseString,
                  ChatColor.RED + lang.getString("globalPassiveTitle0") + " " + "+" + newTokens_G,
                  5, 40, 20);
            }
          }
          if (newTokens_S > 0 || oldLevel < 3) {
            LevelCelebration.tokenCue(p);
            p.sendMessage(bars);
            p.sendMessage(ChatColor.GREEN + ChatColor.BOLD.toString() + sbSpace + levelUpMessage);
            if (newTokens_P > 0) {
              p.sendMessage(ChatColor.LIGHT_PURPLE + "+" + newTokens_P + " " + lang.getString(
                  "diggingPassiveTitle0"));
            }
            if (newTokens_S > 0) {
              p.sendMessage(ChatColor.GOLD + "+" + newTokens_S + " " + lang.getString(
                  "diggingPassiveTitle2"));
            }
            if (newTokens_G > 0) {
              p.sendMessage(ChatColor.DARK_PURPLE + "+" + newTokens_G + " " + lang.getString(
                  "globalPassiveTitle0"));
            }
            if (oldLevel < maxLevelForBeginnerMessage) {
              p.sendMessage("");
              if (!beginnerLevelUpMessage.equalsIgnoreCase("")) {
                p.sendMessage(ChatColor.ITALIC + beginnerLevelUpMessage);
              } else {
                p.sendMessage(ChatColor.ITALIC + lang.getString("passiveImprove"));
                p.sendMessage(
                    ChatColor.ITALIC + lang.getString("try0") + " /frpg skillTree " + skillName);
              }
            }
            p.sendMessage(bars);
          } else {
            actionMessage.sendMessage(
                ChatColor.YELLOW + skillTitle + " " + lang.getString("increasedBy") + " "
                    + Integer.toString(levelChange) + ". (" + level + ")");
            LevelCelebration.blip(p);
          }
        }
        if (!isSilent) {
          boolean quiet = (int) pGlobalStats.get(21) <= 0;
          if (LevelCelebration.crossedMilestone(oldLevel, level)) {
            LevelCelebration.skillMilestone(p, skillTitle, level, quiet);
          }
          if (LevelCelebration.crossedMilestone(oldGlobalLevel, globalLevel)) {
            LevelCelebration.globalMilestone(p, globalLevel, quiet);
          }
        }
        pStats.set(0, level); //Level change
        pStats.set(2, tokens_P); //Passive token change
        pStats.set(3, tokens_S); //Skill token change
        int autoPassivesChange = 0;
        int oldLevel_auto_p = (int) Math.floor(oldLevel / autoPassive);
        int level_auto_p = (int) Math.floor(level / autoPassive);
        autoPassivesChange = level_auto_p - oldLevel_auto_p;
        pStats.set(4,
            (int) pStats.get(4) + autoPassivesChange + passiveBoost); //Duration (passive 1) Boost
        MaxPassiveLevels passiveMax = new MaxPassiveLevels();
        int passiveMax2 = passiveMax.findMaxLevel(skillName, 2);
        int passiveMax3 = passiveMax.findMaxLevel(skillName, 3);
        pStats.set(5, (int) Math.min((int) pStats.get(5) + autoPassivesChange + passiveBoost,
            passiveMax2)); //Passive 2 Boost
        pStats.set(6, (int) Math.min((int) pStats.get(6) + autoPassivesChange + passiveBoost,
            passiveMax3)); //Passive 3 Boost
        pGlobalStats.set(0, globalLevel); //Global level change
        pGlobalStats.set(1, tokens_G); //Global token change
      }

      pStats.set(1, exp); //Set skill exp
      pGlobalStats.set(29, totalEXP); //Set global exp

      // Sets stats
      pStatAll.put(skillName, pStats);
      pStatAll.put("global", pGlobalStats);
      statAll.put(uuid, pStatAll);
      pStatClass.setData(statAll);

      //Builder's Reach grows with the Building level, so refresh it the moment the level changes
      if (skillName.equals("building") && level != oldLevel) {
        mc.carlton.freerpg.events.building.BuildingListener.refreshReach(p);
      }

      //Update Player Leaderboard
      ConfigLoad configLoad = new ConfigLoad();
      if (configLoad.isLeaderboardDyanmicUpdate()) {
        Leaderboards leaderboards = new Leaderboards();
        leaderboards.updatePlayerStats(p, skillName, exp, level); //Updates skill
        leaderboards.updatePlayerStats(p, "global", globalLevel, totalEXP); //Updates Global
      }
    }
  }

    /* Currently Broken
    private int getPassiveTokenIncrease(int oldLevel, int newLevel){
        double levelsPerPassive = tokensInfo.get(1);
        int oldLevel_p = (int)Math.floor(oldLevel/levelsPerPassive);
        int level_p = (int) Math.floor(newLevel/levelsPerPassive);
        int newTokens_P = level_p-oldLevel_p;
        return newTokens_P;
    }

     */

  private int getAutoPassiveChange(int oldLevel, int newLevel) {
    return LevelCurve.tokensGained(oldLevel, newLevel, tokensInfo.get(0));

  }

    /* CURRENTLY BROKEN
    private int getSkillTokenIncrease(int oldLevel, int newLevel) {
        double levelsPerSkill = tokensInfo.get(2);
        int oldLevel_s = (int)Math.floor(oldLevel/levelsPerSkill);
        int level_s = (int) Math.floor(newLevel/levelsPerSkill);
        int newTokens_S = level_s-oldLevel_s;
        return newTokens_S;
    }

     */

  private int getGlobalTokenIncrease(int oldLevel, int newLevel) {
    double levelsPerGlobal = tokensInfo.get(3);
    int oldLevel_g = (int) Math.floor(oldLevel / levelsPerGlobal);
    int level_g = (int) Math.floor(newLevel / levelsPerGlobal);
    int newTokens_G = level_g - oldLevel_g;
    if (newTokens_G > 0) {
      int extraGlobalTokens = areGlobalPerksMaxed(newTokens_G);
      if (extraGlobalTokens >= 0) {
        newTokens_G = newTokens_G - extraGlobalTokens;
      }
    }
    return newTokens_G;
  }

  public double getSkillMultiplier(String skillName) {
    PlayerStats pStatClass = new PlayerStats(p);
    ArrayList<Number> pGlobalStats = pStatClass.getPlayerData().get("global");
    Global globalClass = new Global(p);
    String[] labels_0 = SkillRegistry.labelArrayWithGlobal();
    List<String> labels_arr = Arrays.asList(labels_0);
    return (pGlobalStats.get(23).doubleValue() * multipliers.get(0)) * (multipliers.get(
        labels_arr.indexOf(skillName) + 1)) * (globalClass.expBoost(skillName))
        * mc.carlton.freerpg.party.PartyBuffs.xpMultiplier(p)
        * mc.carlton.freerpg.worldevents.WorldEvents.xpMultiplier(p, skillName);
  }

  public void checkPlayerLevelEXPCurveConsistency() {
    String[] labels_0 = SkillRegistry.labelArray();
    set_silent(true);
    set_isCommand(true);
    PlayerStats pStatClass = new PlayerStats(p);
    Map<UUID, Map<String, ArrayList<Number>>> allStats = pStatClass.getData();
    Map<String, ArrayList<Number>> pStats = allStats.get(p.getUniqueId());
    Map<String, Integer> expTotalMap = new HashMap<>();
    boolean statsNeedToBeChanged = false;
    for (String label : labels_0) {
      int maxLevel = getMaxLevel(label);
      ArrayList<Number> pStat = pStats.get(label);
      int exp = (int) pStat.get(1);
      expTotalMap.put(label, exp);
      int level = (int) pStat.get(0);
      int expectedLevel = getLevelfromEXP(exp);
      if (level != expectedLevel && level < maxLevel) {
        statsNeedToBeChanged = true;
      }
    }
    if (statsNeedToBeChanged) {
      String[] labels_1 = SkillRegistry.labelArray();
      //Counting again only finds the tokens that come from levels, so remember the others
      Map<String, int[]> extraTokens = new HashMap<>();
      for (String label : labels_1) {
        extraTokens.put(label, extraSkillTokens(label, pStats.get(label)));
      }
      ArrayList<Number> global = pStats.get("global");
      double levelsPerGlobal = tokensInfo.get(3);
      int oldEarned = LevelCurve.tokensGained(0, global.get(0).intValue(), levelsPerGlobal);
      int extraGlobal = TokenCarryOver.extra(sum(global, 1, 11), oldEarned, MAX_GLOBAL_TOKENS);
      double oldMultiplier = global.get(23).doubleValue();

      resetStat("global");
      for (String label : labels_1) {
        resetStat(label); //Reset all stats
      }
      for (String label : labels_1) { //Might cause global token errors if done in the same loop
        isResync = true; //Also for skills the player may not gain exp in right now
        changeEXP(label, expTotalMap.get(label)); //Increase experience for all stats
        isResync = false;
        restoreExtraTokens(label, extraTokens.get(label));
      }
      //The levels of the weapon skills count for global tokens too
      int newEarned = LevelCurve.tokensGained(0, setTotalLevel(), levelsPerGlobal);
      setStat("global", 1,
          TokenCarryOver.held(newEarned, extraGlobal, MAX_GLOBAL_TOKENS));
      setStat("global", 23, TokenCarryOver.multiplier(oldMultiplier,
          TokenCarryOver.overflow(oldEarned, extraGlobal, MAX_GLOBAL_TOKENS),
          TokenCarryOver.overflow(newEarned, extraGlobal, MAX_GLOBAL_TOKENS), tokensInfo.get(8)));
      mc.carlton.freerpg.weaponskills.WeaponSkillManager.refreshPerkBonuses(p);
      LanguageSelector lang = new LanguageSelector(p);
      p.sendMessage(ChatColor.RED + lang.getString("statsUpdated"));
    }
  }

  private static int sum(ArrayList<Number> stats, int from, int to) {
    int total = 0;
    for (int i = from; i <= to; i++) {
      total += stats.get(i).intValue();
    }
    return total;
  }

  private static int skillTokenCap(String skillName) {
    return SkillRegistry.isPassive(skillName) ? MAX_PASSIVE_SKILL_TOKENS : MAX_SKILL_TOKENS;
  }

  /** {skill tokens, passive tokens} the player has in this skill besides those from its levels. */
  private int[] extraSkillTokens(String skillName, ArrayList<Number> stats) {
    int level = stats.get(0).intValue();
    int cap = skillTokenCap(skillName);
    int earned = LevelCurve.tokensGained(0, level, tokensInfo.get(2));
    int extraSkill = TokenCarryOver.extra(stats.get(3).intValue() + sum(stats, 7, 13), earned,
        cap);
    int converted = (int) (TokenCarryOver.overflow(earned, 0, cap) * tokensInfo.get(7));
    int automatic = getAutoPassiveChange(0, level);
    int extraPassive;
    if (SkillRegistry.isPassive(skillName)) { //Converted tokens went straight into the passive
      extraPassive = stats.get(4).intValue() - automatic - converted;
    } else {
      int held = stats.get(2).intValue();
      for (int i = 4; i <= 6; i++) {
        held += Math.max(0, stats.get(i).intValue() - automatic);
      }
      extraPassive = held - LevelCurve.tokensGained(0, level, tokensInfo.get(1)) - converted;
    }
    return new int[]{extraSkill, Math.max(0, extraPassive)};
  }

  private void restoreExtraTokens(String skillName, int[] extra) {
    if (extra[0] > 0) {
      increaseTokens(skillName, "skill", extra[0]);
    }
    if (extra[1] > 0) {
      changeStat(skillName, SkillRegistry.isPassive(skillName) ? 4 : 2, extra[1]);
    }
  }

  public void resetStat(String skillName) {
    PlayerStats pStatClass = new PlayerStats(p);
    Map<UUID, Map<String, ArrayList<Number>>> allStats = pStatClass.getData();
    Map<String, ArrayList<Number>> pStats = allStats.get(p.getUniqueId());
    ArrayList<Number> pStat = pStats.get(skillName);
    int maxIndex = 13;
    if (skillName.equalsIgnoreCase("global")) {
      maxIndex = 11;
    }
    for (int i = 0; i <= maxIndex; i++) {
      pStat.set(i, 0);
    }
    pStats.put(skillName, pStat);
    allStats.put(p.getUniqueId(), pStats);
    pStatClass.setData(allStats);
    setTotalLevel();
    setTotalExperience();
    if (!skillName.equalsIgnoreCase("global")) {
      //Currently disabled to prevent accidental infinite skill token gain
      //reevaluatedGlobalTree();
    }
  }

  public void reevaluatedGlobalTree() {
    resetStat("global");
    setTotalLevel();
    ArrayList<Number> globalStats = getPlayerSkillStats("global");
    int globalTokens = getGlobalTokenIncrease(0, (int) globalStats.get(0));
    setStat("global", 1, globalTokens);
  }

  public void refundSkillTree(String skillName) {
    endSkillTasks(skillName); //Ends tasks like "Fish Person" and other repeating tasks
    resetSkillTokens(skillName); //Refund skill tokens
    resetPassiveTokens(skillName); //Refund passive tokens
  }

  private void resetSkillTokens(String skillName) {
    ArrayList<Number> pStats = getPlayerSkillStats(skillName);
    //Find Skill Tokens, Refund skill tokens, set skills to 0
    if (!skillName.equalsIgnoreCase("global")) {
      int totalSkillTokens = ((int) pStats.get(3) + (int) pStats.get(7) + (int) pStats.get(8)
          + (int) pStats.get(9) + (int) pStats.get(10) + (int) pStats.get(11) + (int) pStats.get(12)
          + (int) pStats.get(13));
      setStat(skillName, 3, totalSkillTokens);
      setStat(skillName, 7, 0);
      setStat(skillName, 8, 0);
      setStat(skillName, 9, 0);
      setStat(skillName, 10, 0);
      setStat(skillName, 11, 0);
      setStat(skillName, 12, 0);
      setStat(skillName, 13, 0);
    } else {
      int totalGlobalTokens = ((int) pStats.get(1) + (int) pStats.get(2) + (int) pStats.get(3)
          + (int) pStats.get(4)
          + (int) pStats.get(5) + (int) pStats.get(6) + (int) pStats.get(7) + (int) pStats.get(8)
          + (int) pStats.get(9) + (int) pStats.get(10) + (int) pStats.get(11));
      setStat(skillName, 1, totalGlobalTokens);
      setStat(skillName, 2, 0);
      setStat(skillName, 3, 0);
      setStat(skillName, 4, 0);
      setStat(skillName, 5, 0);
      setStat(skillName, 6, 0);
      setStat(skillName, 7, 0);
      setStat(skillName, 8, 0);
      setStat(skillName, 9, 0);
      setStat(skillName, 10, 0);
      setStat(skillName, 11, 0);
    }
  }

  private void resetPassiveTokens(String skillName) {
    String[] mainSkills_0 = SkillRegistry.mainLabels().toArray(new String[0]);
    List<String> mainSkills = Arrays.asList(mainSkills_0);
    ArrayList<Number> pStats = getPlayerSkillStats(skillName);
    if (mainSkills.contains(skillName)) {
      int level = (int) pStats.get(0);
      int automaticPassiveTokens = getAutoPassiveChange(0, level);

      // Set new passive tokens to spend
      // passive tokens to spend = Total current tokens + investments into 3 passive skills - automatic tokens gained in 3 passive skills
      int totalPassiveTokens = (int) pStats.get(2) + //Current passive tokens
          Math.max((int) pStats.get(4) - automaticPassiveTokens, 0) +
          //Tokens invested into passive 1
          Math.max((int) pStats.get(5) - automaticPassiveTokens, 0) +
          //Tokens invested into passive 2
          Math.max((int) pStats.get(6) - automaticPassiveTokens,
              0); //Tokens invested into passive 3
      setStat(skillName, 2, totalPassiveTokens);

      //Get maximum passive skill levels
      MaxPassiveLevels maxPassiveLevels = new MaxPassiveLevels();

      //Set passive skills to what they would have been if no skill points were invested
      setStat(skillName, 4,
          Math.min(automaticPassiveTokens, maxPassiveLevels.findMaxLevel(skillName, 1)));
      setStat(skillName, 5,
          Math.min(automaticPassiveTokens, maxPassiveLevels.findMaxLevel(skillName, 2)));
      setStat(skillName, 6,
          Math.min(automaticPassiveTokens, maxPassiveLevels.findMaxLevel(skillName, 3)));
    }
  }

  private void endSkillTasks(String skillName) {
    ArrayList<Number> pStats = getPlayerSkillStats(skillName);

    //We use some methods from logoutProcedure
    LogoutProcedure logoutProcedure = new LogoutProcedure(p);
    if (skillName.equalsIgnoreCase("swordsmanship")) {
      logoutProcedure.preventLogoutTheftSwordsmanship(false);
    } else if (skillName.equalsIgnoreCase("defense")) {
      logoutProcedure.preventLogoutTheftDefense(false);
    } else if (skillName.equalsIgnoreCase("mining")) {
      logoutProcedure.preventLogoutTheftMining(false);
    } else if (skillName.equalsIgnoreCase("digging")) {
      logoutProcedure.preventLogoutTheftDigging(false);
    }

    //Ends all tasks that track players' buffs gained from some skills
    if (skillName.equals("farming") && (int) pStats.get(13) > 0) {
      Farming farmingClass = new Farming(p);
      farmingClass.oneWithNatureEnd();
    } else if (skillName.equals("fishing") && (int) pStats.get(13) > 0) {
      Fishing fishingClass = new Fishing(p);
      fishingClass.fishPersonEnd();
    } else if (skillName.equals("agility") && (int) pStats.get(13) > 0) {
      Agility agilityClass = new Agility(p);
      agilityClass.gracefulFeetEnd();
    } else if (skillName.equals("defense") && (int) pStats.get(13) > 0) {
      Defense defenseClass = new Defense(p);
      defenseClass.toggleHearty(0, (int) getPlayerSkillStats("global").get(30));
    }
  }

  private ArrayList<Number> getPlayerSkillStats(String skillName) {
    PlayerStats pStatClass = new PlayerStats(p);
    Map<UUID, Map<String, ArrayList<Number>>> statAll = pStatClass.getData();
    Map<String, ArrayList<Number>> pStatAll = statAll.get(uuid);
    ArrayList<Number> pStats = pStatAll.get(skillName);
    return pStats;
  }

  public int areSkillsMaxed(String skillName, int skillTokensGained) {
    int maxSkillTokens = skillTokenCap(skillName);
    int currentSkillTotal = 0;

    PlayerStats pStatClass = new PlayerStats(p);
    Map<UUID, Map<String, ArrayList<Number>>> statAll = pStatClass.getData();
    Map<String, ArrayList<Number>> pStatAll = statAll.get(uuid);
    ArrayList<Number> pStats = pStatAll.get(skillName);
    currentSkillTotal =
        (int) pStats.get(3) + (int) pStats.get(7) + (int) pStats.get(8) + (int) pStats.get(9)
            + (int) pStats.get(10) + (int) pStats.get(11) + (int) pStats.get(12) + (int) pStats.get(
            13);
    currentSkillTotal += skillTokensGained;
    return currentSkillTotal - maxSkillTokens;
  }

  public int areGlobalPerksMaxed(int globalTokensGained) {
    int maxGlobalTotal = MAX_GLOBAL_TOKENS;
    PlayerStats pStatClass = new PlayerStats(p);
    Map<UUID, Map<String, ArrayList<Number>>> statAll = pStatClass.getData();
    Map<String, ArrayList<Number>> pStatAll = statAll.get(uuid);
    ArrayList<Number> pStats = pStatAll.get("global");
    int currentGlobalTotal =
        globalTokensGained + (int) pStats.get(1) + (int) pStats.get(2) + (int) pStats.get(3)
            + (int) pStats.get(4) + (int) pStats.get(5) + (int) pStats.get(6) + (int) pStats.get(7)
            + (int) pStats.get(8) + (int) pStats.get(9) + (int) pStats.get(10) + (int) pStats.get(
            11);
    return currentGlobalTotal - maxGlobalTotal;
  }

  public int getMaxLevel(String skillName) {
    int maxLevel = (int) maxLevels.get(skillName);
    if (maxLevel == -1) {
      maxLevel = maxLevels.get("global");
      if (maxLevel == -1) {
        maxLevel = Integer.MAX_VALUE;
      }
    }
    return maxLevel;
  }

  private LevelCurve levelCurve() {
    return new LevelCurve(levelingInfo.get(1),
        (int) Math.round(levelingInfo.get(2)),
        (int) Math.round(levelingInfo.get(3)),
        (int) Math.round(levelingInfo.get(4)),
        (int) Math.round(levelingInfo.get(5)));
  }

  public int getEXPfromLevel(int level) {
    return levelCurve().expFromLevel(level);
  }

  public int getLevelfromEXP(int exp) {
    return levelCurve().levelFromExp(exp);
  }

  public void increaseTokens(String skillName, String type, int amount) {
    //Get stats
    PlayerStats pStatClass = new PlayerStats(p);
    Map<UUID, Map<String, ArrayList<Number>>> statAll = pStatClass.getData();
    Map<String, ArrayList<Number>> pStatAll = statAll.get(uuid);
    ArrayList<Number> pStats = pStatAll.get(skillName);
    ArrayList<Number> pGlobalStats = pStatAll.get("global");
    switch (type) {
      case "global":
        int tokens_G = (int) pGlobalStats.get(1);
        int extraGlobalTokens = areGlobalPerksMaxed(amount);
        if (extraGlobalTokens > 0) {
          amount -= extraGlobalTokens;
          ConfigLoad loadConfig = new ConfigLoad();
          double multiplierIncrease = extraGlobalTokens * loadConfig.getTokensInfo().get(8);
          changeStat("global", 23, multiplierIncrease);
        }
        pGlobalStats.set(1, tokens_G + amount);
        break;
      case "passive":
        int tokens_P = (int) pStats.get(2);
        pStats.set(2, tokens_P + amount);
        break;
      case "skill":
        int tokens_S = (int) pStats.get(3);
        int extraSkillTokens = areSkillsMaxed(skillName, amount);
        if (extraSkillTokens > 0) {
          amount -= extraSkillTokens;
          if (!SkillRegistry.isPassive(skillName)) {
            int newTokens_P = 0;
            if (extraSkillTokens > 0) {
              ConfigLoad loadConfig = new ConfigLoad();
              newTokens_P += (int) (extraSkillTokens * loadConfig.getTokensInfo().get(7));
            }
            pStats.set(2, (int) pStats.get(2) + newTokens_P);
          } else {
            int passiveBoost = 0;
            if (extraSkillTokens > 0) {
              ConfigLoad loadConfig = new ConfigLoad();
              passiveBoost += (int) (extraSkillTokens * loadConfig.getTokensInfo().get(7));
            }
            pStats.set(4, (int) pStats.get(4) + passiveBoost);
          }
        }
        pStats.set(3, tokens_S + amount);
        break;
      default:
        break;
    }

    // Sets stats
    pStatAll.put(skillName, pStats);
    pStatAll.put("global", pGlobalStats);
    statAll.put(uuid, pStatAll);
    pStatClass.setData(statAll);
  }

  public void changeStat(String skillName, int statIndex, Number valueChange) {
    //Get stats
    PlayerStats pStatClass = new PlayerStats(p);
    Map<UUID, Map<String, ArrayList<Number>>> statAll = pStatClass.getData();
    Map<String, ArrayList<Number>> pStatAll = statAll.get(uuid);
    ArrayList<Number> pStats = pStatAll.get(skillName);

    //change stat
    if (skillName.equalsIgnoreCase("global") && statIndex == 23) {
      double originalValue = pStats.get(statIndex).doubleValue();
      double valueChangeDouble = valueChange.doubleValue();
      pStats.set(statIndex, Math.round((originalValue + valueChangeDouble) * 100000.0) / 100000.0);
    } else {
      int originalValue = (int) pStats.get(statIndex);
      int valueChangeInt = (int) valueChange;
      pStats.set(statIndex, originalValue + valueChangeInt);
    }

    // Sets stats
    pStatAll.put(skillName, pStats);
    statAll.put(uuid, pStatAll);
    pStatClass.setData(statAll);
  }

  public void setStat(String skillName, int statIndex, Number newValue) {
    //Get stats
    PlayerStats pStatClass = new PlayerStats(p);
    Map<UUID, Map<String, ArrayList<Number>>> statAll = pStatClass.getData();
    Map<String, ArrayList<Number>> pStatAll = statAll.get(uuid);
    ArrayList<Number> pStats = pStatAll.get(skillName);

    //change stat
    if (skillName.equalsIgnoreCase("global") && statIndex == 23) {
      double newValueDouble = newValue.doubleValue();
      pStats.set(statIndex, newValueDouble);
    } else {
      int newValueInt = (int) newValue;
      pStats.set(statIndex, newValueInt);
    }

    // Sets stats
    pStatAll.put(skillName, pStats);
    statAll.put(uuid, pStatAll);
    pStatClass.setData(statAll);
  }

  public int setTotalLevel() {
    int totalLevel = 0;
    String[] labels_0 = SkillRegistry.labelArray();
    //Get stats
    PlayerStats pStatClass = new PlayerStats(p);
    Map<UUID, Map<String, ArrayList<Number>>> statAll = pStatClass.getData();
    Map<String, ArrayList<Number>> pStatAll = statAll.get(uuid);
    ArrayList<Number> pStats = pStatAll.get("global");

    //Calculate total Level
    for (String skillName : labels_0) {
      totalLevel += (int) pStatAll.get(skillName).get(0);
    }

    totalLevel += mc.carlton.freerpg.weaponskills.WeaponSkillManager.getTotalLevel(p);

    //set total Level
    pStats.set(0, totalLevel);
    pStatAll.put("global", pStats);
    statAll.put(uuid, pStatAll);
    pStatClass.setData(statAll);

    return totalLevel;
  }

  public int setTotalExperience() {
    int totalExperience = 0;
    String[] labels_0 = SkillRegistry.labelArray();
    //Get stats
    PlayerStats pStatClass = new PlayerStats(p);
    Map<UUID, Map<String, ArrayList<Number>>> statAll = pStatClass.getData();
    Map<String, ArrayList<Number>> pStatAll = statAll.get(uuid);
    ArrayList<Number> pStats = pStatAll.get("global");

    //Calculate total Level
    for (String skillName : labels_0) {
      totalExperience = addExp(totalExperience, (int) pStatAll.get(skillName).get(1));
    }

    totalExperience = addExp(totalExperience,
        mc.carlton.freerpg.weaponskills.WeaponSkillManager.getTotalExperience(p));

    //set total Level
    pStats.set(29, totalExperience);
    pStatAll.put("global", pStats);
    statAll.put(uuid, pStatAll);
    pStatClass.setData(statAll);

    return totalExperience;
  }

  public void setupBossBar(int exp, int oldLevel, int newLevel, String skillTitle, String skillName,
      int expChange, boolean isMaxed) {
    PlayerStats pStatClass = new PlayerStats(p);
    Map<String, ArrayList<Number>> pStat = pStatClass.getPlayerData();
    if ((int) pStat.get("global").get(25) < 1 || !pStatClass.isPlayerSkillExpBarOn(skillName)) {
      return;
    }
    if (isPlayerFlashingText.containsKey(p)) {
      if (isPlayerFlashingText.get(p)) {
        return;
      }
    }
    LanguageSelector lang = new LanguageSelector(p);
    if (newLevel > oldLevel) {
      BossBarStorage bossBarStorage = new BossBarStorage();
      BossBar expBar = bossBarStorage.getPlayerExpBar(p);
      expBar.setProgress(1.0);
      String message =
          skillTitle.toUpperCase() + " " + lang.getString("level").toUpperCase() + " " + newLevel
              + "!";
      expBar.setVisible(true);
      flashEXPBarText(message, ChatColor.GOLD, ChatColor.DARK_PURPLE, expBar);
      removeEXPBar(expBar);
    } else {
      if (isMaxed) {
        oldLevel = getLevelfromEXP(exp);
      }
      int lastLevelEXP = getEXPfromLevel(oldLevel);
      int nextLevelEXP = getEXPfromLevel(oldLevel + 1);
      double progressEXP = Math.max(exp - lastLevelEXP, 0);
      double neededEXP = nextLevelEXP - lastLevelEXP;
      double percentProgress = Math.min(progressEXP / neededEXP, 1.0);
      BossBarStorage bossBarStorage = new BossBarStorage();
      BossBar expBar = bossBarStorage.getPlayerExpBar(p);
      expBar.setProgress(percentProgress);
      if (!isMaxed) {
        expBar.setColor(BarColor.GREEN);
        expBar.setTitle(
            ChatColor.GRAY + skillTitle + ChatColor.GOLD + " " + lang.getString("lvl") + " "
                + newLevel +
                ChatColor.YELLOW + " (+" + expChange + " " + lang.getString("exp") + ")");
      } else {
        expBar.setColor(BarColor.BLUE);
        expBar.setTitle(
            ChatColor.LIGHT_PURPLE + "(" + lang.getString("virtual") + ") " + ChatColor.GRAY
                + skillTitle + ChatColor.GOLD + " " + lang.getString("lvl") + " " + oldLevel +
                ChatColor.YELLOW + " (+" + expChange + " " + lang.getString("exp") + ")");
      }
      expBar.setVisible(true);
      removeEXPBar(expBar);
    }

  }

  public void flashEXPBarText(String message, ChatColor color1, ChatColor color2, BossBar expBar) {
    Plugin plugin = FreeRPG.getPlugin(FreeRPG.class);
    expBar.setProgress(1.0);
    isPlayerFlashingText.put(p, true);
    //Sets up 6 flashes
    for (int i = 0; i <= 5; i++) {
      int finalI = i;
      new BukkitRunnable() {
        @Override
        public void run() {
          if (p.isOnline()) {
            if (finalI % 2 == 0) {
              expBar.setTitle(color1 + message);
            } else {
              expBar.setTitle(color2 + message);
            }
          }
          if (finalI == 5) {
            isPlayerFlashingText.remove(p);
          }
        }
      }.runTaskLater(plugin, 10 * i);
    }
  }

  public void removeEXPBar(BossBar expBar) {
    Plugin plugin = FreeRPG.getPlugin(FreeRPG.class);
    if (playerRemoveEXPBarTaskIdMap.containsKey(p)) {
      Bukkit.getScheduler().cancelTask(playerRemoveEXPBarTaskIdMap.get(p));
    }
    int taskId = new BukkitRunnable() {
      @Override
      public void run() {
        expBar.setVisible(false);
        if (playerRemoveEXPBarTaskIdMap.containsKey(p)) {
          playerRemoveEXPBarTaskIdMap.remove(p);
        }
      }
    }.runTaskLater(plugin, 60).getTaskId();
    playerRemoveEXPBarTaskIdMap.put(p, taskId);
  }

}

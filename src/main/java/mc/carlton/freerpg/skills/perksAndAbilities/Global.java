package mc.carlton.freerpg.skills.perksAndAbilities;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import mc.carlton.freerpg.FreeRPG;
import mc.carlton.freerpg.config.ConfigLoad;
import mc.carlton.freerpg.core.info.player.PlayerStats;
import mc.carlton.freerpg.core.serverFileManagement.SavedDropsStore;
import mc.carlton.freerpg.skills.SkillRegistry;
import mc.carlton.freerpg.utils.game.PerkEffects;
import mc.carlton.freerpg.utils.globalVariables.EntityGroups;
import mc.carlton.freerpg.utils.globalVariables.ItemGroups;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

public class Global extends Skill {

  private static SavedDropsStore savedDropsStore;

  private static synchronized SavedDropsStore savedDrops() {
    if (savedDropsStore == null) {
      savedDropsStore = new SavedDropsStore(new File(
          new File(FreeRPG.getPlugin(FreeRPG.class).getDataFolder(), "ServerData"),
          "resurrectionItems.yml"));
    }
    return savedDropsStore;
  }

  Random rand = new Random(); //Random class Import

  private boolean runMethods;


  public Global(Player p) {
    super(p);
    ConfigLoad configLoad = new ConfigLoad();
    this.runMethods = configLoad.getAllowedSkillsMap().get("global");
  }

  public double expBoost(String skillName) {
    if (!runMethods) {
      return 1.0;
    }
    double boost = 1.0;
    Map<String, ArrayList<Number>> pStat = pStatClass.getPlayerData();
    String[] gatherer0 = SkillRegistry.gathererLabels().toArray(new String[0]);
    String[] scholar0 = SkillRegistry.passiveLabels().toArray(new String[0]);
    String[] fighter0 = SkillRegistry.fighterLabels().toArray(new String[0]);
    List<String> gatherer = Arrays.asList(gatherer0);
    List<String> scholar = Arrays.asList(scholar0);
    List<String> fighter = Arrays.asList(fighter0);
    if (gatherer.contains(skillName) && (int) pStat.get("global").get(2) > 0) {
      boost = 1.2;
    } else if (scholar.contains(skillName) && (int) pStat.get("global").get(3) > 0) {
      boost = 1.2;
    } else if (fighter.contains(skillName) && (int) pStat.get("global").get(4) > 0) {
      boost = 1.2;
    }

    return boost;
  }

  public void skillTokenBoost(int type) {
    if (!runMethods) {
      return;
    }
    String[] gatherer0 = SkillRegistry.gathererLabels().toArray(new String[0]);
    String[] scholar0 = SkillRegistry.passiveLabels().toArray(new String[0]);
    String[] fighter0 = SkillRegistry.fighterLabels().toArray(new String[0]);
    List<String> gatherer = Arrays.asList(gatherer0);
    List<String> scholar = Arrays.asList(scholar0);
    List<String> fighter = Arrays.asList(fighter0);
    switch (type) {
      case 5:
        for (String skillName : gatherer) {
          increaseStats.increaseTokens(skillName, "skill", 1);
        }
        break;
      case 6:
        for (String skillName : scholar) {
          increaseStats.increaseTokens(skillName, "skill", 1);
        }
        break;
      case 7:
        for (String skillName : fighter) {
          increaseStats.increaseTokens(skillName, "skill", 1);
        }
        break;
      default:
        break;
    }
  }

  public void passiveTokenBoost() { //Old skill_3b perk
    String[] abilities0 = SkillRegistry.mainLabels().toArray(new String[0]);
    String[] nonAbilities0 = SkillRegistry.passiveLabels().toArray(new String[0]);
    List<String> abilities = Arrays.asList(abilities0);
    List<String> nonAbilities = Arrays.asList(nonAbilities0);
    for (String skillName : abilities) {
      increaseStats.increaseTokens(skillName, "passive", 50);
    }
    for (String skillName : nonAbilities) {
      increaseStats.changeStat(skillName, 4, 50);
    }
  }

  public void gainSoul(Entity entity) {
    if (!runMethods) {
      return;
    }
    if (!p.hasPermission("freeRPG.getSouls")) {
      return;
    }
    EntityGroups entityGroups = new EntityGroups();
    List<EntityType> hostileMobs = entityGroups.getHostileMobs();
    EntityType entityType = entity.getType();
    if (hostileMobs.contains(entityType)) {
      int amountGained = 1;
      switch (entityType) {
        case WITHER:
          amountGained = 100;
          break;
        case ENDER_DRAGON:
          amountGained = 200;
          break;
        default:
          break;
      }
      amountGained = Math.max(1, (int) Math.round(
          amountGained * mc.carlton.freerpg.worldevents.WorldEvents.soulMultiplier(p)));
      UUID uuid = p.getUniqueId();
      PlayerStats pStatClass = new PlayerStats(p);
      Map<UUID, Map<String, ArrayList<Number>>> statAll = pStatClass.getData();
      Map<String, ArrayList<Number>> pStatAll = statAll.get(uuid);
      int soulHarvestLevel = (int) pStatAll.get("global").get(9);
      if (soulHarvestLevel > 0) {
        int souls = (int) pStatAll.get("global").get(20);
        pStatAll.get("global").set(20, souls + amountGained);
        statAll.put(uuid, pStatAll);
        pStatClass.setData(statAll);
        PerkEffects.soulGained(p, entity, amountGained);
      }
    }
  }

  public void loseSouls(int amountLost) {
    if (!runMethods) {
      return;
    }
    UUID uuid = p.getUniqueId();
    PlayerStats pStatClass = new PlayerStats(p);
    Map<UUID, Map<String, ArrayList<Number>>> statAll = pStatClass.getData();
    Map<String, ArrayList<Number>> pStatAll = statAll.get(uuid);
    int souls = (int) pStatAll.get("global").get(20);
    pStatAll.get("global").set(20, souls - amountLost);
    statAll.put(uuid, pStatAll);
    pStatClass.setData(statAll);
    if (amountLost > 0 && p.isOnline()) {
      PerkEffects.soulsLost(p);
    }
  }

  /** Gives souls. Unlike {@link #gainSoul}, this needs neither the Soul Harvest perk nor a kill. */
  public void addSouls(int amount) {
    if (!runMethods || amount <= 0) {
      return;
    }
    UUID uuid = p.getUniqueId();
    PlayerStats pStatClass = new PlayerStats(p);
    Map<UUID, Map<String, ArrayList<Number>>> statAll = pStatClass.getData();
    Map<String, ArrayList<Number>> pStatAll = statAll.get(uuid);
    int souls = (int) pStatAll.get("global").get(20);
    pStatAll.get("global").set(20, souls + amount);
    statAll.put(uuid, pStatAll);
    pStatClass.setData(statAll);
  }

  public void betterResurrectionDeath(List<ItemStack> drops) {
    if (!runMethods) {
      return;
    }
    Map<String, ArrayList<Number>> pStat = pStatClass.getPlayerData();
    if ((int) pStat.get("global").get(8) > 0) {
      ArrayList<ItemStack> savedDrops = new ArrayList<>();
      ItemGroups itemGroups = new ItemGroups();
      List<Material> valuableItems = itemGroups.getValuableItems();
      for (ItemStack drop : drops) {
        if (drop.getEnchantments().size() != 0 || valuableItems.contains(drop.getType())) {
          double randomNum = rand.nextDouble();
          int initialAmount = drop.getAmount();
          if (0.5 < randomNum) {
            if (initialAmount == 1) {
              ItemStack dropCopy = drop.clone();
              savedDrops.add(dropCopy);
              drop.setAmount(0);
            } else if (initialAmount > 1) {
              int savedAmount = (int) Math.round(initialAmount * randomNum);
              ItemStack dropCopy = drop.clone();
              drop.setAmount(initialAmount - savedAmount);
              dropCopy.setAmount(savedAmount);
              savedDrops.add(dropCopy);
            }
          }
        }
      }
      savedDrops().add(p.getUniqueId(), savedDrops);
    }
  }

  public void betterResurrectionRespawn() {
    if (!runMethods) {
      return;
    }
    // Items that are kept were owed at the moment of death, so the perk is not checked again
    List<ItemStack> leftovers = new ArrayList<>();
    boolean returned = false;
    for (Object item : savedDrops().take(p.getUniqueId())) {
      if (item instanceof ItemStack stack) {
        leftovers.addAll(p.getInventory().addItem(stack).values());
        returned = true;
      }
    }
    if (returned) {
      PerkEffects.resurrection(p);
    }
    if (!leftovers.isEmpty()) {
      // During the respawn event the player still stands where they died
      Bukkit.getScheduler().runTask(plugin, () -> {
        for (ItemStack stack : leftovers) {
          p.getWorld().dropItemNaturally(p.getLocation(), stack);
        }
      });
    }
  }

  public void avatar() {
    if (!runMethods) {
      return;
    }
    PotionEffectType[] positiveEffects0 = {PotionEffectType.DOLPHINS_GRACE, PotionEffectType.LUCK,
        PotionEffectType.INVISIBILITY, PotionEffectType.NIGHT_VISION,
        PotionEffectType.FIRE_RESISTANCE, PotionEffectType.WATER_BREATHING, PotionEffectType.SPEED,
        PotionEffectType.JUMP_BOOST,
        PotionEffectType.ABSORPTION, PotionEffectType.CONDUIT_POWER,
        PotionEffectType.RESISTANCE, PotionEffectType.HASTE,
        PotionEffectType.INSTANT_HEALTH, PotionEffectType.HEALTH_BOOST, PotionEffectType.STRENGTH,
        PotionEffectType.REGENERATION,
        PotionEffectType.SATURATION};
    List<PotionEffectType> positiveEffects = Arrays.asList(positiveEffects0);
    for (PotionEffectType effect : positiveEffects) {
      p.addPotionEffect(new PotionEffect(effect, 10 * 20, 0));
    }
    PerkEffects.avatar(p);
  }


}

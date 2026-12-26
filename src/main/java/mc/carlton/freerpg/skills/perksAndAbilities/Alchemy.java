package mc.carlton.freerpg.skills.perksAndAbilities;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import mc.carlton.freerpg.config.ConfigLoad;
import mc.carlton.freerpg.utils.PotionTypes;
import mc.carlton.freerpg.utils.game.PerkEffects;
import org.bukkit.ChatColor;
import org.bukkit.Effect;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.BrewingStand;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.BrewerInventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.potion.PotionType;
import org.bukkit.scheduler.BukkitRunnable;

public class Alchemy extends Skill {

  private static Map<BrewerInventory, Integer> counter = new HashMap<>();
  private static Map<BrewerInventory, Integer> failSafe = new HashMap<>();
  private String skillName = "alchemy";
  private boolean runMethods;


  public Alchemy(Player p) {
    super(p);
    ConfigLoad configLoad = new ConfigLoad();
    this.runMethods = configLoad.getAllowedSkillsMap().get(skillName);
    expMap = configLoad.getExpMapForSkill("alchemy");
  }

  public void startBrewing(BrewerInventory inventory, ItemStack output, ItemStack input) {
    if (!runMethods) {
      return;
    }
    if (counter.containsKey(inventory)) {
      return;
    }
    //int speedBrewingLevel = (int) pStatClass.getPlayerData().get(skillName).get(7);
    int time = 400;
    BrewingStand stand = inventory.getHolder();
    if (stand == null || stand.getFuelLevel() == 0) {
      return; //Before it counts as brewing, or the stand would stay blocked
    }
    World world = stand.getWorld();
    ItemStack[] originalContents = {inventory.getItem(0), inventory.getItem(1),
        inventory.getItem(2), inventory.getItem(3), inventory.getItem(4)};
    counter.put(inventory, time);
    failSafe.put(inventory, time + 2);
    stand.setBrewingTime(time);
    stand.update();
    new BukkitRunnable() {
      @Override
      public void run() {
        failSafe.put(inventory, failSafe.get(inventory) - 1);
        if (failSafe.get(inventory) < 0) {
          failSafe.remove(inventory);
          counter.remove(inventory);
          cancel();
          return;
        }
        int timer = counter.get(inventory);

        if (timer == 0) //Finished brewing item changes
        {
          PerkEffects.brewDone(stand.getLocation());
          originalContents[3].setAmount(originalContents[3].getAmount() - 1);
          stand.getSnapshotInventory().setItem(3, originalContents[3]);
          PotionMeta outputMeta = (PotionMeta) output.getItemMeta();
          PotionEffect oldEffect = outputMeta.getCustomEffects().get(0);
          String normalName = outputMeta.getDisplayName();
          for (int i = 0; i < 3; i++) {
            if (inventory.getItem(i) == null || inventory.getItem(i).getType() == Material.AIR) {
              continue;
            }

            if (inventory.getItem(i).getType() == Material.SPLASH_POTION) {
              output.setType(Material.SPLASH_POTION);
              outputMeta.setDisplayName(
                  ChatColor.RESET + ChatColor.WHITE.toString() + "Splash " + normalName);
              output.setItemMeta(outputMeta);
            } else if (inventory.getItem(i).getType() == Material.LINGERING_POTION) {
              output.setType(Material.LINGERING_POTION);
              outputMeta.setDisplayName(
                  ChatColor.RESET + ChatColor.WHITE.toString() + "Lingering " + normalName);
              PotionEffectType effect = outputMeta.getCustomEffects().get(0).getType();
              int newLength = (int) Math.round(
                  outputMeta.getCustomEffects().get(0).getDuration() / 4.0);
              outputMeta.addCustomEffect(new PotionEffect(effect, newLength, 0), true);
              output.setItemMeta(outputMeta);
            } else {
              output.setType(Material.POTION);
              outputMeta.setDisplayName(ChatColor.RESET + ChatColor.WHITE.toString() + normalName);
              output.setItemMeta(outputMeta);
            }
            inventory.setItem(i, output);
            stand.getSnapshotInventory().setItem(i, output);
            outputMeta.addCustomEffect(oldEffect, true);
            increaseStats.changeEXP(skillName, expMap.get("brewCustomPotion"));

          }

          stand.setFuelLevel(stand.getFuelLevel() - 1);
          stand.update();
          world.playEffect(stand.getLocation(), Effect.BREWING_STAND_BREW, 1);
          counter.remove(inventory);
          failSafe.remove(inventory);
          cancel();
          return;
        }

        // ingredient removed checks
        if (inventory.getIngredient() == null) {
          counter.remove(inventory);
          failSafe.remove(inventory);
          cancel();
          return;
        }
        if (inventory.getIngredient().getType() != input.getType()) {
          counter.remove(inventory);
          failSafe.remove(inventory);
          cancel();
          return;
        }

        // water bottles removed check
        boolean[] bottles = {false, false, false};
        for (int i = 0; i < 3; i++) {
          if (inventory.getItem(i) != null && inventory.getItem(i).getType() != Material.AIR) {
            bottles[i] = true;
          }
        }
        if (!bottles[0] && !bottles[1] && !bottles[2]) {
          counter.remove(inventory);
          failSafe.remove(inventory);
          cancel();
          return;
        }
        //Update counter progress
        counter.put(inventory, timer - 1);
        stand.setBrewingTime(timer - 1);
        for (int i = 0; i < 5; i++) {
          if (inventory.getItem(i) == null && originalContents[i] == null) {
            continue;
          } else if (inventory.getItem(i) == null) {
            stand.getSnapshotInventory().setItem(i, inventory.getItem(i));
            originalContents[i] = inventory.getItem(i);
          } else if (originalContents[i] == null) {
            stand.getSnapshotInventory().setItem(i, inventory.getItem(i));
            originalContents[i] = inventory.getItem(i);
          } else if (!inventory.getItem(i).equals(originalContents[i])) {
            stand.getSnapshotInventory().setItem(i, inventory.getItem(i));
            originalContents[i] = inventory.getItem(i);
          }
        }
        stand.update();

      }
    }.runTaskTimer(plugin, 1, 1);
  }

  public void upgradeBrewing(BrewerInventory inventory, ItemStack input, boolean[] slotsToCheck) {
    if (!runMethods) {
      return;
    }
    if (input.getType() != Material.REDSTONE && input.getType() != Material.GLOWSTONE_DUST) {
      return;
    }
    double durationMultiplier = 1;
    int potency = 0;
    if (input.getType() == Material.REDSTONE) {
      durationMultiplier = 8.0 / 3.0;
    } else if (input.getType() == Material.GLOWSTONE_DUST) {
      potency = 1;
      durationMultiplier = 0.5;
    }
    if (counter.containsKey(inventory)) {
      return;
    }
    //int speedBrewingLevel = (int) pStatClass.getPlayerData().get(skillName).get(7);
    int time = 400; //(int) Math.round((1 - speedBrewingLevel * 0.15) * 400);
    BrewingStand stand = inventory.getHolder();
    if (stand == null || stand.getFuelLevel() == 0) {
      return; //Before it counts as brewing, or the stand would stay blocked
    }
    World world = stand.getWorld();
    ItemStack[] originalContents = {inventory.getItem(0), inventory.getItem(1),
        inventory.getItem(2), inventory.getItem(3), inventory.getItem(4)};
    counter.put(inventory, time);
    failSafe.put(inventory, time + 2);
    stand.setBrewingTime(time);
    stand.update();
    double finalDurationMultiplier = durationMultiplier;
    int finalPotency = potency;
    new BukkitRunnable() {
      @Override
      public void run() {
        failSafe.put(inventory, failSafe.get(inventory) - 1);
        if (failSafe.get(inventory) < 0) {
          failSafe.remove(inventory);
          counter.remove(inventory);
          cancel();
          return;
        }
        int timer = counter.get(inventory);

        if (timer == 0) //Finished brewing item changes
        {
          PerkEffects.brewDone(stand.getLocation());
          originalContents[3].setAmount(originalContents[3].getAmount() - 1);
          stand.getSnapshotInventory().setItem(3, originalContents[3]);
          for (int i = 0; i < 3; i++) {
            if (!slotsToCheck[i]) {
              continue;
            }
            if (inventory.getItem(i) == null || inventory.getItem(i).getType() == Material.AIR) {
              continue;
            }
            ItemStack potion = inventory.getItem(i);
            PotionMeta potionMeta = (PotionMeta) potion.getItemMeta();
            PotionEffectType effect = potionMeta.getCustomEffects().get(0).getType();
            int newLength = (int) Math.round(
                potionMeta.getCustomEffects().get(0).getDuration() * finalDurationMultiplier);
            potionMeta.addCustomEffect(new PotionEffect(effect, newLength, finalPotency), true);
            if (finalPotency == 1) { //Glowstone
              potionMeta.setDisplayName(potionMeta.getDisplayName() + " II");
            }
            potionMeta.removeEnchant(Enchantment.LOYALTY);
            potionMeta.addEnchant(Enchantment.UNBREAKING, 1, true);
            potion.setItemMeta(potionMeta);
            stand.getSnapshotInventory().setItem(i, potion);
            increaseStats.changeEXP(skillName, expMap.get("upgradeCustomPotion"));
          }

          stand.setFuelLevel(stand.getFuelLevel() - 1);
          stand.update();
          world.playEffect(stand.getLocation(), Effect.BREWING_STAND_BREW, 1);
          counter.remove(inventory);
          failSafe.remove(inventory);
          cancel();
          return;
        }

        // ingredient removed checks
        if (inventory.getIngredient() == null) {
          counter.remove(inventory);
          failSafe.remove(inventory);
          cancel();
          return;
        }
        if (inventory.getIngredient().getType() != input.getType()) {
          counter.remove(inventory);
          failSafe.remove(inventory);
          cancel();
          return;
        }

        // water bottles removed check
        boolean[] bottles = {false, false, false};
        for (int i = 0; i < 3; i++) {
          if (inventory.getItem(i) != null && inventory.getItem(i).getType() != Material.AIR) {
            bottles[i] = true;
          }
        }
        if (!bottles[0] && !bottles[1] && !bottles[2]) {
          counter.remove(inventory);
          failSafe.remove(inventory);
          cancel();
          return;
        }
        //Update counter progress
        counter.put(inventory, timer - 1);
        stand.setBrewingTime(timer - 1);

        //Check for item changes
        for (int i = 0; i < 5; i++) {
          if (inventory.getItem(i) == null && originalContents[i] == null) {
            continue;
          } else if (inventory.getItem(i) == null) {
            stand.getSnapshotInventory().setItem(i, inventory.getItem(i));
            originalContents[i] = inventory.getItem(i);
          } else if (originalContents[i] == null) {
            stand.getSnapshotInventory().setItem(i, inventory.getItem(i));
            originalContents[i] = inventory.getItem(i);
          } else if (!(inventory.getItem(i).equals(originalContents[i]))) {
            stand.getSnapshotInventory().setItem(i, inventory.getItem(i));
            originalContents[i] = inventory.getItem(i);
          }
        }
        stand.update();

      }
    }.runTaskTimer(plugin, 1, 1);
  }

  public boolean comparePotionEffects(ItemStack p1, ItemStack p2) {
    if (!runMethods) {
      return false;
    }
    if (p1 == null || p2 == null) {
      return false;
    }
    if (p1.getType() == Material.AIR || p2.getType() == Material.AIR) {
      return false;
    }

    if (!(p1.getItemMeta() instanceof PotionMeta) || !(p2.getItemMeta() instanceof PotionMeta)) {
      return false;
    }
    PotionType p1Type = PotionTypes.getBase(((PotionMeta) p1.getItemMeta()).getBasePotionType());
    PotionType p2Type = PotionTypes.getBase(((PotionMeta) p2.getItemMeta()).getBasePotionType());
    if (p1Type == p2Type) {
      return true;
    }
    return false;
  }


  public void drinkPotion(ItemStack potion) {
    if (!runMethods) {
      return;
    }
    Map<String, ArrayList<Number>> pStat = pStatClass.getPlayerData();
    int lengthBoostLevel = (int) pStat.get(skillName).get(4);
    double durationMultiplier = 1.0 + 0.001 * lengthBoostLevel;
    int potionMasterLevel = (int) Math.min((int) pStat.get(skillName).get(13), 1);
    if ((int) pStat.get("global").get(15) != 1) {
      potionMasterLevel = 0;
    }
    if (potion.getType() != Material.POTION) {
      return;
    }
    if (potion.getItemMeta() instanceof PotionMeta) {
      PotionType[] noEXPPots0 = {PotionType.MUNDANE, PotionType.WATER, PotionType.AWKWARD,
          PotionType.THICK};
      List<PotionType> noEXPPots = Arrays.asList(noEXPPots0);
      PotionType drunkType = ((PotionMeta) potion.getItemMeta()).getBasePotionType();
      if (!noEXPPots.contains(PotionTypes.getBase(drunkType))) {
        if (PotionTypes.isUpgraded(drunkType)) {
          increaseStats.changeEXP(skillName, expMap.get("drinkUpgradedPotion"));
        } else if (PotionTypes.isExtended(drunkType)) {
          increaseStats.changeEXP(skillName, expMap.get("drinkExtendedPotion"));
        } else {
          increaseStats.changeEXP(skillName, expMap.get("drinkPotion"));
        }
      }

      if (((PotionMeta) potion.getItemMeta()).hasCustomEffects()) {
        PotionMeta potionMeta = (PotionMeta) potion.getItemMeta();
        increaseStats.changeEXP(skillName, expMap.get("drinkCustomPotion"));
        for (PotionEffect effect : potionMeta.getCustomEffects()) {
          p.addPotionEffect(new PotionEffect(effect.getType(),
              (int) Math.round(effect.getDuration() * durationMultiplier),
              effect.getAmplifier() + potionMasterLevel));
        }
        PerkEffects.customPotion(p);
      } else {
        PotionMeta potionMeta = (PotionMeta) potion.getItemMeta();
        PotionType potionType = potionMeta.getBasePotionType();
        PotionEffect pEffect = potionToEffect(potionType);
        if (!pEffect.getType().equals(PotionEffectType.BAD_OMEN)) {
          p.addPotionEffect(pEffect);
          if (potionMasterLevel > 0) {
            PerkEffects.potionMaster(p);
          }
        }
        if (PotionTypes.getBase(potionType) == PotionType.TURTLE_MASTER) {
          // Turtle Master gives Slowness alongside Resistance
          p.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, pEffect.getDuration(),
              pEffect.getAmplifier() + 1));
        }

      }
    }
  }

  public PotionEffect potionToEffect(PotionType potionType) {
    PotionEffect pEffect = new PotionEffect(PotionEffectType.BAD_OMEN, 1, 1);
    Map<String, ArrayList<Number>> pStat = pStatClass.getPlayerData();
    int lengthBoostLevel = (int) pStat.get(skillName).get(4);
    double durationMultiplier = 1.0 + 0.001 * lengthBoostLevel;
    int potionMasterLevel = (int) Math.min((int) pStat.get(skillName).get(13), 1);
    PotionType baseType = PotionTypes.getBase(potionType);
    if (baseType == null) {
      return pEffect;
    }
    switch (baseType) {
      case WEAKNESS:
        if (PotionTypes.isExtended(potionType)) {
          pEffect = new PotionEffect(PotionEffectType.WEAKNESS,
              (int) Math.round(20 * 60 * 4 * durationMultiplier), potionMasterLevel);
        } else if (PotionTypes.isUpgraded(potionType)) {
          pEffect = new PotionEffect(PotionEffectType.WEAKNESS,
              (int) Math.round(20 * 90 * durationMultiplier), 1 + potionMasterLevel);
        } else {
          pEffect = new PotionEffect(PotionEffectType.WEAKNESS,
              (int) Math.round(20 * 90 * durationMultiplier), potionMasterLevel);
        }
        break;
      case POISON:
        if (PotionTypes.isExtended(potionType)) {
          pEffect = new PotionEffect(PotionEffectType.POISON,
              (int) Math.round(20 * 90 * durationMultiplier), potionMasterLevel);
        } else if (PotionTypes.isUpgraded(potionType)) {
          pEffect = new PotionEffect(PotionEffectType.POISON,
              (int) Math.round(20 * 21 * durationMultiplier), 1 + potionMasterLevel);
        } else {
          pEffect = new PotionEffect(PotionEffectType.POISON,
              (int) Math.round(20 * 45 * durationMultiplier), potionMasterLevel);
        }
        break;
      case LEAPING:
        if (PotionTypes.isExtended(potionType)) {
          pEffect = new PotionEffect(PotionEffectType.JUMP_BOOST,
              (int) Math.round(20 * 8 * 60 * durationMultiplier), potionMasterLevel);
        } else if (PotionTypes.isUpgraded(potionType)) {
          pEffect = new PotionEffect(PotionEffectType.JUMP_BOOST,
              (int) Math.round(20 * 90 * durationMultiplier), 1 + potionMasterLevel);
        } else {
          pEffect = new PotionEffect(PotionEffectType.JUMP_BOOST,
              (int) Math.round(20 * 180 * durationMultiplier), potionMasterLevel);
        }
        break;
      case SWIFTNESS:
        if (PotionTypes.isExtended(potionType)) {
          pEffect = new PotionEffect(PotionEffectType.SPEED,
              (int) Math.round(20 * 8 * 60 * durationMultiplier), potionMasterLevel);
        } else if (PotionTypes.isUpgraded(potionType)) {
          pEffect = new PotionEffect(PotionEffectType.SPEED,
              (int) Math.round(20 * 90 * durationMultiplier), 1 + potionMasterLevel);
        } else {
          pEffect = new PotionEffect(PotionEffectType.SPEED,
              (int) Math.round(20 * 180 * durationMultiplier), potionMasterLevel);
        }
        break;
      case WATER_BREATHING:
        if (PotionTypes.isExtended(potionType)) {
          pEffect = new PotionEffect(PotionEffectType.WATER_BREATHING,
              (int) Math.round(20 * 8 * 60 * durationMultiplier), potionMasterLevel);
        } else if (PotionTypes.isUpgraded(potionType)) {
          pEffect = new PotionEffect(PotionEffectType.WATER_BREATHING,
              (int) Math.round(20 * 90 * durationMultiplier), 1 + potionMasterLevel);
        } else {
          pEffect = new PotionEffect(PotionEffectType.WATER_BREATHING,
              (int) Math.round(20 * 180 * durationMultiplier), potionMasterLevel);
        }
        break;
      case FIRE_RESISTANCE:
        if (PotionTypes.isExtended(potionType)) {
          pEffect = new PotionEffect(PotionEffectType.FIRE_RESISTANCE,
              (int) Math.round(20 * 8 * 60 * durationMultiplier), potionMasterLevel);
        } else if (PotionTypes.isUpgraded(potionType)) {
          pEffect = new PotionEffect(PotionEffectType.FIRE_RESISTANCE,
              (int) Math.round(20 * 90 * durationMultiplier), 1 + potionMasterLevel);
        } else {
          pEffect = new PotionEffect(PotionEffectType.FIRE_RESISTANCE,
              (int) Math.round(20 * 180 * durationMultiplier), potionMasterLevel);
        }
        break;
      case HARMING:
        if (potionMasterLevel > 0) { //damages an additional 3(?) hearts
          pEffect = new PotionEffect(PotionEffectType.INSTANT_DAMAGE, 1, 0);
        }
        break;
      case SLOW_FALLING:
        if (PotionTypes.isExtended(potionType)) {
          pEffect = new PotionEffect(PotionEffectType.SLOW_FALLING,
              (int) Math.round(20 * 4 * 60 * durationMultiplier), potionMasterLevel);
        } else if (PotionTypes.isUpgraded(potionType)) {
          pEffect = new PotionEffect(PotionEffectType.SLOW_FALLING,
              (int) Math.round(20 * 90 * durationMultiplier), 1 + potionMasterLevel);
        } else {
          pEffect = new PotionEffect(PotionEffectType.SLOW_FALLING,
              (int) Math.round(20 * 90 * durationMultiplier), potionMasterLevel);
        }
        break;
      case NIGHT_VISION:
        if (PotionTypes.isExtended(potionType)) {
          pEffect = new PotionEffect(PotionEffectType.NIGHT_VISION,
              (int) Math.round(20 * 8 * 60 * durationMultiplier), potionMasterLevel);
        } else if (PotionTypes.isUpgraded(potionType)) {
          pEffect = new PotionEffect(PotionEffectType.NIGHT_VISION,
              (int) Math.round(20 * 90 * durationMultiplier), 1 + potionMasterLevel);
        } else {
          pEffect = new PotionEffect(PotionEffectType.NIGHT_VISION,
              (int) Math.round(20 * 180 * durationMultiplier), potionMasterLevel);
        }
        break;
      case INVISIBILITY:
        if (PotionTypes.isExtended(potionType)) {
          pEffect = new PotionEffect(PotionEffectType.INVISIBILITY,
              (int) Math.round(20 * 8 * 60 * durationMultiplier), potionMasterLevel);
        } else if (PotionTypes.isUpgraded(potionType)) {
          pEffect = new PotionEffect(PotionEffectType.INVISIBILITY,
              (int) Math.round(20 * 90 * durationMultiplier), 1 + potionMasterLevel);
        } else {
          pEffect = new PotionEffect(PotionEffectType.INVISIBILITY,
              (int) Math.round(20 * 180 * durationMultiplier), potionMasterLevel);
        }
        break;
      case HEALING:
        if (potionMasterLevel > 0) { //heals an additional 2 hearts
          pEffect = new PotionEffect(PotionEffectType.INSTANT_HEALTH, 1, 0);
        }
        break;
      case STRENGTH:
        if (PotionTypes.isExtended(potionType)) {
          pEffect = new PotionEffect(PotionEffectType.STRENGTH,
              (int) Math.round(20 * 8 * 60 * durationMultiplier), potionMasterLevel);
        } else if (PotionTypes.isUpgraded(potionType)) {
          pEffect = new PotionEffect(PotionEffectType.STRENGTH,
              (int) Math.round(20 * 90 * durationMultiplier), 1 + potionMasterLevel);
        } else {
          pEffect = new PotionEffect(PotionEffectType.STRENGTH,
              (int) Math.round(20 * 180 * durationMultiplier), potionMasterLevel);
        }
        break;
      case SLOWNESS:
        if (PotionTypes.isExtended(potionType)) {
          pEffect = new PotionEffect(PotionEffectType.SLOWNESS,
              (int) Math.round(20 * 4 * 60 * durationMultiplier), potionMasterLevel);
        } else if (PotionTypes.isUpgraded(potionType)) {
          pEffect = new PotionEffect(PotionEffectType.SLOWNESS,
              (int) Math.round(20 * 20 * durationMultiplier), 3 + potionMasterLevel);
        } else {
          pEffect = new PotionEffect(PotionEffectType.SLOWNESS,
              (int) Math.round(20 * 90 * durationMultiplier), potionMasterLevel);
        }
        break;
      case REGENERATION:
        if (PotionTypes.isExtended(potionType)) {
          pEffect = new PotionEffect(PotionEffectType.REGENERATION,
              (int) Math.round(20 * 90 * durationMultiplier), potionMasterLevel);
        } else if (PotionTypes.isUpgraded(potionType)) {
          pEffect = new PotionEffect(PotionEffectType.REGENERATION,
              (int) Math.round(20 * 22 * durationMultiplier), 1 + potionMasterLevel);
        } else {
          pEffect = new PotionEffect(PotionEffectType.REGENERATION,
              (int) Math.round(20 * 45 * durationMultiplier), potionMasterLevel);
        }
        break;
      case LUCK:
        pEffect = new PotionEffect(PotionEffectType.LUCK,
            (int) Math.round(20 * 5 * 60 * durationMultiplier), potionMasterLevel);
        break;
      case TURTLE_MASTER:
        if (PotionTypes.isExtended(potionType)) {
          pEffect = new PotionEffect(PotionEffectType.RESISTANCE,
              (int) Math.round(20 * 40 * durationMultiplier), 2 + potionMasterLevel);
        } else if (PotionTypes.isUpgraded(potionType)) {
          pEffect = new PotionEffect(PotionEffectType.RESISTANCE,
              (int) Math.round(20 * 20 * durationMultiplier), 3 + potionMasterLevel);
        } else {
          pEffect = new PotionEffect(PotionEffectType.RESISTANCE,
              (int) Math.round(20 * 20 * durationMultiplier), 2 + potionMasterLevel);
        }
        break;
      default:
        break;
    }
    return pEffect;
  }

  public void giveBrewingEXP(ItemStack ingredient, ItemStack[] slots) {
    if (!runMethods) {
      return;
    }
    int brewedPotions = 0;
    for (int i = 0; i < 3; i++) {
      if (slots[i] != null) {
        if (slots[i].getType() != Material.AIR) {
          brewedPotions += 1;
        }
      }
    }
    int expToGive = 0;
    switch (ingredient.getType()) {
      case SUGAR:
        expToGive = expMap.get("brewSpeedPotion");
        break;
      case RABBIT_FOOT:
        expToGive = expMap.get("brewJumpPotion");
        break;
      case BLAZE_POWDER:
        expToGive = expMap.get("brewStrengthPotion");
        break;
      case GLISTERING_MELON_SLICE:
        expToGive = expMap.get("brewHealingPotion");
        break;
      case SPIDER_EYE:
        expToGive = expMap.get("brewPoisonPotion");
        break;
      case GHAST_TEAR:
        expToGive = expMap.get("brewRegenerationPotion");
        break;
      case MAGMA_CREAM:
        expToGive = expMap.get("brewFireResistancePotion");
        break;
      case PUFFERFISH:
        expToGive = expMap.get("brewWaterBreathingPotion");
        break;
      case GOLDEN_CARROT:
        expToGive = expMap.get("brewNightVisionPotion");
        break;
      case TURTLE_HELMET:
        expToGive = expMap.get("brewPotionOfTurtleMaster");
        break;
      case PHANTOM_MEMBRANE:
        expToGive = expMap.get("brewPotionOfSlowFalling");
        break;
      case FERMENTED_SPIDER_EYE:
        expToGive = expMap.get("brewPotionOfWeakness");
        break;
      case NETHER_WART:
        expToGive = expMap.get("brewAwkwardPotion");
        break;
      case GUNPOWDER:
        expToGive = expMap.get("brewSplashPotion");
        break;
      case DRAGON_BREATH:
        expToGive = expMap.get("brewLingeringPotion");
        break;
      case GLOWSTONE_DUST:
        expToGive = expMap.get("upgradePotion");
        break;
      case REDSTONE:
        expToGive = expMap.get("extendPotion");
        break;
      case WIND_CHARGE: // Wind Charged potion
      case COBWEB: // Weaving potion
      case SLIME_BLOCK: // Oozing potion
      case STONE: // Infested potion
        expToGive = expMap.getOrDefault("brewNewEffectPotion", 550);
        break;
      default:
        expToGive = expMap.get("brewAnythingElse");
        break;

    }
    increaseStats.changeEXP(skillName, expToGive * brewedPotions);


  }
}

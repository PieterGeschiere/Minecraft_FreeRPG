package mc.carlton.freerpg.events.misc;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import mc.carlton.freerpg.config.ConfigLoad;
import mc.carlton.freerpg.core.info.player.PlayerStats;
import mc.carlton.freerpg.events.newEvents.FrpgPlayerCraftItemEvent;
import mc.carlton.freerpg.skills.perksAndAbilities.Defense;
import mc.carlton.freerpg.utils.game.LanguageSelector;
import mc.carlton.freerpg.utils.game.PerkEffects;
import mc.carlton.freerpg.utils.globalVariables.CraftingRecipes;
import org.bukkit.ChatColor;
import org.bukkit.Effect;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.inventory.ItemStack;

public class PlayerCraft implements Listener {

  private boolean craftingMatch(ArrayList<Material> customRecipe, ArrayList<Material> crafting) {
    if (customRecipe.size() != 9 || crafting.size() != 9) {
      return false;
    }
    CraftingRecipes craftingRecipes = new CraftingRecipes();
    ArrayList<ArrayList<Material>> allCustomRecipes = craftingRecipes.getTranslatedVariants(
        customRecipe);
    for (ArrayList<Material> customRecipeVariant : allCustomRecipes) {
      if (customRecipeVariant.equals(crafting)) {
        return true;
      }
    }
    return false;
  }

  private int getAmountToBeCrafted(ItemStack[] craftingMatrix) {
    int limitingMaterialAmount = Integer.MAX_VALUE;
    for (int i = 0; i < 9; i++) {
      if (craftingMatrix[i] != null) {
        if (!craftingMatrix[i].getType().equals(Material.AIR)) {
          int amountOfMaterial = craftingMatrix[i].getAmount();
          if (amountOfMaterial < limitingMaterialAmount) {
            limitingMaterialAmount = amountOfMaterial;
          }
        }
      }
    }
    return (limitingMaterialAmount == Integer.MAX_VALUE) ? 0 : limitingMaterialAmount;
  }

  private ArrayList<Material> getRecipeMaterial(ItemStack[] craftingMatrix) {
    ArrayList<Material> crafting = new ArrayList<>();
    for (int i = 0; i < 9; i++) {
      if (craftingMatrix[i] == null) {
        crafting.add(Material.AIR);
      } else {
        crafting.add(craftingMatrix[i].getType());
      }
    }
    return crafting;
  }

  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  void onCrafterCraft(CrafterCraftEvent e) {
    if (isPerkLockedRecipeKey(e.getRecipe().getKey())) {
      e.setCancelled(true);
    }
  }

  static boolean isPerkLockedRecipeKey(NamespacedKey key) {
    if (key == null || !"freerpg".equalsIgnoreCase(key.getNamespace())) {
      return false;
    }
    String name = key.getKey().toLowerCase(Locale.ROOT);
    return name.startsWith("frpg_") || name.equals("frpgtippedarrows");
  }

  @EventHandler(priority = EventPriority.HIGH)
  void onFrpgPlayerCraft(FrpgPlayerCraftItemEvent e) {
    Defense defenseClass = new Defense(e.getPlayer());
    defenseClass.armorEXP(e.getResult());
  }

  @EventHandler(priority = EventPriority.HIGH)
  void onPlayerCraft(CraftItemEvent e) {
    boolean wasCancelled = e.isCancelled();
    handleCraft(e);
    if (wasCancelled || !(e.getWhoClicked() instanceof Player)) {
      return;
    }
    Player crafter = (Player) e.getWhoClicked();
    if (e.isCancelled()) {
      PerkEffects.craftDenied(crafter);
      return;
    }
    // eggs, enchanted books and potions cannot be crafted in vanilla: these are our recipes
    ItemStack result = e.getRecipe().getResult();
    String type = result.getType().name();
    if (type.endsWith("_SPAWN_EGG") || result.getType() == Material.ENCHANTED_BOOK
        || result.getType() == Material.POTION) {
      PerkEffects.customCrafted(crafter);
    }
  }

  /** A recipe that needs a level of a perk, and perhaps experience levels (from its config). */
  private record PerkRecipe(ArrayList<Material> pattern, String skill, int statIndex, int perkLevel,
                            String perkTitle, String costRecipe) {

  }

  private static PerkRecipe farming(ArrayList<Material> pattern, int perkLevel) {
    return new PerkRecipe(pattern, "farming", 8, perkLevel, "farmingPerkTitle1", null);
  }

  private static PerkRecipe enchanting(ArrayList<Material> pattern, int perkLevel,
      String costRecipe) {
    return new PerkRecipe(pattern, "enchanting", 9, perkLevel, "enchantingPerkTitle1", costRecipe);
  }

  private static PerkRecipe alchemy(ArrayList<Material> pattern, int perkLevel) {
    return new PerkRecipe(pattern, "alchemy", 7, perkLevel, "alchemyPerkTitle0", null);
  }

  /** The perk recipe that is in the crafting grid, or null. */
  private PerkRecipe findPerkRecipe(CraftItemEvent e) {
    ItemStack[] craftingMatrix = e.getInventory().getMatrix();
    if (craftingMatrix.length != 9) {
      return null;
    }
    CraftingRecipes recipes = new CraftingRecipes();
    List<PerkRecipe> perkRecipes = List.of(
        farming(recipes.getCowEggRecipe(), 1),
        farming(recipes.getBeeEggRecipe(), 2),
        farming(recipes.getMooshroomEggRecipe(), 3),
        farming(recipes.getHorseEggRecipe(), 4),
        farming(recipes.getSlimeEggRecipe(), 5),
        enchanting(recipes.getPowerRecipe(), 1, "enchanting1"),
        enchanting(recipes.getEfficiencyRecipe(), 1, "enchanting2"),
        enchanting(recipes.getSharpnessRecipe(), 2, "enchanting3"),
        enchanting(recipes.getProtectionRecipe(), 2, "enchanting4"),
        enchanting(recipes.getLuckRecipe(), 3, "enchanting5"),
        enchanting(recipes.getLureRecipe(), 3, "enchanting6"),
        enchanting(recipes.getFrostRecipe(), 4, "enchanting7"),
        enchanting(recipes.getDepthRecipe(), 4, "enchanting8"),
        enchanting(recipes.getMendingRecipe(), 5, "enchanting9"),
        enchanting(recipes.getFortuneRecipe(), 5, "enchanting10"),
        alchemy(recipes.getWaterBreathingRecipe(), 1),
        alchemy(recipes.getSpeedRecipe(), 2),
        alchemy(recipes.getFireResistanceRecipe(), 3),
        alchemy(recipes.getHealingRecipe(), 4),
        alchemy(recipes.getStrengthRecipe(), 5));
    ArrayList<Material> crafting = getRecipeMaterial(craftingMatrix);
    for (PerkRecipe recipe : perkRecipes) {
      if (craftingMatch(recipe.pattern(), crafting)) {
        return recipe;
      }
    }
    return null;
  }

  /** The experience levels this click costs: only for what is really crafted. */
  private int levelCost(CraftItemEvent e, PerkRecipe recipe) {
    if (recipe.costRecipe() == null) {
      return 0;
    }
    int costPerCraft = new ConfigLoad().getCraftingRecipes().get(recipe.costRecipe())
        .getXPcraftCost();
    return costPerCraft * CraftAmount.of(e, getAmountToBeCrafted(e.getInventory().getMatrix()));
  }

  /** Refuses the craft when the player lacks the perk or the experience levels. */
  private void handleCraft(CraftItemEvent e) {
    PerkRecipe recipe = findPerkRecipe(e);
    if (recipe == null) {
      return;
    }
    Player p = (Player) e.getWhoClicked();
    LanguageSelector lang = new LanguageSelector(p);
    int perkLevel = (int) new PlayerStats(p).getPlayerData().get(recipe.skill())
        .get(recipe.statIndex());
    if (perkLevel < recipe.perkLevel()
        || !new ConfigLoad().getAllowedSkillsMap().get(recipe.skill())) {
      e.setCancelled(true);
      p.sendMessage(
          ChatColor.RED + ChatColor.BOLD.toString() + lang.getString(recipe.perkTitle()) + " ("
              + recipe.perkLevel() + "/5)" + ChatColor.RESET + ChatColor.RED.toString() + " "
              + lang.getString("craftRequirement"));
      return;
    }
    int cost = levelCost(e, recipe);
    if (p.getLevel() < cost) {
      e.setCancelled(true);
      p.sendMessage(ChatColor.RED + lang.getString("craftXPRequirement") + " " + cost + " "
          + lang.getString(cost == 1 ? "xpLevel" : "xpLevels"));
    }
  }

  /** Takes the experience levels, once no other plugin can refuse the craft anymore. */
  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  void onCraftDone(CraftItemEvent e) {
    if (!(e.getWhoClicked() instanceof Player p)) {
      return;
    }
    PerkRecipe recipe = findPerkRecipe(e);
    int cost = recipe == null ? 0 : levelCost(e, recipe);
    if (cost > 0) {
      p.setLevel(Math.max(0, p.getLevel() - cost));
      p.getWorld().playEffect(p.getLocation(), Effect.ANVIL_USE, 1);
    }
  }
}

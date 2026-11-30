package mc.carlton.freerpg.skills.perksAndAbilities;

import java.util.ArrayList;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import mc.carlton.freerpg.config.ConfigLoad;
import mc.carlton.freerpg.utils.game.PerkEffects;
import mc.carlton.freerpg.utils.game.PsuedoEnchanting;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.enchantments.EnchantmentOffer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EnchantingInventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.scheduler.BukkitRunnable;

public class Enchanting extends Skill {

  private record OfferSnapshot(Enchantment enchantment, int level, int originalCost,
                               int discountedCost) {
  }

  static final Map<UUID, OfferSnapshot[]> offersHolder = new ConcurrentHashMap<>();
  Random rand = new Random(); //Random class Import
  private String skillName = "enchanting";
  private boolean runMethods;

  public static void forget(UUID uuid) {
    offersHolder.remove(uuid);
  }

  public Enchanting(Player p) {
    super(p);
    ConfigLoad configLoad = new ConfigLoad();
    this.runMethods = configLoad.getAllowedSkillsMap().get(skillName);
    expMap = configLoad.getExpMapForSkill(skillName);
  }

  public int xpIncrease(int oldAmount) {
    if (!runMethods) {
      return oldAmount;
    }
    Map<String, ArrayList<Number>> pStat = pStatClass.getPlayerData();
    int expBuffLevel = (int) pStat.get(skillName).get(4);
    double multiplier = 1 + expBuffLevel * 0.002;
    int newAmount = (int) Math.floor(oldAmount * multiplier);
    double roundUpChance = oldAmount * multiplier - Math.floor(oldAmount * multiplier);
    if (roundUpChance > rand.nextDouble()) {
      newAmount += 1;
    }
    return newAmount;
  }

  public EnchantmentOffer[] enchantmentDiscount(EnchantmentOffer[] oldOffers) {
    if (!runMethods) {
      return oldOffers;
    }
    if (oldOffers == null || oldOffers.length == 0) {
      return oldOffers;
    }
    Map<String, ArrayList<Number>> pStat = pStatClass.getPlayerData();
    int levelSubtract = (int) pStat.get(skillName).get(7);
    OfferSnapshot[] snapshots = new OfferSnapshot[oldOffers.length];
    for (int i = 0; i < oldOffers.length; i++) {
      EnchantmentOffer offer = oldOffers[i];
      if (offer != null) {
        int originalCost = offer.getCost();
        int newCost = Math.max(originalCost - levelSubtract, 1);
        snapshots[i] = new OfferSnapshot(offer.getEnchantment(), offer.getEnchantmentLevel(),
            originalCost, newCost);
        offer.setCost(newCost);
      }
    }
    offersHolder.put(p.getUniqueId(), snapshots);
    return oldOffers;
  }

  public void enchantItem(ItemStack enchantedItem, int buttonClicked,
      EnchantingInventory enchantingInventory) {
    if (!runMethods) {
      return;
    }
    OfferSnapshot[] originalOffers = offersHolder.remove(p.getUniqueId());
    if (originalOffers == null || buttonClicked < 0 || buttonClicked >= originalOffers.length
        || originalOffers[buttonClicked] == null) {
      return;
    }
    OfferSnapshot chosen = originalOffers[buttonClicked];
    Enchantment enchant0 = chosen.enchantment();
    int level0 = chosen.level();
    int cost0 = chosen.originalCost();
    increaseStats.changeEXP(skillName, expMap.get("enchantItem_EXPperLevelOfCost") * cost0);
    PerkEffects.enchanted(p);
    // Only re-roll when a discount actually lowered the cost AND PsuedoEnchanting supports the item;
    // otherwise keep vanilla's enchantments intact (preserving modern gear like maces/spears/copper).
    if (cost0 <= chosen.discountedCost()) {
      return;
    }
    PsuedoEnchanting fakeEnchant = new PsuedoEnchanting();
    if (!fakeEnchant.supports(enchantedItem.getType())) {
      return;
    }
    new BukkitRunnable() {
      @Override
      public void run() {
        if (!p.isOnline()) {
          return;
        }
        if (enchantedItem.getType() != Material.BOOK) {
          for (Enchantment enchant : new ArrayList<>(enchantedItem.getEnchantments().keySet())) {
            enchantedItem.removeEnchantment(enchant);
          }
          enchantedItem.addUnsafeEnchantment(enchant0, level0);
          fakeEnchant.addEnchant(enchantedItem, cost0, false);
        } else {
          // Modify the resulting enchanted book in-place only if it is still in the table slot,
          // preventing duplication if the player took it or closed the table on the same tick.
          ItemStack slotItem = enchantingInventory.getItem();
          if (slotItem == null || slotItem.getType() != Material.ENCHANTED_BOOK) {
            return;
          }
          EnchantmentStorageMeta bookMeta = (EnchantmentStorageMeta) slotItem.getItemMeta();
          if (bookMeta == null) {
            return;
          }
          for (Enchantment stored : new ArrayList<>(bookMeta.getStoredEnchants().keySet())) {
            bookMeta.removeStoredEnchant(stored);
          }
          bookMeta.addStoredEnchant(enchant0, level0, false);
          slotItem.setItemMeta(bookMeta);
          fakeEnchant.addEnchant(slotItem, cost0, false);
        }

      }
    }.runTaskLater(plugin, 1);

  }

  public void giveEXP(int exp) {
    increaseStats.changeEXP(skillName, expMap.get("EXPperMinecraftXPGained") * exp);
  }

}

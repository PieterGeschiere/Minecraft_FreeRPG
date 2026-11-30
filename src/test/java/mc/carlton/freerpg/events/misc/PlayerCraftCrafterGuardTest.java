package mc.carlton.freerpg.events.misc;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.bukkit.NamespacedKey;
import org.junit.jupiter.api.Test;

class PlayerCraftCrafterGuardTest {

  @Test
  void blocksPerkLockedFreeRpgRecipes() {
    assertTrue(PlayerCraft.isPerkLockedRecipeKey(NamespacedKey.fromString("freerpg:frpg_farming1_0")));
    assertTrue(PlayerCraft.isPerkLockedRecipeKey(NamespacedKey.fromString("freerpg:frpg_enchanting9_0")));
    assertTrue(PlayerCraft.isPerkLockedRecipeKey(NamespacedKey.fromString("freerpg:frpg_alchemy3_2")));
    assertTrue(PlayerCraft.isPerkLockedRecipeKey(NamespacedKey.fromString("freerpg:frpgtippedarrows")));
  }

  @Test
  void allowsVanillaAndUnrestrictedRecipes() {
    assertFalse(PlayerCraft.isPerkLockedRecipeKey(null));
    assertFalse(PlayerCraft.isPerkLockedRecipeKey(NamespacedKey.minecraft("stick")));
    assertFalse(PlayerCraft.isPerkLockedRecipeKey(NamespacedKey.fromString("freerpg:repair_station")));
    assertFalse(PlayerCraft.isPerkLockedRecipeKey(NamespacedKey.fromString("freerpg:salvage_station")));
  }
}

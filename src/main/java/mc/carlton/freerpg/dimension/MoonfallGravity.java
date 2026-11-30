package mc.carlton.freerpg.dimension;

import java.util.List;
import mc.carlton.freerpg.FreeRPG;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlotGroup;

/**
 * Low Gravity inside Moonfall (Slowfall Drift biome and the Low Gravity daily modifier). It has its
 * own attribute keys, so it never touches the Low Gravity of Mutator Night. The modifiers are saved
 * with the player, so they are found again by key and removed on join, quit, death and world change.
 */
public final class MoonfallGravity {

  private static final List<String> SUFFIXES = List.of("gravity", "jump", "safefall");

  private MoonfallGravity() {
  }

  /** Two sources of Low Gravity do not add up: the stronger (more negative) one wins. */
  public static double strongest(double biomeGravity, double modifierGravity) {
    return Math.min(biomeGravity, modifierGravity);
  }

  /** The jump bonus that goes with a gravity change, scaled from the defaults (-0.5 gives 0.3). */
  public static double scaledJump(double gravity) {
    return Math.min(1.0, Math.abs(gravity) / 0.5 * 0.3);
  }

  /** The safe fall bonus that goes with a gravity change (-0.5 gives 6 blocks). */
  public static double scaledSafeFall(double gravity) {
    return Math.min(20.0, Math.abs(gravity) / 0.5 * 6.0);
  }

  private static NamespacedKey key(String suffix) {
    return new NamespacedKey(FreeRPG.getPlugin(FreeRPG.class), "moonfall_slowfall_" + suffix);
  }

  private static AttributeModifier find(AttributeInstance instance, NamespacedKey key) {
    for (AttributeModifier modifier : instance.getModifiers()) {
      if (key.equals(modifier.getKey())) {
        return modifier;
      }
    }
    return null;
  }

  private static void set(Player player, Attribute attribute, String suffix, double amount,
      AttributeModifier.Operation operation) {
    AttributeInstance instance = player.getAttribute(attribute);
    if (instance == null) {
      return;
    }
    NamespacedKey key = key(suffix);
    AttributeModifier existing = find(instance, key);
    if (existing != null && Math.abs(existing.getAmount() - amount) < 1e-9) {
      return;
    }
    for (int tries = 0; existing != null && tries < 10; tries++) {
      instance.removeModifier(existing);
      existing = find(instance, key);
    }
    instance.addModifier(new AttributeModifier(key, amount, operation, EquipmentSlotGroup.ANY));
  }

  /** Gives the player this gravity change (a negative number, e.g. -0.5), replacing any older one. */
  public static void apply(Player player, double gravity) {
    set(player, Attribute.GRAVITY, SUFFIXES.get(0), gravity, AttributeModifier.Operation.ADD_SCALAR);
    set(player, Attribute.JUMP_STRENGTH, SUFFIXES.get(1), scaledJump(gravity),
        AttributeModifier.Operation.ADD_SCALAR);
    set(player, Attribute.SAFE_FALL_DISTANCE, SUFFIXES.get(2), scaledSafeFall(gravity),
        AttributeModifier.Operation.ADD_NUMBER);
  }

  /** Takes it away, whatever is left. Safe to call at any time. */
  public static void remove(Player player) {
    Attribute[] attributes = {Attribute.GRAVITY, Attribute.JUMP_STRENGTH,
        Attribute.SAFE_FALL_DISTANCE};
    for (int i = 0; i < attributes.length; i++) {
      AttributeInstance instance = player.getAttribute(attributes[i]);
      if (instance == null) {
        continue;
      }
      NamespacedKey key = key(SUFFIXES.get(i));
      AttributeModifier modifier = find(instance, key);
      for (int tries = 0; modifier != null && tries < 10; tries++) {
        instance.removeModifier(modifier);
        modifier = find(instance, key);
      }
    }
  }
}

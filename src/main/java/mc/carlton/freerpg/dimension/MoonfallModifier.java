package mc.carlton.freerpg.dimension;

import java.util.Locale;
import java.util.Optional;

/**
 * The daily modifiers of Moonfall. {@code implemented} is false for modifiers whose effect code does
 * not exist: those are never picked, whatever the config says (all of them have effects now).
 */
public enum MoonfallModifier {
  LOW_GRAVITY("lowGravity", "Low Gravity", "Gravity is weaker. Jump far, fall softly.", 1, true),
  GLASS_CANNON("glassCannon", "Glass Cannon", "Everyone hits harder and breaks easier.", 1, true),
  HUNGRY_NIGHT("hungryNight", "Hungry Night", "You get hungry much faster.", 1, true),
  GLOWING_MOBS("glowingMobs", "Glowing Mobs", "Every monster glows through the fog.", 1, true),
  FOG_SURGE("fogSurge", "Fog Surge", "The void fog rises. Falling costs more.", 1, true),
  EXPLODING_LOOT("explodingLoot", "Exploding Loot", "Some monsters explode when they die.", 1, true),
  SWIFT_MOBS("swiftMobs", "Swift Mobs", "Monsters move much faster.", 1, true),
  DOUBLE_TROUBLE("doubleTrouble", "Double Trouble", "Some monsters arrive with a twin.", 1, true),
  SOUL_STORM("soulStorm", "Soul Storm", "Souls from kills are doubled.", 1, true),
  TITAN_NIGHT("titanNight", "Titan Night", "Monsters are bigger and tougher.", 1, true),
  ECLIPSE("eclipse", "Eclipse", "A quiet day with fewer mobs.", 1, true),
  GOLD_RUSH("goldRush", "Gold Rush", "Mining gives more experience.", 1, true),
  FORGE_FEVER("forgeFever", "Forge Fever", "Smelting and repair give more experience.", 1, true),
  SCHOLARS_MOON("scholarsMoon", "Scholar's Moon", "Enchanting and alchemy give more experience.", 1,
      true),
  MOONQUAKE("moonquake", "Moonquake", "The islands shake and mobs fall more.", 1, true),
  STARFALL("starfall", "Starfall", "Shards fall from the sky.", 1, true);

  private final String id;
  private final String displayName;
  private final String description;
  private final int defaultWeight;
  private final boolean implemented;

  MoonfallModifier(String id, String displayName, String description, int defaultWeight,
      boolean implemented) {
    this.id = id;
    this.displayName = displayName;
    this.description = description;
    this.defaultWeight = defaultWeight;
    this.implemented = implemented;
  }

  public String id() {
    return id;
  }

  public String displayName() {
    return displayName;
  }

  public String description() {
    return description;
  }

  /** The languages.yml key of the name; the description has the same key with "Info" behind it. */
  public String textKey() {
    return "moonfallMod" + Character.toUpperCase(id.charAt(0)) + id.substring(1);
  }

  public int defaultWeight() {
    return defaultWeight;
  }

  public boolean implemented() {
    return implemented;
  }

  /** Finds a modifier by id or enum name, ignoring case and underscores. */
  public static Optional<MoonfallModifier> parse(String text) {
    if (text == null) {
      return Optional.empty();
    }
    String wanted = text.replace("_", "").toLowerCase(Locale.ROOT);
    for (MoonfallModifier modifier : values()) {
      if (modifier.id.toLowerCase(Locale.ROOT).equals(wanted)
          || modifier.name().replace("_", "").toLowerCase(Locale.ROOT).equals(wanted)) {
        return Optional.of(modifier);
      }
    }
    return Optional.empty();
  }
}

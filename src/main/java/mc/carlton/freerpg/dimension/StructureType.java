package mc.carlton.freerpg.dimension;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Random;
import java.util.function.Function;

/**
 * Moonfall structures. Only the boss arena ({@link #MOON_ARENA}) is generated, built by code (see
 * {@link StructureBlueprints}) when a new chunk is created so it does not depend on the structure
 * file format of a Minecraft version.
 */
public enum StructureType {
  MOON_ARENA("moonArena", "Moon Arena", Mode.GROUND, 1,
      List.of("moonfall:shattered_moon_plains", "moonfall:ashen_shelf",
          "moonfall:starshard_fields", "moonfall:bonewash_dunes",
          "moonfall:frostveil_heights"),
      StructureBlueprints::moonArena);

  /** Where a structure stands. */
  public enum Mode {
    /** On the ground. */
    GROUND
  }

  private final String id;
  private final String displayName;
  private final Mode mode;
  private final int weight;
  private final List<String> biomes;
  private final Function<Random, Blueprint> generator;

  StructureType(String id, String displayName, Mode mode, int weight,
      List<String> biomes, Function<Random, Blueprint> generator) {
    this.id = id;
    this.displayName = displayName;
    this.mode = mode;
    this.weight = weight;
    this.biomes = biomes;
    this.generator = generator;
  }

  public String id() {
    return id;
  }

  public String displayName() {
    return displayName;
  }

  public Mode mode() {
    return mode;
  }

  /** Base weight when a structure is picked; 0 means never by chunk generation. */
  public int weight() {
    return weight;
  }

  /** The biomes this structure belongs to; empty means anywhere. */
  public List<String> biomes() {
    return biomes;
  }

  /** The lowest layer of the structure, relative to the ground (the same layout a file must follow). */
  public int originMinY() {
    return build(new Random(0)).minY();
  }

  public Blueprint build(Random random) {
    return generator == null ? new Blueprint() : generator.apply(random);
  }

  public static Optional<StructureType> parse(String text) {
    if (text == null) {
      return Optional.empty();
    }
    String wanted = text.replace("_", "").toLowerCase(Locale.ROOT);
    for (StructureType type : values()) {
      if (type.id.toLowerCase(Locale.ROOT).equals(wanted)
          || type.name().replace("_", "").toLowerCase(Locale.ROOT).equals(wanted)) {
        return Optional.of(type);
      }
    }
    return Optional.empty();
  }

  /**
   * Picks a structure for a place in this biome. Structures that belong to other biomes are never
   * picked. Returns empty when nothing fits.
   */
  public static Optional<StructureType> pick(String biome, Random random) {
    long total = 0;
    long[] weights = new long[values().length];
    for (StructureType type : values()) {
      if (type.weight <= 0) {
        continue;
      }
      long w = type.weight;
      if (!type.biomes.isEmpty()) {
        w = type.biomes.contains(biome) ? w : 0;
      }
      weights[type.ordinal()] = w;
      total += w;
    }
    if (total <= 0) {
      return Optional.empty();
    }
    long roll = (long) (random.nextDouble() * total);
    for (StructureType type : values()) {
      roll -= weights[type.ordinal()];
      if (roll < 0) {
        return Optional.of(type);
      }
    }
    return Optional.empty();
  }
}

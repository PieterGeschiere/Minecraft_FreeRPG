package mc.carlton.freerpg.dimension;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Random;
import java.util.function.Function;

/**
 * Moonfall structures: the boss arena ({@link #MOON_ARENA}, see {@link StructureBlueprints}) and small
 * ruins with loot in the biomes without arenas (see {@link RuinBlueprints}). They are built by code when a new chunk is created so it does not depend on the structure
 * file format of a Minecraft version.
 */
public enum StructureType {
  MOON_ARENA("moonArena", "Moon Arena", 1,
      List.of("moonfall:shattered_moon_plains", "moonfall:ashen_shelf",
          "moonfall:starshard_fields", "moonfall:bonewash_dunes",
          "moonfall:frostveil_heights"),
      StructureBlueprints::moonArena),
  RUINED_TOWER("ruinedTower", "Ruined Tower", 1, Biomes.RUINS, RuinBlueprints::tower),
  SHATTERED_GATE("shatteredGate", "Shattered Gate", 1, Biomes.RUINS, RuinBlueprints::gate),
  FALLEN_SHRINE("fallenShrine", "Fallen Shrine", 1, Biomes.RUINS, RuinBlueprints::shrine);

  /** In its own class because an enum constant cannot use a constant of the enum. */
  private static final class Biomes {
    static final List<String> RUINS = List.of("moonfall:chainfall_reach", "moonfall:cinder_rim",
        "moonfall:gloam_marsh", "moonfall:hushwood", "moonfall:moonwell_basin",
        "moonfall:pale_orchard", "moonfall:resin_deep", "moonfall:slowfall_drift",
        "moonfall:sunken_vaults", "moonfall:veilglass_fen");
  }

  private static final StructureSite.Rules ARENA_RULES =
      new StructureSite.Rules(15, 17, 7, 3, 5, 0.35, 0.10);
  private static final StructureSite.Rules RUIN_RULES =
      new StructureSite.Rules(6, 7, 4, 1, 3, 0.30, 0.05);

  private final String id;
  private final String displayName;
  private final int weight;
  private final List<String> biomes;
  private final Function<Random, Blueprint> generator;

  StructureType(String id, String displayName, int weight,
      List<String> biomes, Function<Random, Blueprint> generator) {
    this.id = id;
    this.displayName = displayName;
    this.weight = weight;
    this.biomes = biomes;
    this.generator = generator;
  }

  public String id() {
    return id;
  }

  /** Whether this is the boss arena (the others are small ruins with a chest). */
  public boolean isArena() {
    return this == MOON_ARENA;
  }

  StructureSite.Rules siteRules() {
    return isArena() ? ARENA_RULES : RUIN_RULES;
  }

  public String displayName() {
    return displayName;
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

  /** The structure as it is built in this biome: arenas use the stone of the land. */
  Blueprint build(Random random, String biome) {
    return isArena() ? StructureBlueprints.moonArena(random, ArenaStyle.of(biome)) : build(random);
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

package mc.carlton.freerpg.dimension;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Random;
import java.util.function.Function;

/**
 * The 16 Moonfall structures. They are built by code (see {@link StructureBlueprints}) when a new
 * chunk is created, so they do not depend on the structure file format of a Minecraft version.
 */
public enum StructureType {
  LANDING_ISLAND("landingIsland", "Landing Island", Mode.NONE, 0, 0, List.of(), null),
  BROKEN_ARCH("brokenArch", "Broken Arch", Mode.GROUND, 6, 0, List.of(), StructureBlueprints::brokenArch),
  OBELISK("obelisk", "Obelisk", Mode.GROUND, 4, 0, List.of("moonfall:ashen_shelf"),
      StructureBlueprints::obelisk),
  MOON_ARENA("moonArena", "Moon Arena", Mode.GROUND, 2, 0, List.of("moonfall:shattered_moon_plains"),
      StructureBlueprints::moonArena),
  CHAIN_TOWER("chainTower", "Chain Tower", Mode.GROUND, 3, 0, List.of("moonfall:chainfall_reach"),
      StructureBlueprints::chainTower),
  MOON_FORGE("moonForge", "Moon Forge", Mode.GROUND, 3, 0, List.of("moonfall:resin_deep"),
      StructureBlueprints::moonForge),
  FLOATING_RING_GATE("floatingRingGate", "Floating Ring Gate", Mode.AIR, 3, 0,
      List.of("moonfall:slowfall_drift"), StructureBlueprints::floatingRingGate),
  SKYSHIP_WRECK("skyshipWreck", "Skyship Wreck", Mode.GROUND, 3, 0,
      List.of("moonfall:slowfall_drift"), StructureBlueprints::skyshipWreck),
  FALLEN_MOON_FRAGMENT("fallenMoonFragment", "Fallen Moon Fragment", Mode.GROUND, 3, 0,
      List.of("moonfall:starshard_fields"), StructureBlueprints::fallenMoonFragment),
  STARFALL_CRATER("starfallCrater", "Starfall Crater", Mode.GROUND, 0, 0, List.of(),
      StructureBlueprints::starfallCrater),
  SUNKEN_VAULT("sunkenVault", "Sunken Vault", Mode.UNDERGROUND, 4, 16,
      List.of("moonfall:sunken_vaults"), StructureBlueprints::sunkenVault),
  SHARD_LOCK_VAULT("shardLockVault", "Shard Lock Vault", Mode.GROUND, 3, 0,
      List.of("moonfall:sunken_vaults", "moonfall:ashen_shelf"), StructureBlueprints::shardLockVault),
  RIBCAGE_COLOSSUS("ribcageColossus", "Ribcage Colossus", Mode.GROUND, 3, 0,
      List.of("moonfall:bonewash_dunes"), StructureBlueprints::ribcageColossus),
  MOON_OBSERVATORY("moonObservatory", "Moon Observatory", Mode.GROUND, 3, 0,
      List.of("moonfall:frostveil_heights"), StructureBlueprints::moonObservatory);

  /** Where a structure stands. */
  public enum Mode {
    /** Not placed by chunk generation. */
    NONE,
    /** On the ground. */
    GROUND,
    /** In the air above the ground. */
    AIR,
    /** Inside the ground, with a shaft up to the surface. */
    UNDERGROUND
  }

  private final String id;
  private final String displayName;
  private final Mode mode;
  private final int weight;
  private final int minDepth;
  private final List<String> biomes;
  private final Function<Random, Blueprint> generator;

  StructureType(String id, String displayName, Mode mode, int weight, int minDepth,
      List<String> biomes, Function<Random, Blueprint> generator) {
    this.id = id;
    this.displayName = displayName;
    this.mode = mode;
    this.weight = weight;
    this.minDepth = minDepth;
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

  /** For an underground structure: how much solid ground it needs below the surface. */
  public int minDepth() {
    return minDepth;
  }

  /** The biomes this structure belongs to; empty means anywhere. */
  public List<String> biomes() {
    return biomes;
  }

  /** The lowest layer of the structure, relative to the ground (the same layout a file must follow). */
  public int originMinY() {
    return build(new Random(0)).minY();
  }

  /** Whether this structure has a chest with the better loot. */
  public boolean rareChests() {
    return build(new Random(0)).markers().stream()
        .anyMatch(marker -> marker.kind() == Blueprint.MarkerKind.CHEST_RARE);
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
   * picked; one that belongs to this biome counts five times its base weight. Structures without a
   * biome (the broken arch) can appear anywhere. Returns empty when nothing fits.
   */
  public static Optional<StructureType> pick(String biome, Random random) {
    long total = 0;
    long[] weights = new long[values().length];
    for (StructureType type : values()) {
      if (type.mode == Mode.NONE || type.weight <= 0) {
        continue;
      }
      long w = type.weight;
      if (!type.biomes.isEmpty()) {
        w = type.biomes.contains(biome) ? w * 5 : 0;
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

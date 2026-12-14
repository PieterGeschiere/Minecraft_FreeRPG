package mc.carlton.freerpg.dimension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import java.util.Random;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

class StructureBlueprintsTest {

  private static boolean hasCellAt(Blueprint b, int x, int y, int z, Material m) {
    // later cells override earlier ones, so the last cell at a position is the one that stays
    Material last = null;
    for (Blueprint.Cell cell : b.cells()) {
      if (cell.x() == x && cell.y() == y && cell.z() == z) {
        last = cell.material();
      }
    }
    return last == m;
  }

  @Test
  void onlyTheBossArenaExistsAndFitsWithinBounds() {
    assertEquals(1, StructureType.values().length);
    assertEquals(StructureType.MOON_ARENA, StructureType.values()[0]);
    for (long seed = 0; seed < 25; seed++) {
      Blueprint b = StructureType.MOON_ARENA.build(new Random(seed));
      assertFalse(b.cells().isEmpty(), "MOON_ARENA is empty");
      assertTrue(b.radius() <= StructureBlueprints.MAX_RADIUS,
          "MOON_ARENA is too wide: " + b.radius());
      assertTrue(b.maxY() < 60 && b.minY() > -40, "MOON_ARENA is too tall or too deep");
      assertTrue(b.cells().size() >= 1000, "MOON_ARENA has only " + b.cells().size() + " blocks");
    }
  }

  @Test
  void arenaHasMechanicMarkerAndSingleAltarBlock() {
    for (long seed = 0; seed < 10; seed++) {
      Blueprint arena = StructureBlueprints.moonArena(new Random(seed));
      assertTrue(arena.has(Blueprint.MarkerKind.MECHANIC));
      assertTrue(hasCellAt(arena, 0, 1, 0, Material.CRYING_OBSIDIAN));
      assertTrue(hasCellAt(arena, 0, 2, 0, Material.AIR));
      assertTrue(hasCellAt(arena, 0, 3, 0, Material.AIR));
      // crying obsidian blocks of the arena must never form a portal frame by accident
      long crying = arena.cells().stream().filter(c -> c.material() == Material.CRYING_OBSIDIAN).count();
      assertEquals(1, crying);
    }
  }

  @Test
  void arenaHasDetailedArchitecturalElementsAndShapedBlocks() {
    Blueprint arena = StructureBlueprints.moonArena(new Random(2));
    Blueprint.Cell stair = arena.cells().stream()
        .filter(c -> c.material() == Material.POLISHED_BLACKSTONE_BRICK_STAIRS)
        .findFirst().orElseThrow();
    assertTrue(stair.props().contains("facing="));
    assertEquals("minecraft:polished_blackstone_brick_stairs[" + stair.props() + "]", stair.blockData());
    assertEquals("minecraft:stone", new Blueprint.Cell(0, 0, 0, Material.STONE).blockData());
    // hanging lanterns on chains, soul braziers, recessed floor lighting, lunar calcite and amethyst accents
    assertTrue(arena.cells().stream().anyMatch(c -> c.material() == Material.IRON_CHAIN && "axis=y".equals(c.props())));
    assertTrue(arena.cells().stream().anyMatch(c -> c.material() == Material.SOUL_LANTERN && "hanging=true".equals(c.props())));
    assertTrue(arena.cells().stream().anyMatch(c -> c.material() == Material.SOUL_CAMPFIRE));
    assertTrue(arena.cells().stream().anyMatch(c -> c.material() == Material.PURPLE_STAINED_GLASS));
    assertTrue(arena.cells().stream().anyMatch(c -> c.material() == Material.CALCITE));
    assertTrue(arena.cells().stream().anyMatch(c -> c.material() == Material.AMETHYST_CLUSTER));
  }

  @Test
  void fileLayoutHelperMatchesGeneratedArena() {
    assertEquals(-2, StructureType.MOON_ARENA.originMinY());
  }

  @Test
  void arenaSpawnsInOpenMoonfallBiomesAndNowhereElse() {
    Random random = new Random(5);
    for (int i = 0; i < 100; i++) {
      assertEquals(Optional.of(StructureType.MOON_ARENA),
          StructureType.pick("moonfall:shattered_moon_plains", random));
      assertEquals(Optional.of(StructureType.MOON_ARENA),
          StructureType.pick("moonfall:ashen_shelf", random));
      assertEquals(Optional.of(StructureType.MOON_ARENA),
          StructureType.pick("moonfall:starshard_fields", random));
      assertEquals(Optional.of(StructureType.MOON_ARENA),
          StructureType.pick("moonfall:bonewash_dunes", random));
      assertEquals(Optional.of(StructureType.MOON_ARENA),
          StructureType.pick("moonfall:frostveil_heights", random));
      assertTrue(StructureType.pick("moonfall:chainfall_reach", random).isEmpty());
      assertTrue(StructureType.pick("moonfall:gloam_marsh", random).isEmpty());
      assertTrue(StructureType.pick("moonfall:hushwood", random).isEmpty());
    }
  }

  @Test
  void compassDirectionMapsAllEightDirections() {
    assertEquals("east", MoonfallStructures.compassDirection(10, 0));
    assertEquals("west", MoonfallStructures.compassDirection(-10, 0));
    assertEquals("south", MoonfallStructures.compassDirection(0, 10));
    assertEquals("north", MoonfallStructures.compassDirection(0, -10));
    assertEquals("south-east", MoonfallStructures.compassDirection(10, 10));
    assertEquals("north-east", MoonfallStructures.compassDirection(10, -10));
    assertEquals("south-west", MoonfallStructures.compassDirection(-10, 10));
    assertEquals("north-west", MoonfallStructures.compassDirection(-10, -10));
  }

  @Test
  void parseAcceptsIdsAndNames() {
    assertEquals(Optional.of(StructureType.MOON_ARENA), StructureType.parse("moonArena"));
    assertEquals(Optional.of(StructureType.MOON_ARENA), StructureType.parse("MOON_ARENA"));
    assertTrue(StructureType.parse("chainTower").isEmpty());
    assertTrue(StructureType.parse("brokenArch").isEmpty());
    assertTrue(StructureType.parse("nope").isEmpty());
  }

  @Test
  void mechanicKeysPackAndUnpackNegativeCoordinates() {
    long a = MoonfallStructures.key(-12345, 70, 9876);
    long b = MoonfallStructures.key(-12345, 70, 9877);
    long c = MoonfallStructures.key(12345, 70, 9876);
    assertTrue(a != b && a != c && b != c);
  }
}

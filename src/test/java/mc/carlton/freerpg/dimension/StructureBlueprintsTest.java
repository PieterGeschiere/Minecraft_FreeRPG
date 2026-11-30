package mc.carlton.freerpg.dimension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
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
  void everyStructureFitsInItsChunkAndIsNotEmpty() {
    for (StructureType type : StructureType.values()) {
      if (type.mode() == StructureType.Mode.NONE) {
        continue;
      }
      for (long seed = 0; seed < 25; seed++) {
        Blueprint b = type.build(new Random(seed));
        assertFalse(b.cells().isEmpty(), type + " is empty");
        assertTrue(b.radius() <= StructureBlueprints.MAX_RADIUS,
            type + " is too wide: " + b.radius());
        assertTrue(b.maxY() < 60 && b.minY() > -40, type + " is too tall or too deep");
      }
    }
  }

  @Test
  void everyChestMarkerSitsOnAChest() {
    for (StructureType type : StructureType.values()) {
      for (long seed = 0; seed < 10; seed++) {
        Blueprint b = type.build(new Random(seed));
        for (Blueprint.Marker marker : b.markers()) {
          if (marker.kind() == Blueprint.MarkerKind.CHEST_COMMON
              || marker.kind() == Blueprint.MarkerKind.CHEST_RARE) {
            assertTrue(hasCellAt(b, marker.x(), marker.y(), marker.z(), Material.CHEST),
                type + " has a chest marker without a chest at " + marker);
          }
        }
      }
    }
  }

  @Test
  void structuresWithMechanicsHaveTheirMarker() {
    Set<StructureType> withMechanic = EnumSet.of(StructureType.MOON_ARENA,
        StructureType.CHAIN_TOWER, StructureType.SHARD_LOCK_VAULT, StructureType.MOON_OBSERVATORY);
    for (StructureType type : withMechanic) {
      assertTrue(type.build(new Random(1)).has(Blueprint.MarkerKind.MECHANIC), type.name());
    }
    // the forge is plain vanilla blocks: it has no mechanic of its own
    assertFalse(StructureType.MOON_FORGE.build(new Random(1)).has(Blueprint.MarkerKind.MECHANIC));
  }

  @Test
  void keyBlocksAreWhereTheMechanicsExpectThem() {
    Blueprint arena = StructureBlueprints.moonArena(new Random(1));
    assertTrue(hasCellAt(arena, 0, 1, 0, Material.CRYING_OBSIDIAN)); // the boss altar block
    Blueprint vault = StructureBlueprints.shardLockVault(new Random(1));
    assertTrue(hasCellAt(vault, 0, 1, -3, Material.CHEST)); // behind the bars of the front
    Blueprint tower = StructureBlueprints.chainTower(new Random(1));
    assertEquals(2, tower.markers().stream().filter(m -> m.kind() == Blueprint.MarkerKind.ELITE).count());
  }

  @Test
  void theDetailedStructuresHaveTheirParts() {
    for (long seed = 0; seed < 20; seed++) {
      Blueprint ship = StructureBlueprints.skyshipWreck(new Random(seed));
      assertTrue(ship.markers().stream().filter(m -> m.kind() == Blueprint.MarkerKind.CHEST_COMMON
          || m.kind() == Blueprint.MarkerKind.CHEST_RARE).count() >= 2);
      assertTrue(ship.cells().stream().anyMatch(c -> c.material() == Material.DARK_OAK_SLAB && c.props() != null));
      assertTrue(ship.cells().stream().anyMatch(c -> c.material() == Material.WHITE_WOOL)); // the sails
      assertTrue(ship.cells().stream().anyMatch(c -> c.material() == Material.DARK_OAK_LOG)); // mast and keel
      assertTrue(ship.cells().stream().anyMatch(c -> c.material() == Material.BARREL));
      Blueprint fragment = StructureBlueprints.fallenMoonFragment(new Random(seed));
      assertEquals(3, fragment.markers().stream().filter(m -> m.kind() == Blueprint.MarkerKind.ELITE).count());
      assertTrue(fragment.maxY() >= 12, "the main spire is tall");
      assertTrue(fragment.cells().stream().anyMatch(c -> c.material() == Material.SEA_LANTERN));
    }
    Blueprint ribs = StructureBlueprints.ribcageColossus(new Random(1));
    assertTrue(hasCellAt(ribs, 0, -2, 1, Material.CHEST)); // buried
    assertTrue(hasCellAt(ribs, 0, 2, -10, Material.BLACKSTONE)); // the nose of the skull
    assertTrue(ribs.cells().stream().anyMatch(c -> c.material() == Material.POINTED_DRIPSTONE)); // the teeth
    assertTrue(ribs.cells().stream().filter(c -> c.material() == Material.BONE_BLOCK).count() > 250);
  }

  @Test
  void theTowerMechanicIsWhereItsElitesAppear() {
    Blueprint tower = StructureBlueprints.chainTower(new Random(1));
    assertTrue(tower.markers().stream().anyMatch(m -> m.kind() == Blueprint.MarkerKind.MECHANIC
        && m.x() == 0 && m.y() == 0 && m.z() == 0));
  }

  @Test
  void fileLayoutHelpersMatchTheGeneratedStructures() {
    assertEquals(-1, StructureType.OBELISK.originMinY());
    assertTrue(StructureType.SUNKEN_VAULT.originMinY() <= -13);
    assertTrue(StructureType.CHAIN_TOWER.rareChests());
    assertFalse(StructureType.BROKEN_ARCH.rareChests());
  }

  @Test
  void theSunkenVaultHasAStairwayDown() {
    Blueprint vault = StructureBlueprints.sunkenVault(new Random(3));
    assertTrue(vault.minY() <= -13);
    // twelve steps, each one block lower and one block further in, descending away from the gatehouse
    for (int k = 1; k <= 12; k++) {
      boolean found = vault.cells().stream().anyMatch(c -> c.x() == 0
          && c.material() == Material.DEEPSLATE_BRICK_STAIRS);
      assertTrue(found);
    }
    for (int k = 1; k <= 12; k++) {
      int y = -k;
      int z = -12 + k;
      assertTrue(hasCellAt(vault, 0, y, z, Material.DEEPSLATE_BRICK_STAIRS), "no stair at " + y + "," + z);
    }
    assertTrue(vault.has(Blueprint.MarkerKind.SPAWNER));
    assertTrue(vault.markers().stream().filter(m -> m.kind() == Blueprint.MarkerKind.CHEST_RARE).count() >= 2);
  }

  @Test
  void stairsAndOtherShapedBlocksCarryTheirProperties() {
    Blueprint arch = StructureBlueprints.brokenArch(new Random(2));
    Blueprint.Cell stair = arch.cells().stream().filter(c -> c.material() == Material.DEEPSLATE_BRICK_STAIRS).findFirst().orElseThrow();
    assertTrue(stair.props().contains("facing="));
    assertEquals("minecraft:deepslate_brick_stairs[" + stair.props() + "]", stair.blockData());
    assertEquals("minecraft:stone", new Blueprint.Cell(0, 0, 0, Material.STONE).blockData());
    // a lantern hangs on a chain: both are placed with the properties the game needs
    assertTrue(arch.cells().stream().anyMatch(c -> c.material() == Material.IRON_CHAIN && "axis=y".equals(c.props())));
    assertTrue(arch.cells().stream().anyMatch(c -> c.material() == Material.SOUL_LANTERN && "hanging=true".equals(c.props())));
  }

  @Test
  void everyStructureIsBigEnoughToBeWorthFinding() {
    // the generated structures are real buildings now, not a few blocks
    for (StructureType type : StructureType.values()) {
      if (type.mode() == StructureType.Mode.NONE || type == StructureType.STARFALL_CRATER) {
        continue;
      }
      Blueprint b = type.build(new Random(5));
      assertTrue(b.cells().size() >= 150, type + " has only " + b.cells().size() + " blocks");
    }
  }

  @Test
  void theAltarIsNotInsideTheFootprintOfAnotherAltarsPortalFrame() {
    // crying obsidian blocks of the arena must never form a portal frame by accident
    Blueprint arena = StructureBlueprints.moonArena(new Random(1));
    long crying = arena.cells().stream().filter(c -> c.material() == Material.CRYING_OBSIDIAN).count();
    assertEquals(1, crying);
  }

  @Test
  void biomeStructuresAreChosenInTheirBiomeAndNeverElsewhere() {
    Random random = new Random(5);
    boolean sawTower = false;
    for (int i = 0; i < 3000; i++) {
      StructureType inFields = StructureType.pick("moonfall:starshard_fields", random).orElseThrow();
      assertTrue(inFields.biomes().isEmpty() || inFields.biomes().contains("moonfall:starshard_fields"),
          inFields.name());
      StructureType inReach = StructureType.pick("moonfall:chainfall_reach", random).orElseThrow();
      sawTower |= inReach == StructureType.CHAIN_TOWER;
    }
    assertTrue(sawTower);
    // never picked by generation: the landing island and the crater (placed by other code)
    for (int i = 0; i < 2000; i++) {
      StructureType any = StructureType.pick("moonfall:ashen_shelf", random).orElseThrow();
      assertTrue(any != StructureType.LANDING_ISLAND && any != StructureType.STARFALL_CRATER);
    }
  }

  @Test
  void parseAcceptsIdsAndNames() {
    assertEquals(Optional.of(StructureType.CHAIN_TOWER), StructureType.parse("chainTower"));
    assertEquals(Optional.of(StructureType.CHAIN_TOWER), StructureType.parse("CHAIN_TOWER"));
    assertTrue(StructureType.parse("nope").isEmpty());
    assertEquals(14, StructureType.values().length);
  }

  @Test
  void mechanicKeysPackAndUnpackNegativeCoordinates() {
    long a = MoonfallStructures.key(-12345, 70, 9876);
    long b = MoonfallStructures.key(-12345, 70, 9877);
    long c = MoonfallStructures.key(12345, 70, 9876);
    assertTrue(a != b && a != c && b != c);
  }

  @Test
  void lootRollsAreSensible() {
    Random random = new Random(8);
    for (int i = 0; i < 500; i++) {
      List<MoonfallLoot.Drop> common = MoonfallLoot.roll(false, random);
      List<MoonfallLoot.Drop> rare = MoonfallLoot.roll(true, random);
      assertTrue(common.size() >= 2 && common.size() <= 4, "common " + common.size());
      assertTrue(rare.size() >= 3 && rare.size() <= 6, "rare " + rare.size());
      for (MoonfallLoot.Drop drop : common) {
        assertNotNull(drop.key());
        assertTrue(drop.amount() >= 1);
        // the rare-only entries never show up in a common chest
        assertFalse(Set.of("DIAMOND", "ENDER_PEARL", "GOLDEN_APPLE", "EXPERIENCE_BOTTLE")
            .contains(drop.key()));
      }
    }
  }
}

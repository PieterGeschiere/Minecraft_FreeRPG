package mc.carlton.freerpg.dimension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

/** How the arenas and ruins look: nothing floats, doors are free, the land fits around them. */
class MoonfallLooksTest {

  private static final Set<Material> AIR = Set.of(Material.AIR);

  /** What stands in the end: later cells replace earlier ones. */
  private static Map<List<Integer>, Material> result(Blueprint b) {
    Map<List<Integer>, Material> blocks = new HashMap<>();
    for (Blueprint.Cell c : b.cells()) {
      blocks.put(List.of(c.x(), c.y(), c.z()), c.material());
    }
    blocks.values().removeIf(AIR::contains);
    return blocks;
  }

  private static void assertNothingFloats(Blueprint b, String name) {
    Map<List<Integer>, Material> blocks = result(b);
    Set<List<Integer>> seen = new HashSet<>();
    ArrayDeque<List<Integer>> open = new ArrayDeque<>();
    for (List<Integer> at : blocks.keySet()) {
      if (at.get(1) < 0) {
        seen.add(at);
        open.add(at);
      }
    }
    while (!open.isEmpty()) {
      List<Integer> at = open.poll();
      for (int[] d : new int[][] {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}}) {
        List<Integer> next = List.of(at.get(0) + d[0], at.get(1) + d[1], at.get(2) + d[2]);
        if (blocks.containsKey(next) && seen.add(next)) {
          open.add(next);
        }
      }
    }
    Set<List<Integer>> floating = new HashSet<>(blocks.keySet());
    floating.removeAll(seen);
    assertTrue(floating.isEmpty(), name + " has floating blocks at " + floating);
  }

  @Test
  void noPartOfAnArenaFloats() {
    for (ArenaStyle style : ArenaStyle.values()) {
      for (long seed = 0; seed < 40; seed++) {
        assertNothingFloats(StructureBlueprints.moonArena(new Random(seed), style), style + " " + seed);
      }
    }
  }

  @Test
  void noPartOfARuinFloats() {
    for (StructureType type : StructureType.values()) {
      for (long seed = 0; seed < 60; seed++) {
        assertNothingFloats(type.build(new Random(seed)), type + " " + seed);
      }
    }
  }

  @Test
  void everyArenaBiomeHasItsOwnStyleWithAnAltarThatCanBeRestored() {
    Set<ArenaStyle> styles = new HashSet<>();
    for (String biome : StructureType.MOON_ARENA.biomes()) {
      ArenaStyle style = ArenaStyle.of(biome);
      styles.add(style);
      Map<List<Integer>, Material> blocks = result(StructureType.MOON_ARENA.build(new Random(3), biome));
      assertEquals(Material.CRYING_OBSIDIAN, blocks.get(List.of(0, 1, 0)));
      // MoonfallStructures.restoreAltars knows the dais by this block
      assertEquals(Material.GILDED_BLACKSTONE, blocks.get(List.of(0, 0, 0)));
      assertNotEquals(style.brick, style.floor, biome);
      long lamps = blocks.values().stream().filter(m -> m == style.glass).count();
      assertEquals(16, lamps, biome);
      // boss fights must not slide or burn
      for (Map.Entry<List<Integer>, Material> e : blocks.entrySet()) {
        if (e.getKey().get(1) == -1) {
          assertFalse(e.getValue().name().endsWith("ICE") || e.getValue() == Material.MAGMA_BLOCK);
        }
      }
    }
    assertEquals(StructureType.MOON_ARENA.biomes().size(), styles.size());
    assertEquals(ArenaStyle.SHATTERED, ArenaStyle.of(null));
  }

  @Test
  void theTowerDoorIsFreeAndShowsTheChest() {
    for (long seed = 0; seed < 60; seed++) {
      Map<List<Integer>, Material> blocks = result(RuinBlueprints.tower(new Random(seed)));
      for (int z = -1; z <= 5; z++) {
        assertFalse(blocks.containsKey(List.of(0, 0, z)), "seed " + seed + " z " + z);
        assertFalse(blocks.containsKey(List.of(0, 1, z)), "seed " + seed + " z " + z);
      }
      assertEquals(Material.CHEST, blocks.get(List.of(0, 0, -2)));
    }
  }

  @Test
  void aTurnedStructureKeepsItsShape() {
    Blueprint b = new Blueprint().stair(0, 0, 4, Material.STONE_STAIRS, Blueprint.Dir.SOUTH, false)
        .chain(1, 0, 0, 2).mark(0, 0, -2, Blueprint.MarkerKind.CHEST);
    for (Blueprint.Dir front : Blueprint.Dir.values()) {
      Blueprint turned = b.turned(front);
      Blueprint.Cell stair = turned.cells().get(0);
      assertEquals(4 * front.dx, stair.x());
      assertEquals(4 * front.dz, stair.z());
      assertEquals("facing=" + front.id() + ",half=bottom", stair.props());
      assertEquals("axis=y", turned.cells().get(1).props());
      assertEquals(-2 * front.dx, turned.markers().get(0).x());
      assertEquals(-2 * front.dz, turned.markers().get(0).z());
    }
  }

  @Test
  void aRuinOpensTowardsTheLevelSide() {
    StructureSite.Rules rules = StructureType.RUINED_TOWER.siteRules();
    StructureSite flat = StructureSite.rate((x, z) -> 90, 0, 0, rules).orElseThrow();
    assertEquals(Blueprint.Dir.SOUTH, flat.easiestSide());
    StructureSite east = StructureSite.rate((x, z) -> x >= 5 ? 90 : z > 5 || z < -5 || x < -5 ? 93 : 90,
        0, 0, rules).orElseThrow();
    assertEquals(Blueprint.Dir.EAST, east.easiestSide());
  }

  @Test
  void theLandBecomesASlopeWithEvenPathsAtTheGates() {
    MoonfallLandscape.Shape arena = MoonfallLandscape.ARENA;
    for (int s = 15; s <= 24; s++) {
      for (int w = -2; w <= 2; w++) {
        // a stair climbs one block per step, so must the path
        assertEquals(s - 15, MoonfallLandscape.allowedStep(arena, s, w));
        assertEquals(s - 15, MoonfallLandscape.allowedStep(arena, w, -s));
      }
    }
    assertTrue(MoonfallLandscape.allowedStep(arena, 11, 11) <= 1);
    assertTrue(MoonfallLandscape.allowedStep(arena, 16, 16) >= 14);
    assertEquals(90, MoonfallLandscape.slope(90, 90, 0));
    assertEquals(93, MoonfallLandscape.slope(120, 90, 3));
    assertEquals(87, MoonfallLandscape.slope(70, 90, 3));
    assertEquals(91, MoonfallLandscape.slope(91, 90, 3));
  }

  @Test
  void foundationsOverTheVoidEndInAPoint() {
    int middle = MoonfallStructures.pointDepth(15, 0, 0);
    int rim = MoonfallStructures.pointDepth(15, 14, 0);
    assertTrue(middle >= 10 && middle <= 12, "middle " + middle);
    assertTrue(rim <= 4, "rim " + rim);
  }

  @Test
  void everythingChangedLiesInTheAreaThatIsChecked() {
    for (StructureType type : StructureType.values()) {
      assertTrue(MoonfallLandscape.shape(type).reach() + MoonfallStructures.SITE_REACH <= 33, type.id());
    }
  }

  @Test
  void onlyRealTrunksAreFelled() {
    assertTrue(MoonfallLandscape.isLog("CRIMSON_STEM") && MoonfallLandscape.isLog("MANGROVE_LOG"));
    assertFalse(MoonfallLandscape.isLog("BASALT") || MoonfallLandscape.isLog("BONE_BLOCK"));
    assertTrue(MoonfallLandscape.hangs("CAVE_VINES") && MoonfallLandscape.hangs("PALE_HANGING_MOSS"));
    assertFalse(MoonfallLandscape.hangs("IRON_CHAIN"));
  }

  @Test
  void blockPositionsRelativeToTheCentreHaveTheirOwnKeys() {
    Set<Long> keys = new HashSet<>();
    int blocks = 0;
    for (int x = -16; x <= 16; x++) {
      for (int y = -4; y <= 20; y++) {
        for (int z = -16; z <= 16; z++) {
          keys.add(MoonfallStructures.key(x, y, z));
          blocks++;
        }
      }
    }
    assertEquals(blocks, keys.size());
  }

  @Test
  void blocksWithStoredDataAreKnown() {
    assertTrue(MoonfallLandscape.hasData("SKELETON_SKULL") && MoonfallLandscape.hasData("SCULK_SENSOR"));
    assertFalse(MoonfallLandscape.hasData("SCULK") || MoonfallLandscape.hasData("STONE"));
  }

  @Test
  void theChosenLandingBelongsToOneSetting() {
    MoonfallLanding.Shrine setting = new MoonfallLanding.Shrine(0, 100, 0);
    MoonfallLanding.Shrine built = new MoonfallLanding.Shrine(-16, 163, 24);
    String saved = setting.format() + "=" + built.format();
    assertEquals(java.util.Optional.of(built), MoonfallLanding.chosen(saved, setting));
    // another landing.x starts a new search
    assertTrue(MoonfallLanding.chosen(saved, new MoonfallLanding.Shrine(5, 100, 0)).isEmpty());
    assertTrue(MoonfallLanding.chosen("", setting).isEmpty());
    assertTrue(MoonfallLanding.chosen("0;100;0=broken", setting).isEmpty());
    MoonfallState state = new MoonfallState();
    state.landing = saved;
    assertEquals(saved, MoonfallState.fromYaml(state.toYaml()).landing);
    assertEquals("", MoonfallState.fromYaml(new org.bukkit.configuration.file.YamlConfiguration()).landing);
  }

  @Test
  void theReturnPortalStandsInTheMiddle() {
    java.util.Map<List<Integer>, org.bukkit.Material> blocks = new java.util.HashMap<>();
    for (MoonfallLanding.Part part : MoonfallLanding.arch()) {
      assertEquals(null, blocks.put(List.of(part.dx(), part.dy(), part.dz()), part.material()));
    }
    blocks.forEach((at, material) ->
        assertEquals(material, blocks.get(List.of(-at.get(0), at.get(1), at.get(2))), "mirror of " + at));
    // the arch has a frame that the normal portal rules accept: an opening of 3 in a frame of 5
    PortalShape.Query query = new PortalShape.Query() {
      @Override
      public boolean frame(int x, int y, int z) {
        return blocks.get(List.of(x, y, z)) == org.bukkit.Material.CRYING_OBSIDIAN;
      }

      @Override
      public boolean empty(int x, int y, int z) {
        return !blocks.containsKey(List.of(x, y, z));
      }
    };
    PortalShape shape = MoonfallLanding.portalShape(0, 0, 0);
    assertEquals(3, shape.width());
    assertEquals(java.util.Optional.of(shape), PortalShape.find(query, 0, 2, -4, true));
    int left = blocks.entrySet().stream().filter(e -> e.getValue() == org.bukkit.Material.CRYING_OBSIDIAN)
        .mapToInt(e -> e.getKey().get(0)).min().orElseThrow();
    assertEquals(-2, left);
  }
}

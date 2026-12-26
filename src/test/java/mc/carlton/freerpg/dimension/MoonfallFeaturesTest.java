package mc.carlton.freerpg.dimension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

/** Building sites, ruins, loot, goals, the boss leash and the texts of Moonfall. */
class MoonfallFeaturesTest {

  private static final StructureSite.Rules ARENA = StructureType.MOON_ARENA.siteRules();

  @Test
  void flatLandIsAPerfectSite() {
    StructureSite site = StructureSite.rate((x, z) -> 90, 100, -50, ARENA).orElseThrow();
    assertEquals(90, site.base());
    assertEquals(0.0, site.badness());
    assertEquals(4, site.openGates());
  }

  @Test
  void aTowerInTheMiddleDoesNotLiftTheFloor() {
    StructureSite site = StructureSite.rate((x, z) -> Math.hypot(x, z) < 4 ? 130 : 90, 0, 0, ARENA)
        .orElseThrow();
    assertEquals(90, site.base());
  }

  @Test
  void roughLandAndIslandEdgesAreRefused() {
    assertTrue(StructureSite.rate((x, z) -> 90 + x * 2, 0, 0, ARENA).isEmpty(), "a steep hill");
    assertTrue(StructureSite.rate((x, z) -> x > 5 ? StructureSite.VOID : 90, 0, 0, ARENA).isEmpty(),
        "over the edge");
    assertTrue(StructureSite.rate((x, z) -> StructureSite.VOID, 0, 0, ARENA).isEmpty());
    // flat inside, but two gates open onto a cliff
    assertTrue(StructureSite.rate((x, z) -> Math.abs(x) > 15 ? 40 : 90, 0, 0, ARENA).isEmpty());
  }

  @Test
  void theSearchMovesAwayFromBadLand() {
    StructureSite.Land land = (x, z) -> x < -5 ? StructureSite.VOID : 90;
    assertTrue(StructureSite.rate(land, 0, 0, ARENA).isEmpty());
    StructureSite best = StructureSite.best(land, 0, 0, 8, ARENA).orElseThrow();
    assertTrue(best.x() > 0 && best.x() <= 8);
  }

  @Test
  void everyRuinHasOneChestThatOpensAndFits() {
    for (StructureType type : StructureType.values()) {
      if (type.isArena()) {
        continue;
      }
      for (long seed = 0; seed < 50; seed++) {
        Blueprint b = type.build(new Random(seed));
        assertTrue(b.radius() <= RuinBlueprints.MAX_RADIUS, type + " is too wide");
        assertEquals(1, b.markers().size());
        Blueprint.Marker chest = b.markers().get(0);
        assertEquals(Blueprint.MarkerKind.CHEST, chest.kind());
        Material at = null;
        Material above = null;
        for (Blueprint.Cell c : b.cells()) {
          if (c.x() == chest.x() && c.z() == chest.z()) {
            at = c.y() == chest.y() ? c.material() : at;
            above = c.y() == chest.y() + 1 ? c.material() : above;
          }
        }
        assertEquals(Material.CHEST, at, type + " seed " + seed);
        assertEquals(Material.AIR, above, type + " seed " + seed);
      }
    }
  }

  @Test
  void everyBiomeHasSomethingToFind() {
    for (String biome : MoonfallGoals.BIOMES) {
      assertTrue(StructureType.pick(biome, new Random(1)).isPresent(), biome);
    }
  }

  @Test
  void neighbouringChunksGetDifferentRuins() {
    Map<StructureType, Integer> counts = new java.util.EnumMap<>(StructureType.class);
    for (int cx = 0; cx < 30; cx++) {
      for (int cz = 0; cz < 30; cz++) {
        counts.merge(StructureType.pick("moonfall:hushwood",
            MoonfallStructures.typeRandom(777, cx, cz)).orElseThrow(), 1, Integer::sum);
      }
    }
    assertEquals(3, counts.size());
    assertTrue(counts.values().stream().allMatch(n -> n > 240 && n < 360), counts.toString());
  }

  @Test
  void theBiomeListMatchesTheDatapack() throws Exception {
    Set<String> found = new TreeSet<>();
    try (Stream<Path> files = Files.walk(Path.of("src/main/resources"))) {
      for (Path file : (Iterable<Path>) files.filter(f -> f.toString().replace('\\', '/')
          .matches(".*/moonfall/worldgen/biome/[^/]+\\.json"))::iterator) {
        found.add("moonfall:" + file.getFileName().toString().replace(".json", ""));
      }
    }
    assertEquals(found, new TreeSet<>(MoonfallGoals.BIOMES));
  }

  @Test
  void lootLinesAreCheckedAndPickedOnce() {
    assertEquals(Optional.of(new MoonfallLoot.Entry("BREAD", 10, 2, 5)),
        MoonfallLoot.parse("BREAD", " 10 2  5 "));
    for (String bad : new String[] {null, "", "1 2", "0 1 1", "5 3 2", "5 0 1", "5 1 65", "a b c"}) {
      assertTrue(MoonfallLoot.parse("BREAD", bad).isEmpty(), bad);
    }
    List<MoonfallLoot.Entry> all = MoonfallLoot.entries(Map.of());
    assertEquals(11, all.size());
    for (int seed = 0; seed < 50; seed++) {
      List<MoonfallLoot.Entry> picked = MoonfallLoot.pick(all, 5, new Random(seed));
      assertEquals(5, new HashSet<>(picked).size());
    }
    assertEquals(11, MoonfallLoot.pick(all, 99, new Random(1)).size());
  }

  @Test
  void theBundledLootListIsValid() throws Exception {
    YamlConfiguration yaml = YamlConfiguration.loadConfiguration(new InputStreamReader(
        getClass().getClassLoader().getResourceAsStream("moonfall.yml"), StandardCharsets.UTF_8));
    var loot = yaml.getConfigurationSection("structures.ruinLoot");
    for (String item : loot.getKeys(false)) {
      assertTrue(MoonfallLoot.parse(item, loot.getString(item)).isPresent(), item);
      assertTrue(Set.of("SHARD", "RESIN", "BOOK").contains(item)
          || Material.matchMaterial(item) != null, item);
    }
    for (MoonfallGoals.Goal goal : MoonfallGoals.Goal.values()) {
      assertEquals(goal.defaultExp, yaml.getInt("goals." + goal.id + ".exp", -1));
      assertEquals(goal.defaultTokens, yaml.getInt("goals." + goal.id + ".globalTokens", -1));
    }
  }

  @Test
  void theBossStaysNearItsAltar() {
    assertTrue(MoonfallBossRules.insideLeash(20, 0, 15, 28));
    assertFalse(MoonfallBossRules.insideLeash(20, 0, 25, 28));
    assertFalse(MoonfallBossRules.insideLeash(0, -13, 0, 28));
  }

  @Test
  void healthTheServerRefusesBecomesToughness() {
    assertEquals(1.0, MoonfallBossRules.damageTaken(500, 500));
    assertEquals(0.5, MoonfallBossRules.damageTaken(2048, 1024));
    assertEquals(1.0, MoonfallBossRules.damageTaken(500, 0));
  }

  @Test
  void shrinesSurviveSavingAndBadLinesAreSkipped() {
    MoonfallLanding.Shrine shrine = new MoonfallLanding.Shrine(-12, 128, 400);
    assertEquals(Optional.of(shrine), MoonfallLanding.Shrine.parse(shrine.format()));
    assertTrue(MoonfallLanding.Shrine.parse("1;2").isEmpty());
    assertTrue(MoonfallLanding.Shrine.parse("1;x;3").isEmpty());
  }

  @Test
  void namesArePutIntoWords() {
    assertEquals("Echo Shard", MoonfallText.item(Material.ECHO_SHARD));
    assertEquals("Gloam Marsh", MoonfallText.biome("moonfall:gloam_marsh"));
    assertTrue(MoonfallStructures.isTree("CRIMSON_STEM"));
    assertFalse(MoonfallStructures.isTree("BLACKSTONE"));
  }

  @Test
  void everyMoonfallTextExists() throws Exception {
    var english = YamlConfiguration.loadConfiguration(new InputStreamReader(
        getClass().getClassLoader().getResourceAsStream("languages.yml"), StandardCharsets.UTF_8))
        .getConfigurationSection("lang.enUs");
    Set<String> used = new TreeSet<>();
    Pattern key = Pattern.compile("\"@?(moonfall[A-Z][A-Za-z]*)\"");
    try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
      for (Path file : (Iterable<Path>) files.filter(f -> f.toString().endsWith(".java"))::iterator) {
        Matcher m = key.matcher(Files.readString(file));
        while (m.find()) {
          used.add(m.group(1));
        }
      }
    }
    used.removeAll(Set.of("moonfallDir", "moonfallMod")); // the start of a key
    used.add("moonfallQuietDayInfo");
    for (MoonfallModifier modifier : MoonfallModifier.values()) {
      used.add(modifier.textKey());
      used.add(modifier.textKey() + "Info");
    }
    for (int dx = -1; dx <= 1; dx++) {
      for (int dz = -1; dz <= 1; dz++) {
        if (dx != 0 || dz != 0) {
          used.add(MoonfallGameplay.directionKey(MoonfallStructures.compassDirection(dx, dz)));
        }
      }
    }
    used.removeIf(k -> english.getString(k) != null && !english.getString(k).isBlank());
    assertTrue(used.isEmpty(), "languages.yml (enUs) lacks " + used);
  }
}

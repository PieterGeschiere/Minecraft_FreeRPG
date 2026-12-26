package mc.carlton.freerpg.dimension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class MoonfallGameplayLogicTest {

  @Test
  void idlePlayerIsNotActiveAfterTheWindow() {
    MoonfallActivity activity = new MoonfallActivity(1200, 6.0);
    UUID id = UUID.randomUUID();
    assertTrue(activity.update(id, 0, 64, 0, 0)); // new players count
    assertTrue(activity.update(id, 0, 64, 0, 600)); // inside the window nothing changes
    assertFalse(activity.update(id, 1, 64, 1, 1200)); // stood still for a window
    assertFalse(activity.update(id, 1, 64, 1, 1500));
    assertTrue(activity.update(id, 30, 64, 1, 2400)); // moved again
  }

  @Test
  void afkFarmWithTinyJigglesStaysIdle() {
    MoonfallActivity activity = new MoonfallActivity(1200, 6.0);
    UUID id = UUID.randomUUID();
    activity.update(id, 0, 64, 0, 0);
    for (int window = 1; window <= 5; window++) {
      assertFalse(activity.update(id, window % 2 == 0 ? 1.5 : 0, 64, 0, window * 1200L));
    }
  }

  @Test
  void spawnCapAndWeightedTypes() {
    assertTrue(MoonfallSpawnRules.maySpawn(3, 12));
    assertFalse(MoonfallSpawnRules.maySpawn(12, 12));
    assertFalse(MoonfallSpawnRules.maySpawn(0, 0));
    Map<String, Integer> weights = new LinkedHashMap<>();
    weights.put("ZOMBIE", 9);
    weights.put("SPIDER", 0);
    weights.put("WITCH", 1);
    Random random = new Random(5);
    int zombies = 0;
    for (int i = 0; i < 2000; i++) {
      String type = MoonfallSpawnRules.pickType(weights, random);
      assertFalse("SPIDER".equals(type));
      if ("ZOMBIE".equals(type)) {
        zombies++;
      }
    }
    assertTrue(zombies > 1650 && zombies < 1950, "got " + zombies);
    assertNull(MoonfallSpawnRules.pickType(Map.of(), random));
  }

  @Test
  void spawnOffsetStaysInRing() {
    Random random = new Random(9);
    for (int i = 0; i < 500; i++) {
      double[] o = MoonfallSpawnRules.offset(random);
      double distance = Math.hypot(o[0], o[1]);
      assertTrue(distance >= MoonfallSpawnRules.MIN_DISTANCE - 1e-9
          && distance <= MoonfallSpawnRules.MAX_DISTANCE + 1e-9);
    }
  }

  @Test
  void shardDropsFollowChances() {
    Random random = new Random(2);
    assertEquals(0, MoonfallSpawnRules.shardCount(false, 0.0, 1.0, random));
    int total = 0;
    for (int i = 0; i < 1000; i++) {
      int count = MoonfallSpawnRules.shardCount(true, 0.0, 1.0, random);
      assertTrue(count == 1 || count == 2);
      total += count;
    }
    assertTrue(total > 1100 && total < 1400, "got " + total);
    assertTrue(MoonfallSpawnRules.roll(1.0, random));
    assertFalse(MoonfallSpawnRules.roll(0.0, random));
  }

  @Test
  void newConfigDefaults() throws Exception {
    MoonfallConfig.loadFrom(new YamlConfiguration());
    assertEquals(12, MoonfallConfig.mobCapPerPlayer());
    assertTrue(MoonfallConfig.mobWeights().containsKey("ZOMBIE"));
    assertEquals(0.12, MoonfallConfig.extraEliteChance());
    YamlConfiguration yaml = new YamlConfiguration();
    yaml.loadFromString("mobs:\n  types:\n    zombie: 2\n    spider: 0\ndrops:\n  shard:\n"
        + "    chance: 9\n");
    MoonfallConfig.loadFrom(yaml);
    assertEquals(Map.of("ZOMBIE", 2), MoonfallConfig.mobWeights());
    assertEquals(1.0, MoonfallConfig.shardChance());
    MoonfallConfig.loadFrom(new YamlConfiguration());
  }

  @Test
  void portalWaitsAndTravelsOnceUntilThePlayerStepsOut() {
    MoonfallPortals.Stay stay = MoonfallPortals.Stay.next(null, 100);
    assertFalse(stay.ready(80));
    for (long tick = 101; tick <= 180; tick++) {
      stay = MoonfallPortals.Stay.next(stay, tick);
    }
    assertTrue(stay.ready(80));
    stay = MoonfallPortals.Stay.next(new MoonfallPortals.Stay(stay.since(), stay.last(), true), 181);
    assertFalse(stay.ready(80)); // already travelled, still standing in it
    stay = MoonfallPortals.Stay.next(stay, 300); // stepped out and in again
    assertEquals(300, stay.since());
    assertFalse(stay.done());
  }

  @Test
  void shrineAreaCoversTheIslandAndTheAirAboveIt() {
    assertTrue(MoonfallLanding.inside(0, 0, 2)); // the arrival spot
    assertTrue(MoonfallLanding.inside(7, 1, 0));
    assertTrue(MoonfallLanding.inside(0, -6, 0));
    assertFalse(MoonfallLanding.inside(8, 0, 0));
    assertFalse(MoonfallLanding.inside(0, 10, 0));
    assertFalse(MoonfallLanding.inside(0, -7, 0));
  }
}

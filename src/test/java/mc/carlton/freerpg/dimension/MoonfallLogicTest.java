package mc.carlton.freerpg.dimension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class MoonfallLogicTest {

  private static Map<MoonfallModifier, Integer> weights(Object... pairs) {
    Map<MoonfallModifier, Integer> map = new EnumMap<>(MoonfallModifier.class);
    for (int i = 0; i < pairs.length; i += 2) {
      map.put((MoonfallModifier) pairs[i], (Integer) pairs[i + 1]);
    }
    return map;
  }

  @Test
  void neverRepeatsYesterdaysModifier() {
    Random random = new Random(7);
    Map<MoonfallModifier, Integer> pool = weights(MoonfallModifier.LOW_GRAVITY, 1,
        MoonfallModifier.GLASS_CANNON, 1, MoonfallModifier.HUNGRY_NIGHT, 1);
    MoonfallModifier previous = MoonfallModifier.LOW_GRAVITY;
    for (int i = 0; i < 500; i++) {
      MoonfallModifier next = MoonfallModifierPicker.pick(pool, previous, 0, random).orElseThrow();
      assertFalse(next == previous);
      previous = next;
    }
  }

  @Test
  void aloneModifierMayRepeat() {
    Map<MoonfallModifier, Integer> pool = weights(MoonfallModifier.LOW_GRAVITY, 3);
    assertEquals(Optional.of(MoonfallModifier.LOW_GRAVITY), MoonfallModifierPicker.pick(pool,
        MoonfallModifier.LOW_GRAVITY, 0, new Random(1)));
  }

  @Test
  void zeroWeightIsNeverPickedAndEmptyPoolGivesNone() {
    Map<MoonfallModifier, Integer> pool = weights(MoonfallModifier.LOW_GRAVITY, 0,
        MoonfallModifier.GLASS_CANNON, 2);
    for (int i = 0; i < 100; i++) {
      assertEquals(MoonfallModifier.GLASS_CANNON,
          MoonfallModifierPicker.pick(pool, null, 0, new Random(i)).orElseThrow());
    }
    assertTrue(MoonfallModifierPicker.pick(weights(), null, 0, new Random(1)).isEmpty());
  }

  @Test
  void noneChanceIsHonoured() {
    Map<MoonfallModifier, Integer> pool = weights(MoonfallModifier.LOW_GRAVITY, 1,
        MoonfallModifier.GLASS_CANNON, 1);
    assertTrue(MoonfallModifierPicker.pick(pool, null, 1.0, new Random(3)).isEmpty());
    assertTrue(MoonfallModifierPicker.pick(pool, null, 0.0, new Random(3)).isPresent());
  }

  @Test
  void weightsBiasThePick() {
    Map<MoonfallModifier, Integer> pool = weights(MoonfallModifier.LOW_GRAVITY, 9,
        MoonfallModifier.GLASS_CANNON, 1);
    Random random = new Random(11);
    int low = 0;
    for (int i = 0; i < 2000; i++) {
      if (MoonfallModifierPicker.pick(pool, null, 0, random).orElseThrow()
          == MoonfallModifier.LOW_GRAVITY) {
        low++;
      }
    }
    assertTrue(low > 1650 && low < 1950, "got " + low);
  }

  @Test
  void parseAcceptsIdAndEnumName() {
    assertEquals(Optional.of(MoonfallModifier.LOW_GRAVITY), MoonfallModifier.parse("lowGravity"));
    assertEquals(Optional.of(MoonfallModifier.LOW_GRAVITY), MoonfallModifier.parse("LOW_GRAVITY"));
    assertTrue(MoonfallModifier.parse("nope").isEmpty());
    assertTrue(MoonfallModifier.parse(null).isEmpty());
  }

  @Test
  void dayClockCountsFromOrigin() {
    assertEquals(0, MoonfallDayClock.dayIndex(500, 1000, 24000));
    assertEquals(0, MoonfallDayClock.dayIndex(1000 + 23999, 1000, 24000));
    assertEquals(1, MoonfallDayClock.dayIndex(1000 + 24000, 1000, 24000));
    assertEquals(24000, MoonfallDayClock.ticksLeft(1000, 1000, 24000));
    assertEquals(1, MoonfallDayClock.ticksLeft(1000 + 23999, 1000, 24000));
    assertEquals(24000, MoonfallDayClock.ticksLeft(1000 + 24000, 1000, 24000));
  }

  @Test
  void dayClockRejectsTinyLengthsAndStaleOrigins() {
    assertEquals(MoonfallDayClock.MIN_DAY_LENGTH, MoonfallDayClock.sanitizeLength(1));
    assertEquals(0, MoonfallDayClock.dayIndex(10, 0, 0) );
    assertFalse(MoonfallDayClock.originValid(100, -1));
    assertFalse(MoonfallDayClock.originValid(100, 500)); // the world is newer than the origin
    assertTrue(MoonfallDayClock.originValid(100, 100));
  }

  @Test
  void stateSurvivesRoundTrip() {
    MoonfallState state = new MoonfallState();
    state.modifier = MoonfallModifier.FOG_SURGE;
    state.modifierDay = 12;
    state.lastBossKillMillis = 99L;
    state.originTick = 4800;
    MoonfallState copy = MoonfallState.fromYaml(state.toYaml());
    assertEquals(MoonfallModifier.FOG_SURGE, copy.modifier);
    assertEquals(12, copy.modifierDay);
    assertEquals(4800, copy.originTick);
    assertEquals(99L, copy.lastBossKillMillis);
    MoonfallState none = MoonfallState.fromYaml(new MoonfallState().toYaml());
    assertEquals(null, none.modifier);
    assertEquals(-1, none.modifierDay);
  }

  @Test
  void strongerGravitySourceWinsAndScalesStayBounded() {
    assertEquals(-0.5, MoonfallGravity.strongest(-0.3, -0.5));
    assertEquals(-0.5, MoonfallGravity.strongest(0.0, -0.5));
    assertEquals(0.3, MoonfallGravity.scaledJump(-0.5), 1e-9);
    assertEquals(6.0, MoonfallGravity.scaledSafeFall(-0.5), 1e-9);
    assertTrue(MoonfallGravity.scaledSafeFall(-50) <= 20.0);
  }

  @Test
  void configDefaultsOnlyOfferImplementedModifiers() {
    MoonfallConfig.loadFrom(new YamlConfiguration());
    assertEquals(24000L, MoonfallConfig.dayLengthTicks());
    assertEquals(-0.5, MoonfallConfig.slowfallGravity());
    for (MoonfallModifier modifier : MoonfallConfig.modifierWeights().keySet()) {
      assertTrue(modifier.implemented());
    }
    assertFalse(MoonfallConfig.modifierWeights().isEmpty());
  }

  @Test
  void configOverridesAndClamps() throws Exception {
    YamlConfiguration yaml = new YamlConfiguration();
    yaml.loadFromString("dailyModifier:\n  dayLengthTicks: 5\n  noneChance: 7\n  pool:\n"
        + "    lowGravity:\n      enabled: false\n    glassCannon:\n      weight: 4\n"
        + "    titanNight:\n      weight: 9\nslowfall:\n  gravity: -5\nreset:\n  warnMinutes: []\n");
    MoonfallConfig.loadFrom(yaml);
    assertEquals(MoonfallDayClock.MIN_DAY_LENGTH, MoonfallConfig.dayLengthTicks());
    assertEquals(1.0, MoonfallConfig.noneChance());
    assertFalse(MoonfallConfig.modifierWeights().containsKey(MoonfallModifier.LOW_GRAVITY));
    assertEquals(4, MoonfallConfig.modifierWeights().get(MoonfallModifier.GLASS_CANNON));
    assertEquals(9, MoonfallConfig.modifierWeights().get(MoonfallModifier.TITAN_NIGHT));
    assertEquals(-0.9, MoonfallConfig.slowfallGravity());
    MoonfallConfig.loadFrom(new YamlConfiguration());
  }

  @Test
  void bundledConfigAndDatapackAreComplete() throws Exception {
    try (InputStream in = getClass().getResourceAsStream("/moonfall.yml")) {
      assertNotNull(in);
      YamlConfiguration yaml = YamlConfiguration.loadConfiguration(
          new java.io.InputStreamReader(in, StandardCharsets.UTF_8));
      MoonfallConfig.loadFrom(yaml);
      assertEquals(16, MoonfallConfig.modifierWeights().size());
      MoonfallConfig.loadFrom(new YamlConfiguration());
    }
    assertTrue(MoonfallManager.datapackFiles().size() > 100, "the datapack list is incomplete");
    for (String file : MoonfallManager.datapackFiles()) {
      try (InputStream in = getClass().getResourceAsStream("/moonfall-datapack/" + file)) {
        assertNotNull(in, "missing datapack file " + file);
        String text = new String(in.readAllBytes(), StandardCharsets.UTF_8).trim();
        assertTrue(text.startsWith("{") && text.endsWith("}"), file + " is not a JSON object");
      }
    }
  }
}

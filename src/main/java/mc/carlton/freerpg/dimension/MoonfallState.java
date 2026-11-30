package mc.carlton.freerpg.dimension;

import org.bukkit.configuration.file.YamlConfiguration;

/** What Moonfall remembers over a restart: the day's modifier, when day 0 began, the last boss kill. */
public final class MoonfallState {

  /** The saved modifier, or null for a day without one. */
  public MoonfallModifier modifier;
  /** The day number the modifier belongs to, or -1 when nothing was picked yet. */
  public long modifierDay = -1;
  /** The game time at which day 0 started, or -1 when unknown. */
  public long originTick = -1;
  /** When the boss was last killed (epoch millis); 0 when never. */
  public long lastBossKillMillis;

  public YamlConfiguration toYaml() {
    YamlConfiguration yaml = new YamlConfiguration();
    yaml.set("modifier", modifier == null ? "none" : modifier.id());
    yaml.set("modifierDay", modifierDay);
    yaml.set("originTick", originTick);
    yaml.set("lastBossKillMillis", lastBossKillMillis);
    return yaml;
  }

  public static MoonfallState fromYaml(YamlConfiguration yaml) {
    MoonfallState state = new MoonfallState();
    state.modifier = MoonfallModifier.parse(yaml.getString("modifier", "none")).orElse(null);
    state.modifierDay = yaml.getLong("modifierDay", -1L);
    state.originTick = yaml.getLong("originTick", -1L);
    state.lastBossKillMillis = Math.max(0L, yaml.getLong("lastBossKillMillis", 0L));
    return state;
  }
}

package mc.carlton.freerpg.worldevents;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/** Starts and stops the world event system, and answers the questions the rest of the plugin has. */
public final class WorldEvents {

  private WorldEvents() {
  }

  public static void initialize(Plugin plugin) {
    WorldEventConfig.load(plugin);
    WorldEventManager.register(new mc.carlton.freerpg.elites.BloodMoonEvent());
    WorldEventManager.register(new HarvestEvent());
    Bukkit.getPluginManager().registerEvents(new BonusDropListener(), plugin);
    Bukkit.getPluginManager().registerEvents(new HarvestFishListener(), plugin);
    WorldEventManager.register(new GoldRushEvent());
    Bukkit.getPluginManager().registerEvents(new GoldRushNoiseListener(), plugin);
    WorldEventManager.register(new EclipseEvent());
    Bukkit.getPluginManager().registerEvents(new EclipseSpawnListener(), plugin);
    WorldEventManager.register(new FishingFestivalEvent());
    Bukkit.getPluginManager().registerEvents(new FestivalListener(), plugin);
    WorldEventManager.register(new LumberjackEvent());
    WorldEventManager.register(new ForgeFeverEvent());
    WorldEventManager.register(new ScholarsMoonEvent());
    Bukkit.getPluginManager().registerEvents(new ScholarEnchantListener(), plugin);
    WorldEventManager.register(new AdventurersWindEvent());
    WorldEventManager.register(new TitanNightEvent());
    Bukkit.getPluginManager().registerEvents(new TitanSpawnListener(), plugin);
    Bukkit.getPluginManager().registerEvents(new TitanLootListener(), plugin);
    WorldEventManager.register(new MutatorNightEvent());
    Bukkit.getPluginManager().registerEvents(new MutatorMobListener(), plugin);
    Bukkit.getPluginManager().registerEvents(new MutatorCombatListener(), plugin);
    Bukkit.getPluginManager().registerEvents(new MutatorPlayerListener(), plugin);
    WorldEventManager.begin(plugin);
  }

  /** Re-reads worldevents.yml (a running event keeps running). */
  public static void reload(Plugin plugin) {
    WorldEventConfig.reload(plugin);
  }

  public static void shutdown() {
    WorldEventManager.shutdown();
  }

  public static boolean isActive(WorldEventType type, World world) {
    return WorldEventManager.isActive(type, world);
  }

  /** Whether this mob is a Double Trouble twin (twins give no exp, souls or loot). */
  public static boolean isTwin(org.bukkit.entity.Entity entity) {
    return EntityTags.has(entity, MutatorMobListener.TWIN_TAG);
  }

  /** How much the souls from kills are multiplied by the running event (1.0 when none). */
  public static double soulMultiplier(Player p) {
    if (mc.carlton.freerpg.dimension.MoonfallManager.isMoonfall(p.getWorld())) {
      return mc.carlton.freerpg.dimension.MoonfallEffects.soulMultiplier();
    }
    return WorldEventManager.current()
        .filter(event -> event.appliesTo(p.getWorld()))
        .map(event -> WorldEventManager.eventOf(event.type()).soulMultiplier())
        .orElse(1.0);
  }

  /** The extra double-smelt chance flame pick gets from the running event (0 when none). */
  public static double flamePickBonus(Player p) {
    if (mc.carlton.freerpg.dimension.MoonfallManager.isMoonfall(p.getWorld())) {
      return mc.carlton.freerpg.dimension.MoonfallEffects.flamePickBonus();
    }
    return WorldEventManager.current()
        .filter(event -> event.appliesTo(p.getWorld()))
        .map(event -> WorldEventManager.eventOf(event.type()).flamePickBonus())
        .orElse(0.0);
  }

  /** The exp multiplier of the running event for this player and skill (1.0 when none applies). */
  public static double xpMultiplier(Player p, String skillName) {
    if (mc.carlton.freerpg.dimension.MoonfallManager.isMoonfall(p.getWorld())) {
      return mc.carlton.freerpg.dimension.MoonfallEffects.xpMultiplier(skillName);
    }
    return WorldEventManager.current()
        .filter(event -> event.appliesTo(p.getWorld()))
        .map(event -> WorldEventManager.eventOf(event.type()).xpMultiplier(skillName))
        .orElse(1.0);
  }
}

package mc.carlton.freerpg.dimension;

import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.EntityToggleGlideEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerBedEnterEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

/**
 * Moonfall rules and cleanup. Low Gravity is removed whenever a player joins, leaves, dies, respawns
 * or changes world (the next beat gives it back if it still applies), which also cleans up after a
 * crash because attribute modifiers are saved with the player.
 */
public final class MoonfallListener implements Listener {

  @EventHandler
  void onJoin(PlayerJoinEvent e) {
    Player player = e.getPlayer();
    MoonfallGravity.remove(player);
    org.bukkit.Bukkit.getScheduler().runTask(
        mc.carlton.freerpg.FreeRPG.getPlugin(mc.carlton.freerpg.FreeRPG.class), () -> {
          if (player.isOnline()) {
            MoonfallManager.rescueIfClosed(player);
          }
        });
    if (MoonfallManager.world() == null && MoonfallConfig.enabled()
        && player.hasPermission("freerpg.moonfall.admin")) {
      player.sendMessage("§9[Moonfall] §cMoonfall is off: " + MoonfallManager.status());
    }
  }

  @EventHandler
  void onQuit(PlayerQuitEvent e) {
    MoonfallGravity.remove(e.getPlayer());
    MoonfallManager.forget(e.getPlayer());
    MoonfallProgress.save();
  }

  @EventHandler
  void onWorldChange(PlayerChangedWorldEvent e) {
    MoonfallGravity.remove(e.getPlayer());
  }

  /** The portal is the only way in: other teleports into Moonfall are refused (admins may). */
  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  void onTeleport(PlayerTeleportEvent e) {
    if (e.getTo() == null || e.getTo().getWorld() == null
        || !MoonfallManager.isMoonfall(e.getTo().getWorld())
        || (e.getFrom().getWorld() != null && MoonfallManager.isMoonfall(e.getFrom().getWorld()))
        || MoonfallManager.entryAllowed(e.getPlayer())
        || e.getPlayer().hasPermission("freerpg.moonfall.admin")) {
      return;
    }
    e.setCancelled(true);
    e.getPlayer().sendMessage("\u00a79[Moonfall] \u00a7fMoonfall can only be entered through a portal.");
  }

  @EventHandler
  void onDeath(PlayerDeathEvent e) {
    MoonfallGravity.remove(e.getEntity());
  }

  /** Deaths respawn at the normal spawn, never inside Moonfall. */
  @EventHandler(priority = EventPriority.HIGH)
  void onRespawn(PlayerRespawnEvent e) {
    MoonfallGravity.remove(e.getPlayer());
    if (e.getRespawnLocation().getWorld() != null
        && MoonfallManager.isMoonfall(e.getRespawnLocation().getWorld())) {
      e.setRespawnLocation(MoonfallManager.exitLocation(e.getPlayer()));
    }
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  void onHurt(EntityDamageEvent e) {
    if (e.getEntity() instanceof Player player && MoonfallManager.isMoonfall(player.getWorld())) {
      MoonfallManager.markHurt(player);
    }
  }

  /** Reduced healing: natural regeneration from food is weaker in Moonfall. */
  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  void onHeal(EntityRegainHealthEvent e) {
    if (e.getEntity() instanceof Player player && MoonfallManager.isMoonfall(player.getWorld())
        && (e.getRegainReason() == EntityRegainHealthEvent.RegainReason.SATIATED
        || e.getRegainReason() == EntityRegainHealthEvent.RegainReason.REGEN)) {
      e.setAmount(e.getAmount() * MoonfallConfig.healingMultiplier());
    }
  }

  @EventHandler(ignoreCancelled = true)
  void onBed(PlayerBedEnterEvent e) {
    if (MoonfallConfig.blockBeds() && MoonfallManager.isMoonfall(e.getPlayer().getWorld())) {
      e.setUseBed(org.bukkit.event.Event.Result.DENY);
      e.getPlayer().sendMessage("§9[Moonfall] §fYou cannot sleep here.");
    }
  }

  @EventHandler(ignoreCancelled = true)
  void onGlide(EntityToggleGlideEvent e) {
    if (!MoonfallConfig.elytraAllowed() && e.isGliding() && e.getEntity() instanceof Player player
        && MoonfallManager.isMoonfall(player.getWorld())
        && player.getGameMode() != GameMode.CREATIVE) {
      e.setCancelled(true);
    }
  }

  /** Glass Cannon: everybody hits harder (damage multiplier from the config). */
  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  void onDamage(EntityDamageByEntityEvent e) {
    if (MoonfallManager.currentModifier() != MoonfallModifier.GLASS_CANNON
        || !MoonfallManager.isMoonfall(e.getEntity().getWorld())) {
      return;
    }
    double multiplier = Math.max(1.0,
        MoonfallConfig.modifierNumber(MoonfallModifier.GLASS_CANNON, "multiplier", 1.5));
    e.setDamage(e.getDamage() * multiplier);
  }
}

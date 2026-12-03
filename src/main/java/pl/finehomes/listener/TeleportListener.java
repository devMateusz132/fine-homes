package pl.finehomes.listener;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import pl.finehomes.teleport.TeleportService;

/**
 * Anulowanie odliczania: ruch, obrażenia, śmierć, teleportacja innym sposobem.
 * Gdy nikt nie czeka na teleportację, każde zdarzenie kończy się na jednym sprawdzeniu.
 */
public final class TeleportListener implements Listener {

    private final TeleportService teleports;

    public TeleportListener(TeleportService teleports) {
        this.teleports = teleports;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        if (!teleports.hasPending() || !event.hasChangedPosition()) {
            return;
        }
        teleports.handleMove(event.getPlayer(), event.getTo());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        if (!teleports.hasPending()) {
            return;
        }
        teleports.handleMove(event.getPlayer(), event.getTo());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (teleports.hasPending() && event.getEntity() instanceof Player player) {
            teleports.handleDamage(player);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent event) {
        if (teleports.hasPending()) {
            teleports.cancel(event.getPlayer(), TeleportService.CancelReason.DIED);
        }
    }
}

package pl.finehomes.listener;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import pl.finehomes.FineHomesPlugin;
import pl.finehomes.model.KnownPlayer;

/**
 * Wejście i wyjście graczy: aktualizacja nicku w katalogu graczy (zmiana nicku nie wpływa
 * na domy ani udostępnienia, bo te są przypisane do UUID) oraz sprzątanie stanu po wyjściu.
 */
public final class PlayerConnectionListener implements Listener {

    private final FineHomesPlugin plugin;

    public PlayerConnectionListener(FineHomesPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        boolean changed = plugin.directory().observe(player.getUniqueId(), player.getName());
        if (changed) {
            plugin.debug().log(() -> "Zapamiętano nick " + player.getName() + " dla " + player.getUniqueId());
        }
        // Zapis ostatniej wizyty i nicku (asynchronicznie, błąd jest logowany przez warstwę bazy).
        plugin.storage().upsertPlayer(new KnownPlayer(player.getUniqueId(), player.getName(), System.currentTimeMillis()));
        plugin.teleportService().handleJoin(player);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        plugin.teleportService().handleQuit(player);
        plugin.confirmations().clear(player.getUniqueId());
        plugin.chatInput().clear(player.getUniqueId());
        plugin.teleportService().pruneCooldowns();
    }
}

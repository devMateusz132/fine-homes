package pl.finehomes.gui;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.scheduler.BukkitTask;
import pl.finehomes.FineHomesPlugin;
import pl.finehomes.home.HomeDescriptions;
import pl.finehomes.message.MessageKey;
import pl.finehomes.message.Placeholders;
import pl.finehomes.model.Home;
import pl.finehomes.permission.Permissions;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Wpisywanie danych z menu prosto na czacie: po kliknięciu "Zmień nazwę", "Zmień opis" albo
 * "Udostępnij" gracz wpisuje samą nazwę domu, opis lub nick, bez komendy. Wiadomość nie trafia na czat publiczny,
 * a akcja wykonuje się od razu. Oczekiwanie wygasa po {@link #TIMEOUT_TICKS} tickach.
 */
public final class ChatInputService implements Listener {

    /** Co gracz wpisuje na czacie. */
    public enum Kind {
        RENAME, DESCRIPTION, SHARE
    }

    private record Pending(Kind kind, UUID homeId, String homeName, BukkitTask timeout) { }

    private static final long TIMEOUT_TICKS = 60L * 20L;
    private static final Set<String> CANCEL_WORDS = Set.of("anuluj", "cancel");

    private final FineHomesPlugin plugin;
    private final Map<UUID, Pending> pending = new ConcurrentHashMap<>();

    public ChatInputService(FineHomesPlugin plugin) {
        this.plugin = plugin;
    }

    /** Czeka na wpis gracza na czacie i wysyła mu instrukcję. Poprzednie oczekiwanie zastępuje. */
    public void start(Player player, Home home, Kind kind) {
        UUID playerId = player.getUniqueId();
        BukkitTask[] task = new BukkitTask[1];
        task[0] = Bukkit.getScheduler().runTaskLater(plugin, () -> expire(playerId, task[0]), TIMEOUT_TICKS);
        Pending previous = pending.put(playerId, new Pending(kind, home.id(), home.name(), task[0]));
        if (previous != null) {
            previous.timeout().cancel();
        }
        MessageKey key = switch (kind) {
            case RENAME -> MessageKey.GUI_RENAME_INPUT;
            case DESCRIPTION -> MessageKey.GUI_DESCRIPTION_INPUT;
            case SHARE -> MessageKey.GUI_SHARE_INPUT;
        };
        plugin.messages().send(player, key, Placeholders.text("home", home.name()),
                Placeholders.text("seconds", TIMEOUT_TICKS / 20L), Placeholders.text("max", HomeDescriptions.MAX_LENGTH));
    }

    /** Usuwa oczekiwanie gracza (wyjście z serwera). */
    public void clear(UUID playerId) {
        Pending removed = pending.remove(playerId);
        if (removed != null) {
            removed.timeout().cancel();
        }
    }

    /** Usuwa wszystkie oczekiwania (wyłączanie pluginu). */
    public void clearAll() {
        pending.values().forEach(entry -> entry.timeout().cancel());
        pending.clear();
    }

    // Najniższy priorytet: przechwytujemy wiadomość, zanim zobaczą ją pluginy czatu.
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        Player player = event.getPlayer();
        Pending entry = pending.remove(player.getUniqueId());
        if (entry == null) {
            return;
        }
        event.setCancelled(true);
        String text = PlainTextComponentSerializer.plainText().serialize(event.message()).trim();
        // Zdarzenie czatu przychodzi poza głównym wątkiem - akcja wykonuje się na głównym.
        Bukkit.getScheduler().runTask(plugin, () -> {
            entry.timeout().cancel();
            if (player.isOnline()) {
                handle(player, entry, text);
            }
        });
    }

    private void expire(UUID playerId, BukkitTask task) {
        Pending entry = pending.get(playerId);
        if (entry == null || entry.timeout() != task || !pending.remove(playerId, entry)) {
            return;
        }
        Player player = Bukkit.getPlayer(playerId);
        if (player != null) {
            plugin.messages().send(player, MessageKey.GUI_INPUT_EXPIRED, Placeholders.text("home", entry.homeName()));
        }
    }

    private void handle(Player player, Pending entry, String text) {
        if (text.isEmpty() || CANCEL_WORDS.contains(text.toLowerCase(Locale.ROOT))) {
            plugin.messages().send(player, MessageKey.GUI_INPUT_CANCELLED);
            return;
        }
        Optional<Home> home = plugin.registry().byId(entry.homeId())
                .filter(found -> found.isOwnedBy(player.getUniqueId()));
        if (home.isEmpty()) {
            plugin.messages().send(player, MessageKey.HOME_NOT_FOUND, Placeholders.text("home", entry.homeName()));
            return;
        }
        // Uprawnienia sprawdzane ponownie - mogły się zmienić od kliknięcia w menu.
        switch (entry.kind()) {
            case RENAME -> {
                if (!player.hasPermission(Permissions.RENAME)) {
                    plugin.messages().send(player, MessageKey.NO_PERMISSION);
                    return;
                }
                plugin.actions().rename(player, home.get(), text, () -> { });
            }
            case DESCRIPTION -> {
                if (!player.hasPermission(Permissions.DESCRIPTION)) {
                    plugin.messages().send(player, MessageKey.NO_PERMISSION);
                    return;
                }
                plugin.actions().describe(player, home.get(), text, () -> { });
            }
            case SHARE -> {
                if (!player.hasPermission(Permissions.SHARE)) {
                    plugin.messages().send(player, MessageKey.NO_PERMISSION);
                    return;
                }
                plugin.actions().shareByName(player, home.get(), text, () -> { });
            }
        }
    }
}

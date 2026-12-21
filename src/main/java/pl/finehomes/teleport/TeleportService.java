package pl.finehomes.teleport;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.plugin.Plugin;
import pl.finehomes.config.PluginSettings;
import pl.finehomes.home.HomeRegistry;
import pl.finehomes.home.HomeResolver;
import pl.finehomes.home.PlayerDirectory;
import pl.finehomes.message.MessageKey;
import pl.finehomes.message.MessageService;
import pl.finehomes.message.Placeholders;
import pl.finehomes.model.Home;
import pl.finehomes.permission.Permissions;
import pl.finehomes.util.DebugLog;
import pl.finehomes.util.Locations;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Teleportacja do domów: odliczanie, anulowanie, ponowna weryfikacja dostępu,
 * bezpieczne miejsce i cooldown. Jeden gracz może mieć najwyżej jedną teleportację w toku.
 * Wszystkie metody wywołuje się z głównego wątku.
 */
public final class TeleportService {

    /** Powód anulowania odliczania. */
    public enum CancelReason { MOVED, DAMAGED, DIED, SHUTDOWN }

    private final Plugin plugin;
    private final HomeRegistry registry;
    private final PlayerDirectory directory;
    private final SafeLocationFinder finder;
    private final TeleportEffects effects;
    private final MessageService messages;
    private final Supplier<PluginSettings> settings;
    private final Executor mainThread;
    private final DebugLog debug;
    private final Logger logger;
    /** Jak długo czeka teleportacja przerwana wyjściem gracza (przy {@code cancel-on-quit: false}). */
    private static final long RESUME_WINDOW_MS = 10 * 60 * 1000L;

    private record ResumeEntry(UUID homeId, String homeName, HomeResolver.Access access, long expiresAt) {
    }

    private final CooldownTracker cooldowns = new CooldownTracker(System::currentTimeMillis);
    private final Map<UUID, PendingTeleport> pending = new HashMap<>();
    private final Map<UUID, ResumeEntry> resumeOnJoin = new HashMap<>();

    public TeleportService(Plugin plugin, HomeRegistry registry, PlayerDirectory directory, SafeLocationFinder finder,
                           TeleportEffects effects, MessageService messages, Supplier<PluginSettings> settings,
                           Executor mainThread, DebugLog debug) {
        this.plugin = plugin;
        this.registry = registry;
        this.directory = directory;
        this.finder = finder;
        this.effects = effects;
        this.messages = messages;
        this.settings = settings;
        this.mainThread = mainThread;
        this.debug = debug;
        this.logger = plugin.getLogger();
    }

    public boolean hasPending() {
        return !pending.isEmpty();
    }

    public boolean isTeleporting(UUID player) {
        return pending.containsKey(player);
    }

    /** Pozostały cooldown teleportacji w sekundach, 0 gdy brak. Bezpieczne z dowolnego wątku. */
    public long cooldownRemaining(UUID player) {
        return cooldowns.remainingSeconds(player);
    }

    /** Rozpoczyna teleportację do domu (z odliczaniem albo natychmiast przy uprawnieniu bypass). */
    public void request(Player player, Home home, HomeResolver.Access access) {
        UUID playerId = player.getUniqueId();
        if (pending.containsKey(playerId)) {
            messages.send(player, MessageKey.TELEPORT_ALREADY);
            return;
        }
        if (!player.hasPermission(Permissions.COOLDOWN_BYPASS)) {
            long remaining = cooldowns.remainingSeconds(playerId);
            if (remaining > 0) {
                messages.send(player, MessageKey.TELEPORT_COOLDOWN, Placeholders.text("seconds", remaining));
                return;
            }
        }
        PluginSettings current = settings.get();
        World world = Locations.resolveWorld(home.position());
        if (world == null) {
            messages.send(player, MessageKey.TELEPORT_WORLD_MISSING, Placeholders.text("world", home.position().worldName()));
            return;
        }
        if (!current.worlds().teleport().allows(world.getName())) {
            messages.send(player, MessageKey.TELEPORT_WORLD_BLOCKED, Placeholders.text("world", world.getName()));
            return;
        }
        int warmup = current.teleport().warmupSeconds();
        PendingTeleport teleport = new PendingTeleport(playerId, home.id(), home.name(), access, player.getLocation(), warmup);
        pending.put(playerId, teleport);
        if (warmup <= 0 || player.hasPermission(Permissions.TELEPORT_BYPASS)) {
            execute(player, teleport);
            return;
        }
        messages.send(player, MessageKey.TELEPORT_WARMUP,
                Placeholders.text("home", home.name()), Placeholders.text("seconds", warmup));
        effects.warmupStarted(player, teleport);
        teleport.task = Bukkit.getScheduler().runTaskTimer(plugin, () -> tick(teleport), 20L, 20L);
        debug.log(() -> player.getName() + " rozpoczął odliczanie do domu " + home.name() + " (" + warmup + " s)");
    }

    private void tick(PendingTeleport teleport) {
        Player player = Bukkit.getPlayer(teleport.playerId);
        if (player == null || pending.get(teleport.playerId) != teleport) {
            teleport.cancelTask();
            pending.remove(teleport.playerId, teleport);
            return;
        }
        // Zdarzenie ruchu nie przychodzi dla gracza w pojeździe (koń, łódka, wagonik),
        // dlatego pozycję sprawdzamy także co sekundę odliczania.
        PluginSettings.Teleport rules = settings.get().teleport();
        if (rules.cancelOnMove() && teleport.movedAway(player.getLocation(), rules.moveThreshold())) {
            cancel(player, CancelReason.MOVED);
            return;
        }
        teleport.remainingSeconds--;
        if (teleport.remainingSeconds <= 0) {
            execute(player, teleport);
            return;
        }
        effects.warmupTick(player, teleport);
    }

    private void execute(Player player, PendingTeleport teleport) {
        teleport.state = PendingTeleport.State.EXECUTING;
        teleport.cancelTask();
        effects.warmupEnded(player, teleport);

        Optional<Location> destination = verifiedDestination(player, teleport, true);
        if (destination.isEmpty()) {
            pending.remove(teleport.playerId, teleport);
            return;
        }
        PluginSettings.Safety safety = settings.get().safety();
        CompletableFuture<Location> target = safety.enabled()
                ? finder.find(destination.get(), safety)
                : CompletableFuture.completedFuture(destination.get());
        target.whenCompleteAsync((safe, error) -> {
            if (pending.get(teleport.playerId) != teleport) {
                return;
            }
            if (!player.isOnline()) {
                pending.remove(teleport.playerId, teleport);
                return;
            }
            if (error != null) {
                logger.log(Level.WARNING, "Błąd podczas szukania bezpiecznego miejsca dla " + player.getName(), error);
                fail(player, teleport, MessageKey.TELEPORT_FAILED);
                return;
            }
            if (safe == null) {
                fail(player, teleport, MessageKey.TELEPORT_UNSAFE);
                return;
            }
            // Ładowanie chunków mogło trwać - dom, dostęp i świat sprawdzamy jeszcze raz tuż przed teleportacją.
            if (player.isDead() || verifiedDestination(player, teleport, true).isEmpty()) {
                pending.remove(teleport.playerId, teleport);
                return;
            }
            teleportNow(player, teleport, safe);
        }, mainThread);
    }

    private void teleportNow(Player player, PendingTeleport teleport, Location target) {
        Location from = player.getLocation();
        player.teleportAsync(target, PlayerTeleportEvent.TeleportCause.PLUGIN).whenCompleteAsync((success, error) -> {
            pending.remove(teleport.playerId, teleport);
            if (!player.isOnline()) {
                return;
            }
            if (error != null || !Boolean.TRUE.equals(success)) {
                if (error != null) {
                    logger.log(Level.WARNING, "Teleportacja gracza " + player.getName() + " nie powiodła się", error);
                }
                messages.send(player, MessageKey.TELEPORT_FAILED);
                return;
            }
            if (!player.hasPermission(Permissions.COOLDOWN_BYPASS)) {
                cooldowns.start(teleport.playerId, settings.get().teleport().cooldownSeconds());
            }
            effects.arrived(player, from, target);
            Optional<Home> home = registry.byId(teleport.homeId);
            String homeName = home.map(Home::name).orElse(teleport.homeName);
            if (home.isPresent() && !home.get().isOwnedBy(teleport.playerId)) {
                messages.send(player, MessageKey.TELEPORT_SUCCESS_SHARED, Placeholders.text("home", homeName),
                        Placeholders.text("owner", directory.displayName(home.get().owner())));
            } else {
                messages.send(player, MessageKey.TELEPORT_SUCCESS, Placeholders.text("home", homeName));
            }
            debug.log(() -> player.getName() + " przeniesiony do domu " + homeName + " (" + target.getWorld().getName() + " "
                    + target.getBlockX() + " " + target.getBlockY() + " " + target.getBlockZ() + ")");
        }, mainThread);
    }

    /**
     * Ponownie sprawdza dom, dostęp i świat tuż przed teleportacją.
     *
     * @param notify czy wysłać graczowi komunikat o problemie
     */
    private Optional<Location> verifiedDestination(Player player, PendingTeleport teleport, boolean notify) {
        Optional<Home> home = registry.byId(teleport.homeId);
        if (home.isEmpty()) {
            notifyIf(notify, player, MessageKey.TELEPORT_HOME_GONE);
            return Optional.empty();
        }
        if (!hasAccess(player, home.get())) {
            notifyIf(notify, player, MessageKey.TELEPORT_NO_ACCESS);
            return Optional.empty();
        }
        World world = Locations.resolveWorld(home.get().position());
        if (world == null) {
            if (notify) {
                messages.send(player, MessageKey.TELEPORT_WORLD_MISSING, Placeholders.text("world", home.get().position().worldName()));
            }
            return Optional.empty();
        }
        if (!settings.get().worlds().teleport().allows(world.getName())) {
            if (notify) {
                messages.send(player, MessageKey.TELEPORT_WORLD_BLOCKED, Placeholders.text("world", world.getName()));
            }
            return Optional.empty();
        }
        return Optional.of(Locations.toLocation(world, home.get().position()));
    }

    private boolean hasAccess(Player player, Home home) {
        UUID playerId = player.getUniqueId();
        if (home.isOwnedBy(playerId)) {
            return true;
        }
        if (settings.get().sharing().enabled() && home.isSharedWith(playerId)) {
            return true;
        }
        return player.hasPermission(Permissions.ADMIN_TELEPORT);
    }

    private void notifyIf(boolean notify, Player player, MessageKey key) {
        if (notify) {
            messages.send(player, key);
        }
    }

    private void fail(Player player, PendingTeleport teleport, MessageKey key) {
        pending.remove(teleport.playerId, teleport);
        messages.send(player, key);
        PluginSettings.SoundEffect sound = settings.get().effects().cancelSound();
        if (sound.enabled()) {
            player.playSound(sound.sound());
        }
    }

    /** Anuluje odliczanie (nie dotyczy teleportacji, która już się wykonuje). */
    public void cancel(Player player, CancelReason reason) {
        PendingTeleport teleport = pending.get(player.getUniqueId());
        if (teleport == null || teleport.state != PendingTeleport.State.WARMUP) {
            return;
        }
        pending.remove(player.getUniqueId());
        teleport.cancelTask();
        effects.cancelled(player, teleport);
        MessageKey key = switch (reason) {
            case MOVED -> MessageKey.TELEPORT_CANCELLED_MOVE;
            case DAMAGED -> MessageKey.TELEPORT_CANCELLED_DAMAGE;
            case DIED, SHUTDOWN -> MessageKey.TELEPORT_CANCELLED_OTHER;
        };
        messages.send(player, key);
        debug.log(() -> "Anulowano teleportację gracza " + player.getName() + " (" + reason + ")");
    }

    /** Ruch lub teleportacja innym sposobem w trakcie odliczania. */
    public void handleMove(Player player, Location to) {
        PendingTeleport teleport = pending.get(player.getUniqueId());
        if (teleport == null || teleport.state != PendingTeleport.State.WARMUP) {
            return;
        }
        PluginSettings.Teleport rules = settings.get().teleport();
        if (rules.cancelOnMove() && teleport.movedAway(to, rules.moveThreshold())) {
            cancel(player, CancelReason.MOVED);
        }
    }

    public void handleDamage(Player player) {
        if (settings.get().teleport().cancelOnDamage()) {
            cancel(player, CancelReason.DAMAGED);
        }
    }

    /**
     * Wyjście gracza z serwera. Przy {@code teleport.cancel-on-quit: true} odliczanie jest anulowane.
     * Przy {@code false} teleportacja nie przepada: zostaje dokończona, gdy gracz wróci na serwer
     * w ciągu {@link #RESUME_WINDOW_MS} (teleportowanie w trakcie wychodzenia gracza nie jest bezpieczne).
     */
    public void handleQuit(Player player) {
        resumeOnJoin.values().removeIf(entry -> entry.expiresAt() < System.currentTimeMillis());
        PendingTeleport teleport = pending.remove(player.getUniqueId());
        if (teleport == null) {
            return;
        }
        teleport.cancelTask();
        effects.warmupEnded(player, teleport);
        if (settings.get().teleport().cancelOnQuit() || teleport.state != PendingTeleport.State.WARMUP) {
            return;
        }
        resumeOnJoin.put(teleport.playerId, new ResumeEntry(teleport.homeId, teleport.homeName, teleport.access,
                System.currentTimeMillis() + RESUME_WINDOW_MS));
        debug.log(() -> "Teleportacja gracza " + player.getName() + " zostanie dokończona po jego powrocie");
    }

    /** Powrót gracza: dokończenie teleportacji przerwanej wyjściem (gdy {@code cancel-on-quit: false}). */
    public void handleJoin(Player player) {
        ResumeEntry entry = resumeOnJoin.remove(player.getUniqueId());
        if (entry == null || entry.expiresAt() < System.currentTimeMillis()) {
            return;
        }
        // Chwila po wejściu, by klient zdążył wczytać świat.
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline() || pending.containsKey(player.getUniqueId())) {
                return;
            }
            PendingTeleport teleport = new PendingTeleport(player.getUniqueId(), entry.homeId(), entry.homeName(),
                    entry.access(), player.getLocation(), 0);
            pending.put(player.getUniqueId(), teleport);
            execute(player, teleport);
        }, 20L);
    }

    /** Anuluje wszystkie odliczania (wyłączanie pluginu). */
    public void shutdown() {
        for (PendingTeleport teleport : new ArrayList<>(pending.values())) {
            teleport.cancelTask();
            Player player = Bukkit.getPlayer(teleport.playerId);
            if (player != null) {
                effects.warmupEnded(player, teleport);
                if (teleport.state == PendingTeleport.State.WARMUP) {
                    messages.send(player, MessageKey.TELEPORT_CANCELLED_OTHER);
                }
            }
        }
        pending.clear();
        resumeOnJoin.clear();
        cooldowns.clear();
    }

    /** Porządkowanie po wyjściu gracza (cooldown zostaje, ale wygasłe wpisy są usuwane). */
    public void pruneCooldowns() {
        cooldowns.prune();
    }
}

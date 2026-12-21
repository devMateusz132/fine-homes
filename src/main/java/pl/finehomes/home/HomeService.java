package pl.finehomes.home;

import pl.finehomes.config.PluginSettings;
import pl.finehomes.model.Home;
import pl.finehomes.model.HomePosition;
import pl.finehomes.storage.HomeStorage;
import pl.finehomes.util.DebugLog;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * Zarządzanie domami: tworzenie, usuwanie, zmiana nazwy i opisu. Wszystkie metody wywołuje się
 * z głównego wątku; wynik (future) również kończy się na głównym wątku.
 */
public final class HomeService {

    private final HomeRegistry registry;
    private final HomeStorage storage;
    private final MutationRunner runner;
    private final Supplier<PluginSettings> settings;
    private final DebugLog debug;
    private final LongSupplier clock;

    public HomeService(HomeRegistry registry, HomeStorage storage, OwnerLocks locks, Executor mainThread,
                       Supplier<PluginSettings> settings, DebugLog debug, LongSupplier clock) {
        this.registry = registry;
        this.storage = storage;
        this.runner = new MutationRunner(locks, mainThread);
        this.settings = settings;
        this.debug = debug;
        this.clock = clock;
    }

    /**
     * Tworzy dom.
     *
     * @param limit limit domów właściciela ({@link HomeLimits#UNLIMITED} oznacza brak limitu)
     */
    public CompletableFuture<OperationResult<Home>> create(UUID owner, String name, HomePosition position, int limit) {
        PluginSettings current = settings.get();
        if (!current.limits().creationEnabled()) {
            return MutationRunner.fail(OperationStatus.CREATION_DISABLED);
        }
        OperationStatus nameStatus = HomeNameValidator.validate(name, current.names());
        if (nameStatus != OperationStatus.SUCCESS) {
            return MutationRunner.fail(nameStatus);
        }
        if (registry.find(owner, name).isPresent()) {
            return MutationRunner.fail(OperationStatus.NAME_TAKEN);
        }
        if (HomeLimits.isReached(registry.countOwnedBy(owner), limit)) {
            return MutationRunner.fail(OperationStatus.LIMIT_REACHED);
        }
        if (!runner.tryLock(owner)) {
            return MutationRunner.fail(OperationStatus.BUSY);
        }
        Home home = new Home(UUID.randomUUID(), owner, name, position, clock.getAsLong(), "", Set.of());
        return runner.afterWrite(owner, storage.insertHome(home), ignored -> {
            registry.put(home);
            debug.log(() -> "Utworzono dom " + home.name() + " (" + home.id() + ") gracza " + owner);
            return OperationResult.success(home);
        });
    }

    /** Usuwa dom razem ze wszystkimi jego udostępnieniami. Wynik zawiera liczbę usuniętych udostępnień. */
    public CompletableFuture<OperationResult<Home>> delete(Home home) {
        Optional<Home> current = registry.byId(home.id());
        if (current.isEmpty()) {
            return MutationRunner.fail(OperationStatus.NOT_FOUND);
        }
        if (!runner.tryLock(home.owner())) {
            return MutationRunner.fail(OperationStatus.BUSY);
        }
        Home deleted = current.get();
        return runner.afterWrite(home.owner(), storage.deleteHome(home.id()), removedShares -> {
            registry.remove(home.id());
            debug.log(() -> "Usunięto dom " + deleted.name() + " (" + deleted.id() + "), udostępnień: " + removedShares);
            return OperationResult.success(deleted, removedShares);
        });
    }

    /** Zmienia nazwę domu. Lokalizacja i udostępnienia pozostają bez zmian. */
    public CompletableFuture<OperationResult<Home>> rename(Home home, String newName) {
        Optional<Home> current = registry.byId(home.id());
        if (current.isEmpty()) {
            return MutationRunner.fail(OperationStatus.NOT_FOUND);
        }
        if (current.get().name().equals(newName)) {
            return MutationRunner.fail(OperationStatus.SAME_NAME);
        }
        OperationStatus nameStatus = HomeNameValidator.validate(newName, settings.get().names());
        if (nameStatus != OperationStatus.SUCCESS) {
            return MutationRunner.fail(nameStatus);
        }
        Optional<Home> conflict = registry.find(home.owner(), newName);
        if (conflict.isPresent() && !conflict.get().id().equals(home.id())) {
            return MutationRunner.fail(OperationStatus.NAME_TAKEN);
        }
        if (!runner.tryLock(home.owner())) {
            return MutationRunner.fail(OperationStatus.BUSY);
        }
        return runner.afterWrite(home.owner(), storage.renameHome(home.id(), newName), ignored -> {
            Optional<Home> latest = registry.byId(home.id());
            if (latest.isEmpty()) {
                return OperationResult.<Home>failure(OperationStatus.NOT_FOUND);
            }
            Home renamed = latest.get().withName(newName);
            registry.put(renamed);
            debug.log(() -> "Zmieniono nazwę domu " + home.id() + " na " + newName);
            return OperationResult.success(renamed);
        });
    }

    /**
     * Ustawia opis domu. Tekst jest normalizowany (spacje na brzegach i podwójne spacje),
     * a pusty opis albo {@link HomeDescriptions#CLEAR} usuwa dotychczasowy opis.
     */
    public CompletableFuture<OperationResult<Home>> describe(Home home, String rawDescription) {
        Optional<Home> current = registry.byId(home.id());
        if (current.isEmpty()) {
            return MutationRunner.fail(OperationStatus.NOT_FOUND);
        }
        String normalized = HomeDescriptions.normalize(rawDescription);
        String description = HomeDescriptions.CLEAR.equals(normalized) ? "" : normalized;
        if (current.get().description().equals(description)) {
            return MutationRunner.fail(OperationStatus.SAME_DESCRIPTION);
        }
        OperationStatus status = HomeDescriptions.validate(description);
        if (status != OperationStatus.SUCCESS) {
            return MutationRunner.fail(status);
        }
        if (!runner.tryLock(home.owner())) {
            return MutationRunner.fail(OperationStatus.BUSY);
        }
        return runner.afterWrite(home.owner(), storage.updateDescription(home.id(), description), ignored -> {
            Optional<Home> latest = registry.byId(home.id());
            if (latest.isEmpty()) {
                return OperationResult.<Home>failure(OperationStatus.NOT_FOUND);
            }
            Home described = latest.get().withDescription(description);
            registry.put(described);
            debug.log(() -> "Zmieniono opis domu " + home.id());
            return OperationResult.success(described);
        });
    }
}

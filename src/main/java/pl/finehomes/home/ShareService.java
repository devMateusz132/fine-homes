package pl.finehomes.home;

import pl.finehomes.config.PluginSettings;
import pl.finehomes.model.Home;
import pl.finehomes.storage.HomeStorage;
import pl.finehomes.util.DebugLog;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * Udostępnianie domów innym graczom. Dostęp jest przypisany do UUID odbiorcy,
 * więc zmiana nicku nie wpływa na udostępnienia. Tylko główny wątek.
 */
public final class ShareService {

    private final HomeRegistry registry;
    private final HomeStorage storage;
    private final MutationRunner runner;
    private final Supplier<PluginSettings> settings;
    private final DebugLog debug;
    private final LongSupplier clock;

    public ShareService(HomeRegistry registry, HomeStorage storage, OwnerLocks locks, Executor mainThread,
                        Supplier<PluginSettings> settings, DebugLog debug, LongSupplier clock) {
        this.registry = registry;
        this.storage = storage;
        this.runner = new MutationRunner(locks, mainThread);
        this.settings = settings;
        this.debug = debug;
        this.clock = clock;
    }

    public boolean sharingEnabled() {
        return settings.get().sharing().enabled();
    }

    /** Udostępnia dom graczowi {@code target}. */
    public CompletableFuture<OperationResult<Home>> share(Home home, UUID target) {
        PluginSettings.Sharing rules = settings.get().sharing();
        if (!rules.enabled()) {
            return MutationRunner.fail(OperationStatus.SHARING_DISABLED);
        }
        Optional<Home> current = registry.byId(home.id());
        if (current.isEmpty()) {
            return MutationRunner.fail(OperationStatus.NOT_FOUND);
        }
        if (current.get().owner().equals(target)) {
            return MutationRunner.fail(OperationStatus.SHARE_SELF);
        }
        if (current.get().isSharedWith(target)) {
            return MutationRunner.fail(OperationStatus.ALREADY_SHARED);
        }
        if (HomeLimits.isReached(current.get().sharedWith().size(), rules.maxRecipients())) {
            return MutationRunner.fail(OperationStatus.SHARE_LIMIT);
        }
        if (!runner.tryLock(home.owner())) {
            return MutationRunner.fail(OperationStatus.BUSY);
        }
        return runner.afterWrite(home.owner(), storage.addShare(home.id(), target, clock.getAsLong()), ignored -> {
            Optional<Home> latest = registry.byId(home.id());
            if (latest.isEmpty()) {
                return OperationResult.<Home>failure(OperationStatus.NOT_FOUND);
            }
            Home updated = latest.get().withShare(target);
            registry.put(updated);
            debug.log(() -> "Udostępniono dom " + updated.id() + " graczowi " + target);
            return OperationResult.success(updated);
        });
    }

    /**
     * Odbiera dostęp do domu. Działa także przy wyłączonym udostępnianiu,
     * aby właściciel mógł uporządkować stare udostępnienia.
     */
    public CompletableFuture<OperationResult<Home>> unshare(Home home, UUID target) {
        Optional<Home> current = registry.byId(home.id());
        if (current.isEmpty()) {
            return MutationRunner.fail(OperationStatus.NOT_FOUND);
        }
        if (!current.get().isSharedWith(target)) {
            return MutationRunner.fail(OperationStatus.NOT_SHARED);
        }
        if (!runner.tryLock(home.owner())) {
            return MutationRunner.fail(OperationStatus.BUSY);
        }
        return runner.afterWrite(home.owner(), storage.removeShare(home.id(), target), ignored -> {
            Optional<Home> latest = registry.byId(home.id());
            if (latest.isEmpty()) {
                return OperationResult.<Home>failure(OperationStatus.NOT_FOUND);
            }
            Home updated = latest.get().withoutShare(target);
            registry.put(updated);
            debug.log(() -> "Odebrano dostęp do domu " + updated.id() + " graczowi " + target);
            return OperationResult.success(updated);
        });
    }
}

package pl.finehomes.home;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pl.finehomes.StorageFixture;
import pl.finehomes.TestSupport;
import pl.finehomes.config.PluginSettings;
import pl.finehomes.model.Home;
import pl.finehomes.util.DebugLog;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShareServiceTest {

    @TempDir
    Path directory;

    private StorageFixture fixture;
    private HomeRegistry registry;
    private ShareService shares;
    private Home home;
    private final AtomicReference<PluginSettings> settings = new AtomicReference<>(TestSupport.defaultSettings());
    private final UUID steve = UUID.randomUUID();
    private final UUID alex = UUID.randomUUID();
    private final UUID notch = UUID.randomUUID();

    @BeforeEach
    void setUp() throws Exception {
        fixture = new StorageFixture(directory);
        registry = new HomeRegistry();
        OwnerLocks locks = new OwnerLocks();
        DebugLog debug = new DebugLog(StorageFixture.LOGGER);
        HomeService homes = new HomeService(registry, fixture.storage, locks, Runnable::run, settings::get, debug, () -> 1L);
        shares = new ShareService(registry, fixture.storage, locks, Runnable::run, settings::get, debug, () -> 2L);
        home = homes.create(steve, "Baza", TestSupport.position(), 3).join().value();
    }

    @AfterEach
    void tearDown() {
        fixture.close();
    }

    @Test
    void sharesAndUnsharesByUuid() throws Exception {
        OperationResult<Home> shared = shares.share(home, alex).join();
        assertTrue(shared.isSuccess());
        assertEquals(Set.of(alex), shared.value().sharedWith());
        assertEquals(List.of(shared.value()), registry.sharedWith(alex));

        OperationResult<Home> unshared = shares.unshare(shared.value(), alex).join();
        assertTrue(unshared.isSuccess());
        assertTrue(registry.sharedWith(alex).isEmpty());
        assertEquals(0, fixture.storage.loadAll().get().shareCount());
    }

    @Test
    void rejectsDuplicatesSelfAndMissing() {
        shares.share(home, alex).join();
        assertEquals(OperationStatus.ALREADY_SHARED, shares.share(home, alex).join().status());
        assertEquals(OperationStatus.SHARE_SELF, shares.share(home, steve).join().status());
        assertEquals(OperationStatus.NOT_SHARED, shares.unshare(home, notch).join().status());
    }

    @Test
    void respectsRecipientLimit() {
        settings.set(TestSupport.settingsWith(yaml -> yaml.set("sharing.max-recipients", 1)));
        assertTrue(shares.share(home, alex).join().isSuccess());
        assertEquals(OperationStatus.SHARE_LIMIT, shares.share(home, notch).join().status());
    }

    @Test
    void disabledSharingBlocksNewSharesButAllowsCleanup() {
        shares.share(home, alex).join();
        settings.set(TestSupport.settingsWith(yaml -> yaml.set("sharing.enabled", false)));
        assertEquals(OperationStatus.SHARING_DISABLED, shares.share(home, notch).join().status());
        assertTrue(shares.unshare(home, alex).join().isSuccess());
    }
}

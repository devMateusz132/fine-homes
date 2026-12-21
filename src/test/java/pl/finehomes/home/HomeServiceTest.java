package pl.finehomes.home;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pl.finehomes.StorageFixture;
import pl.finehomes.TestSupport;
import pl.finehomes.config.PluginSettings;
import pl.finehomes.model.Home;
import pl.finehomes.storage.StoredData;
import pl.finehomes.util.DebugLog;

import java.nio.file.Path;
import java.time.Duration;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HomeServiceTest {

    @TempDir
    Path directory;

    private StorageFixture fixture;
    private HomeRegistry registry;
    private HomeService homes;
    private ShareService shares;
    private final AtomicReference<PluginSettings> settings = new AtomicReference<>(TestSupport.defaultSettings());
    private final UUID steve = UUID.randomUUID();
    private final UUID alex = UUID.randomUUID();

    @BeforeEach
    void setUp() throws Exception {
        fixture = new StorageFixture(directory);
        registry = new HomeRegistry();
        OwnerLocks locks = new OwnerLocks();
        DebugLog debug = new DebugLog(StorageFixture.LOGGER);
        homes = new HomeService(registry, fixture.storage, locks, Runnable::run, settings::get, debug, () -> 42L);
        shares = new ShareService(registry, fixture.storage, locks, Runnable::run, settings::get, debug, () -> 43L);
    }

    @AfterEach
    void tearDown() {
        fixture.close();
    }

    private OperationResult<Home> create(UUID owner, String name, int limit) {
        return homes.create(owner, name, TestSupport.position(), limit).join();
    }

    @Test
    void createsHomeWithAllData() {
        OperationResult<Home> result = create(steve, "Baza", 3);
        assertTrue(result.isSuccess());
        Home home = result.value();
        assertEquals(steve, home.owner());
        assertEquals("Baza", home.name());
        assertEquals(TestSupport.position(), home.position());
        assertEquals(42L, home.createdAt());
        assertEquals(home, registry.find(steve, "baza").orElseThrow());
    }

    @Test
    void namesAreUniquePerOwnerIgnoringCase() {
        assertTrue(create(steve, "Baza", 3).isSuccess());
        assertEquals(OperationStatus.NAME_TAKEN, create(steve, "BAZA", 3).status());
        assertTrue(create(alex, "baza", 3).isSuccess());
    }

    @Test
    void enforcesLimitAndUnlimited() {
        assertTrue(create(steve, "a1", 2).isSuccess());
        assertTrue(create(steve, "a2", 2).isSuccess());
        assertEquals(OperationStatus.LIMIT_REACHED, create(steve, "a3", 2).status());
        assertTrue(create(steve, "a3", HomeLimits.UNLIMITED).isSuccess());
    }

    @Test
    void creationCanBeDisabled() {
        settings.set(TestSupport.settingsWith(yaml -> yaml.set("limits.creation-enabled", false)));
        assertEquals(OperationStatus.CREATION_DISABLED, create(steve, "Baza", 3).status());
    }

    @Test
    void validatesName() {
        assertEquals(OperationStatus.NAME_INVALID, create(steve, "zła nazwa", 3).status());
        assertEquals(OperationStatus.NAME_TOO_LONG, create(steve, "x".repeat(17), 3).status());
    }

    @Test
    void renameKeepsLocationAndShares() {
        Home home = create(steve, "Baza", 3).value();
        assertTrue(shares.share(home, alex).join().isSuccess());
        OperationResult<Home> renamed = homes.rename(registry.byId(home.id()).orElseThrow(), "Twierdza").join();
        assertTrue(renamed.isSuccess());
        assertEquals(home.position(), renamed.value().position());
        assertEquals(Set.of(alex), renamed.value().sharedWith());
        assertEquals("Twierdza", registry.sharedWith(alex).getFirst().name());
    }

    @Test
    void renameRejectsTakenAndSameName() {
        Home home = create(steve, "Baza", 3).value();
        create(steve, "Farma", 3);
        assertEquals(OperationStatus.NAME_TAKEN, homes.rename(home, "farma").join().status());
        assertEquals(OperationStatus.SAME_NAME, homes.rename(home, "Baza").join().status());
        assertTrue(homes.rename(home, "BAZA").join().isSuccess());
    }

    @Test
    void describeSetsNormalizesAndClears() throws Exception {
        Home home = create(steve, "Baza", 3).value();
        assertTrue(shares.share(home, alex).join().isSuccess());
        OperationResult<Home> described = homes.describe(registry.byId(home.id()).orElseThrow(),
                "  Farma   żelaza,  wejście od wschodu ").join();
        assertTrue(described.isSuccess());
        assertEquals("Farma żelaza, wejście od wschodu", described.value().description());
        assertEquals(Set.of(alex), described.value().sharedWith());
        assertEquals("Farma żelaza, wejście od wschodu", registry.sharedWith(alex).getFirst().description());
        assertEquals("Farma żelaza, wejście od wschodu", fixture.storage.loadAll().get().homes().getFirst().description());

        assertEquals(OperationStatus.SAME_DESCRIPTION,
                homes.describe(described.value(), "Farma żelaza, wejście od wschodu").join().status());
        OperationResult<Home> cleared = homes.describe(described.value(), HomeDescriptions.CLEAR).join();
        assertTrue(cleared.isSuccess());
        assertEquals("", cleared.value().description());
        assertEquals("", fixture.storage.loadAll().get().homes().getFirst().description());
    }

    @Test
    void describeValidatesText() {
        Home home = create(steve, "Baza", 3).value();
        assertEquals(OperationStatus.DESCRIPTION_TOO_LONG,
                homes.describe(home, "x".repeat(HomeDescriptions.MAX_LENGTH + 1)).join().status());
        assertEquals(OperationStatus.DESCRIPTION_INVALID, homes.describe(home, "zły\u0000opis").join().status());
        assertTrue(homes.describe(home, "<red>znaczniki zostają zwykłym tekstem").join().isSuccess());
        assertEquals("<red>znaczniki zostają zwykłym tekstem", registry.byId(home.id()).orElseThrow().description());
    }

    @Test
    void deleteRemovesSharesEverywhere() throws Exception {
        Home home = create(steve, "Baza", 3).value();
        shares.share(home, alex).join();
        OperationResult<Home> deleted = homes.delete(registry.byId(home.id()).orElseThrow()).join();
        assertTrue(deleted.isSuccess());
        assertEquals(1, deleted.count());
        assertTrue(registry.sharedWith(alex).isEmpty());

        StoredData stored = fixture.storage.loadAll().get();
        assertTrue(stored.homes().isEmpty());
        assertEquals(0, stored.shareCount());
    }

    @Test
    void dataSurvivesRestart() throws Exception {
        Home base = create(steve, "Baza", 3).value();
        shares.share(base, alex).join();
        homes.rename(registry.byId(base.id()).orElseThrow(), "Dom").join();
        fixture.close();

        try (StorageFixture reopened = new StorageFixture(directory)) {
            StoredData stored = reopened.storage.loadAll().get();
            assertEquals(1, stored.homes().size());
            Home loaded = stored.homes().getFirst();
            assertEquals(base.id(), loaded.id());
            assertEquals("Dom", loaded.name());
            assertEquals(Set.of(alex), loaded.sharedWith());
            assertEquals(base.position(), loaded.position());
            assertEquals(base.createdAt(), loaded.createdAt());
        }
        fixture = new StorageFixture(directory);
    }

    @Test
    void storageFailureDoesNotChangeMemory() {
        fixture.database.close(Duration.ofSeconds(5));
        assertEquals(OperationStatus.STORAGE_ERROR, create(steve, "Baza", 3).status());
        assertTrue(registry.find(steve, "Baza").isEmpty());
        // Blokada właściciela musi zostać zwolniona także po błędzie.
        assertEquals(OperationStatus.STORAGE_ERROR, create(steve, "Baza", 3).status());
    }
}

package pl.finehomes.storage;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pl.finehomes.StorageFixture;
import pl.finehomes.TestSupport;
import pl.finehomes.model.Home;
import pl.finehomes.model.KnownPlayer;
import pl.finehomes.util.DebugLog;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StorageTest {

    @TempDir
    Path directory;

    @Test
    void freshDatabaseGetsLatestSchema() throws Exception {
        StorageFixture fixture = new StorageFixture(directory);
        fixture.close();
        assertTrue(Files.exists(directory.resolve("homes.db")));
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + directory.resolve("homes.db"));
             Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery("PRAGMA user_version")) {
            rows.next();
            assertEquals(Migrations.latestVersion(), rows.getInt(1));
        }
    }

    @Test
    void newerSchemaIsRefusedAndLeftUntouched() throws Exception {
        Path file = directory.resolve("homes.db");
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + file);
             Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE future (x INTEGER)");
            statement.execute("PRAGMA user_version = 99");
        }
        DebugLog debug = new DebugLog(StorageFixture.LOGGER);
        Database database = new Database(file, StorageFixture.LOGGER, debug);
        try {
            assertThrows(StorageException.class, () -> database.open((connection, label) -> { }));
        } finally {
            database.close(java.time.Duration.ofSeconds(5));
        }
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + file);
             Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery("PRAGMA user_version")) {
            rows.next();
            assertEquals(99, rows.getInt(1));
        }
    }

    @Test
    void schemaV1IsMigratedWithBackupAndKeepsHomes() throws Exception {
        Path file = directory.resolve("homes.db");
        UUID homeId = UUID.randomUUID();
        UUID owner = UUID.randomUUID();
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + file);
             Statement statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE homes (
                        id TEXT PRIMARY KEY NOT NULL, owner_uuid TEXT NOT NULL, name TEXT NOT NULL,
                        name_lower TEXT NOT NULL, world_uuid TEXT NOT NULL, world_name TEXT NOT NULL,
                        x REAL NOT NULL, y REAL NOT NULL, z REAL NOT NULL, yaw REAL NOT NULL, pitch REAL NOT NULL,
                        created_at INTEGER NOT NULL, UNIQUE (owner_uuid, name_lower))""");
            statement.execute("""
                    CREATE TABLE home_shares (
                        home_id TEXT NOT NULL REFERENCES homes(id) ON DELETE CASCADE, target_uuid TEXT NOT NULL,
                        shared_at INTEGER NOT NULL, PRIMARY KEY (home_id, target_uuid))""");
            statement.execute("CREATE TABLE players (uuid TEXT PRIMARY KEY NOT NULL, name TEXT NOT NULL, "
                    + "name_lower TEXT NOT NULL, last_seen INTEGER NOT NULL)");
            statement.execute("INSERT INTO homes VALUES ('" + homeId + "', '" + owner + "', 'Baza', 'baza', '"
                    + TestSupport.OVERWORLD + "', 'world', 1, 2, 3, 0, 0, 5)");
            statement.execute("PRAGMA user_version = 1");
        }
        try (StorageFixture fixture = new StorageFixture(directory)) {
            Home home = fixture.storage.loadAll().get().homes().getFirst();
            assertEquals(homeId, home.id());
            assertEquals("Baza", home.name());
            assertEquals("", home.description());
            fixture.storage.updateDescription(homeId, "Opis po migracji").get();
            assertEquals("Opis po migracji", fixture.storage.loadAll().get().homes().getFirst().description());
        }
        try (Stream<Path> files = Files.list(directory.resolve("backups"))) {
            assertEquals(1, files.count(), "kopia bazy przed migracją");
        }
    }

    @Test
    void corruptedRowsAreSkippedNotDeleted() throws Exception {
        try (StorageFixture fixture = new StorageFixture(directory)) {
            fixture.storage.insertHome(TestSupport.home(UUID.randomUUID(), "Dobry")).get();
            fixture.database.submit("uszkodzenie", connection -> {
                try (Statement statement = connection.createStatement()) {
                    statement.execute("""
                            INSERT INTO homes (id, owner_uuid, name, name_lower, world_uuid, world_name, x, y, z, yaw, pitch, created_at)
                            VALUES ('zly-uuid', 'x', 'Zly', 'zly', 'y', 'world', 0, 0, 0, 0, 0, 0)""");
                }
                return null;
            }).get();
            StoredData data = fixture.storage.loadAll().get();
            assertEquals(1, data.homes().size());
            assertEquals(1, data.skippedRows());
            Integer rows = fixture.database.submit("liczba", connection -> {
                try (Statement statement = connection.createStatement();
                     ResultSet result = statement.executeQuery("SELECT COUNT(*) FROM homes")) {
                    result.next();
                    return result.getInt(1);
                }
            }).get();
            assertEquals(2, rows);
        }
    }

    @Test
    void playersKeepLatestName() throws Exception {
        UUID uuid = UUID.randomUUID();
        try (StorageFixture fixture = new StorageFixture(directory)) {
            fixture.storage.upsertPlayer(new KnownPlayer(uuid, "Stary", 1L)).get();
            fixture.storage.upsertPlayer(new KnownPlayer(uuid, "Nowy", 2L)).get();
            List<KnownPlayer> players = fixture.storage.loadAll().get().players();
            assertEquals(List.of(new KnownPlayer(uuid, "Nowy", 2L)), players);
        }
    }

    @Test
    void backupsAreCreatedAndRotated() throws Exception {
        try (StorageFixture fixture = new StorageFixture(directory)) {
            fixture.storage.insertHome(TestSupport.home(UUID.randomUUID(), "Baza")).get();
            fixture.backups.configure(false, 60, 2);
            for (int index = 0; index < 4; index++) {
                Path backup = fixture.backups.backupNow(true).get();
                assertTrue(Files.size(backup) > 0);
            }
            try (Stream<Path> files = Files.list(directory.resolve("backups"))) {
                assertEquals(2, files.count());
            }
        }
    }

    @Test
    void insertingDuplicateNameFailsInDatabase() throws Exception {
        UUID owner = UUID.randomUUID();
        try (StorageFixture fixture = new StorageFixture(directory)) {
            fixture.storage.insertHome(TestSupport.home(owner, "Baza")).get();
            Home duplicate = TestSupport.home(owner, "baza");
            Exception error = assertThrows(Exception.class, () -> fixture.storage.insertHome(duplicate).get());
            assertTrue(error.getCause() instanceof StorageException);
        }
    }
}

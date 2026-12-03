package pl.finehomes;

import pl.finehomes.storage.BackupService;
import pl.finehomes.storage.Database;
import pl.finehomes.storage.HomeStorage;
import pl.finehomes.storage.StorageException;
import pl.finehomes.util.DebugLog;

import java.nio.file.Path;
import java.time.Duration;
import java.util.logging.Logger;

/** Prawdziwa baza SQLite w katalogu tymczasowym testu. */
public final class StorageFixture implements AutoCloseable {

    public static final Logger LOGGER = Logger.getLogger("FineHomesTest");

    public final Database database;
    public final BackupService backups;
    public final HomeStorage storage;

    public StorageFixture(Path directory) throws StorageException {
        DebugLog debug = new DebugLog(LOGGER);
        database = new Database(directory.resolve("homes.db"), LOGGER, debug);
        backups = new BackupService(database, directory.resolve("backups"), LOGGER, debug);
        database.open(backups);
        storage = new HomeStorage(database, LOGGER);
    }

    @Override
    public void close() {
        backups.cancel();
        database.close(Duration.ofSeconds(10));
    }
}

package pl.finehomes.storage;

import pl.finehomes.util.DebugLog;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Stream;

/**
 * Kopie zapasowe bazy SQLite wykonywane poleceniem {@code VACUUM INTO}.
 *
 * <p>Kopia powstaje na wątku bazy danych, więc jest spójna i nie koliduje z zapisami.
 * Kopie automatyczne i ręczne podlegają rotacji (zostaje {@code keep} najnowszych),
 * kopie sprzed migracji schematu nie są nigdy usuwane automatycznie.</p>
 */
public final class BackupService implements Migrations.BackupHook {

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss-SSS");
    private static final String ROTATED_SUFFIX_AUTO = "-auto.db";
    private static final String ROTATED_SUFFIX_MANUAL = "-reczna.db";

    private final Database database;
    private final Path directory;
    private final Logger logger;
    private final DebugLog debug;
    private volatile int keep = 10;
    private ScheduledFuture<?> scheduled;

    public BackupService(Database database, Path directory, Logger logger, DebugLog debug) {
        this.database = database;
        this.directory = directory;
        this.logger = logger;
        this.debug = debug;
    }

    /** Ustawia (lub wyłącza) automatyczne kopie. Wywoływane przy starcie i po przeładowaniu konfiguracji. */
    public synchronized void configure(boolean enabled, int intervalMinutes, int keep) {
        this.keep = keep;
        if (scheduled != null) {
            scheduled.cancel(false);
            scheduled = null;
        }
        if (enabled) {
            scheduled = database.scheduleAtFixedRate(() -> backupNow(false), intervalMinutes, intervalMinutes, TimeUnit.MINUTES);
            debug.log(() -> "Automatyczne kopie bazy co " + intervalMinutes + " min, przechowywanych: " + keep);
        }
    }

    public synchronized void cancel() {
        if (scheduled != null) {
            scheduled.cancel(false);
            scheduled = null;
        }
    }

    /** Wykonuje kopię teraz. Future zwraca ścieżkę utworzonego pliku. */
    public CompletableFuture<Path> backupNow(boolean manual) {
        String suffix = manual ? ROTATED_SUFFIX_MANUAL : ROTATED_SUFFIX_AUTO;
        return database.submit("kopia zapasowa", connection -> {
            Path target = createBackup(connection, suffix);
            rotate(target);
            logger.info("Utworzono kopię zapasową bazy danych: " + target.getFileName());
            return target;
        });
    }

    @Override
    public void backup(Connection connection, String label) throws SQLException {
        Path target = createBackup(connection, "-" + label + ".db");
        logger.info("Utworzono kopię zapasową bazy przed migracją: " + target.getFileName());
    }

    private Path createBackup(Connection connection, String suffix) throws SQLException {
        try {
            Files.createDirectories(directory);
        } catch (IOException error) {
            throw new SQLException("Nie można utworzyć folderu kopii zapasowych " + directory, error);
        }
        String base = baseName() + "-" + LocalDateTime.now().format(STAMP);
        Path target = directory.resolve(base + suffix);
        for (int index = 2; Files.exists(target); index++) {
            target = directory.resolve(base + "_" + index + suffix);
        }
        try (PreparedStatement statement = connection.prepareStatement("VACUUM INTO ?")) {
            statement.setString(1, target.toAbsolutePath().toString());
            statement.execute();
        }
        return target;
    }

    /** Zostawia {@code keep} najnowszych kopii (według czasu utworzenia). Właśnie utworzona kopia zostaje zawsze. */
    private void rotate(Path newest) {
        int limit = keep;
        if (limit <= 0) {
            return;
        }
        String prefix = baseName() + "-";
        try (Stream<Path> files = Files.list(directory)) {
            List<Path> older = files
                    .filter(path -> {
                        String name = path.getFileName().toString();
                        return !path.equals(newest) && name.startsWith(prefix)
                                && (name.endsWith(ROTATED_SUFFIX_AUTO) || name.endsWith(ROTATED_SUFFIX_MANUAL));
                    })
                    .sorted(Comparator.comparing(BackupService::modifiedMillis).reversed()
                            .thenComparing(path -> path.getFileName().toString(), Comparator.reverseOrder()))
                    .toList();
            int keepOlder = Math.max(0, limit - 1);
            for (Path old : older.subList(Math.min(keepOlder, older.size()), older.size())) {
                Files.deleteIfExists(old);
                debug.log(() -> "Usunięto starą kopię zapasową " + old.getFileName());
            }
        } catch (IOException error) {
            logger.log(Level.WARNING, "Nie udało się usunąć starych kopii zapasowych", error);
        }
    }

    private static long modifiedMillis(Path path) {
        try {
            return Files.getLastModifiedTime(path).toMillis();
        } catch (IOException error) {
            return 0L;
        }
    }

    private String baseName() {
        String name = database.file().getFileName().toString();
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }
}

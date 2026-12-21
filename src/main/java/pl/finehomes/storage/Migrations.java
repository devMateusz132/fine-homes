package pl.finehomes.storage;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.logging.Logger;

/**
 * Migracje schematu bazy danych. Numer wersji schematu jest trzymany w {@code PRAGMA user_version}.
 *
 * <p>Zasady: migracje tylko dodają kolejne kroki (nigdy nie zmieniamy już wydanych),
 * każda migracja wykonuje się w transakcji, a przed migracją istniejącej bazy
 * powstaje kopia zapasowa. Baza z nowszym schematem niż obsługiwany nie jest ruszana.</p>
 */
public final class Migrations {

    /** Tworzy kopię zapasową bazy przed migracją. */
    @FunctionalInterface
    public interface BackupHook {
        void backup(Connection connection, String label) throws SQLException;
    }

    record Migration(int version, String description, List<String> statements) {
    }

    private static final List<Migration> MIGRATIONS = List.of(
            new Migration(1, "schemat początkowy (gracze, domy, udostępnienia)", List.of(
                    """
                    CREATE TABLE IF NOT EXISTS players (
                        uuid TEXT PRIMARY KEY NOT NULL,
                        name TEXT NOT NULL,
                        name_lower TEXT NOT NULL,
                        last_seen INTEGER NOT NULL
                    )""",
                    "CREATE INDEX IF NOT EXISTS idx_players_name_lower ON players(name_lower)",
                    """
                    CREATE TABLE IF NOT EXISTS homes (
                        id TEXT PRIMARY KEY NOT NULL,
                        owner_uuid TEXT NOT NULL,
                        name TEXT NOT NULL,
                        name_lower TEXT NOT NULL,
                        world_uuid TEXT NOT NULL,
                        world_name TEXT NOT NULL,
                        x REAL NOT NULL,
                        y REAL NOT NULL,
                        z REAL NOT NULL,
                        yaw REAL NOT NULL,
                        pitch REAL NOT NULL,
                        created_at INTEGER NOT NULL,
                        UNIQUE (owner_uuid, name_lower)
                    )""",
                    """
                    CREATE TABLE IF NOT EXISTS home_shares (
                        home_id TEXT NOT NULL REFERENCES homes(id) ON DELETE CASCADE,
                        target_uuid TEXT NOT NULL,
                        shared_at INTEGER NOT NULL,
                        PRIMARY KEY (home_id, target_uuid)
                    )""",
                    "CREATE INDEX IF NOT EXISTS idx_home_shares_target ON home_shares(target_uuid)"
            )),
            new Migration(2, "opis domu", List.of(
                    "ALTER TABLE homes ADD COLUMN description TEXT NOT NULL DEFAULT ''"
            ))
    );

    private Migrations() {
    }

    public static int latestVersion() {
        return MIGRATIONS.getLast().version();
    }

    static void migrate(Connection connection, Logger logger, BackupHook backupHook) throws SQLException, StorageException {
        int current = userVersion(connection);
        int latest = latestVersion();
        if (current > latest) {
            throw new StorageException("Baza danych ma schemat w wersji " + current
                    + ", a ta wersja Fine Homes obsługuje najwyżej wersję " + latest
                    + ". Zaktualizuj plugin. Dane nie zostały zmienione.");
        }
        if (current == latest) {
            return;
        }
        if (current > 0) {
            backupHook.backup(connection, "przed-migracja-v" + current);
        }
        for (Migration migration : MIGRATIONS) {
            if (migration.version() <= current) {
                continue;
            }
            Database.inTransaction(connection, conn -> {
                try (Statement statement = conn.createStatement()) {
                    for (String sql : migration.statements()) {
                        statement.execute(sql);
                    }
                    statement.execute("PRAGMA user_version = " + migration.version());
                }
                return null;
            });
            logger.info("Baza danych: zastosowano migrację v" + migration.version() + " (" + migration.description() + ")");
        }
    }

    static int userVersion(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("PRAGMA user_version")) {
            return result.next() ? result.getInt(1) : 0;
        }
    }
}

package pl.finehomes.storage;

import pl.finehomes.model.Home;
import pl.finehomes.model.HomeNames;
import pl.finehomes.model.HomePosition;
import pl.finehomes.model.KnownPlayer;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Logger;

/**
 * Operacje na tabelach domów, udostępnień i graczy. Każda metoda zwraca future,
 * które kończy się dopiero po trwałym zapisie (albo z błędem {@link StorageException}).
 */
public final class HomeStorage {

    private final Database database;
    private final Logger logger;

    public HomeStorage(Database database, Logger logger) {
        this.database = database;
        this.logger = logger;
    }

    /** Wczytuje wszystkie domy, udostępnienia i znanych graczy. Uszkodzone wiersze są pomijane, nie usuwane. */
    public CompletableFuture<StoredData> loadAll() {
        return database.submit("wczytanie danych", connection -> {
            int skipped = 0;
            Map<UUID, Set<UUID>> shares = new HashMap<>();
            int shareCount = 0;
            try (Statement statement = connection.createStatement();
                 ResultSet rows = statement.executeQuery("SELECT home_id, target_uuid FROM home_shares")) {
                while (rows.next()) {
                    UUID homeId = parseUuid(rows.getString(1));
                    UUID target = parseUuid(rows.getString(2));
                    if (homeId == null || target == null) {
                        skipped++;
                        logger.warning("Pominięto uszkodzony wiersz udostępnienia: " + rows.getString(1) + " -> " + rows.getString(2));
                        continue;
                    }
                    shares.computeIfAbsent(homeId, key -> new HashSet<>()).add(target);
                    shareCount++;
                }
            }

            List<Home> homes = new ArrayList<>();
            try (Statement statement = connection.createStatement();
                 ResultSet rows = statement.executeQuery("""
                         SELECT id, owner_uuid, name, world_uuid, world_name, x, y, z, yaw, pitch, created_at, description
                         FROM homes""")) {
                while (rows.next()) {
                    String rawId = rows.getString(1);
                    try {
                        UUID id = UUID.fromString(rawId);
                        UUID owner = UUID.fromString(rows.getString(2));
                        HomePosition position = new HomePosition(
                                UUID.fromString(rows.getString(4)), rows.getString(5),
                                rows.getDouble(6), rows.getDouble(7), rows.getDouble(8),
                                rows.getFloat(9), rows.getFloat(10));
                        homes.add(new Home(id, owner, rows.getString(3), position, rows.getLong(11),
                                rows.getString(12), shares.getOrDefault(id, Set.of())));
                    } catch (IllegalArgumentException | NullPointerException error) {
                        skipped++;
                        logger.warning("Pominięto uszkodzony wiersz domu (id " + rawId + "): " + error.getMessage()
                                + ". Wiersz pozostaje w bazie bez zmian.");
                    }
                }
            }

            List<KnownPlayer> players = new ArrayList<>();
            try (Statement statement = connection.createStatement();
                 ResultSet rows = statement.executeQuery("SELECT uuid, name, last_seen FROM players ORDER BY last_seen ASC")) {
                while (rows.next()) {
                    UUID uuid = parseUuid(rows.getString(1));
                    String name = rows.getString(2);
                    if (uuid == null || name == null) {
                        skipped++;
                        continue;
                    }
                    players.add(new KnownPlayer(uuid, name, rows.getLong(3)));
                }
            }
            return new StoredData(homes, players, shareCount, skipped);
        });
    }

    public CompletableFuture<Void> insertHome(Home home) {
        return database.submit("utworzenie domu " + home.name(), connection -> Database.inTransaction(connection, conn -> {
            try (PreparedStatement statement = conn.prepareStatement("""
                    INSERT INTO homes (id, owner_uuid, name, name_lower, world_uuid, world_name, x, y, z, yaw, pitch,
                                       created_at, description)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""")) {
                HomePosition position = home.position();
                statement.setString(1, home.id().toString());
                statement.setString(2, home.owner().toString());
                statement.setString(3, home.name());
                statement.setString(4, home.key());
                statement.setString(5, position.worldId().toString());
                statement.setString(6, position.worldName());
                statement.setDouble(7, position.x());
                statement.setDouble(8, position.y());
                statement.setDouble(9, position.z());
                statement.setFloat(10, position.yaw());
                statement.setFloat(11, position.pitch());
                statement.setLong(12, home.createdAt());
                statement.setString(13, home.description());
                statement.executeUpdate();
            }
            for (UUID target : home.sharedWith()) {
                insertShare(conn, home.id(), target, home.createdAt());
            }
            return null;
        }));
    }

    /** Usuwa dom. Udostępnienia znikają automatycznie (klucz obcy ON DELETE CASCADE). */
    public CompletableFuture<Integer> deleteHome(UUID homeId) {
        return database.submit("usunięcie domu " + homeId, connection -> Database.inTransaction(connection, conn -> {
            int removedShares;
            try (PreparedStatement count = conn.prepareStatement("SELECT COUNT(*) FROM home_shares WHERE home_id = ?")) {
                count.setString(1, homeId.toString());
                try (ResultSet rows = count.executeQuery()) {
                    removedShares = rows.next() ? rows.getInt(1) : 0;
                }
            }
            try (PreparedStatement statement = conn.prepareStatement("DELETE FROM homes WHERE id = ?")) {
                statement.setString(1, homeId.toString());
                if (statement.executeUpdate() == 0) {
                    logger.warning("Dom " + homeId + " nie istniał już w bazie danych podczas usuwania");
                }
            }
            return removedShares;
        }));
    }

    public CompletableFuture<Void> renameHome(UUID homeId, String newName) {
        return database.submit("zmiana nazwy domu " + homeId, connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "UPDATE homes SET name = ?, name_lower = ? WHERE id = ?")) {
                statement.setString(1, newName);
                statement.setString(2, HomeNames.key(newName));
                statement.setString(3, homeId.toString());
                if (statement.executeUpdate() == 0) {
                    throw new SQLException("Dom " + homeId + " nie istnieje w bazie danych");
                }
            }
            return null;
        });
    }

    /** Ustawia opis domu. Pusty tekst usuwa opis. */
    public CompletableFuture<Void> updateDescription(UUID homeId, String description) {
        return database.submit("zmiana opisu domu " + homeId, connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "UPDATE homes SET description = ? WHERE id = ?")) {
                statement.setString(1, description);
                statement.setString(2, homeId.toString());
                if (statement.executeUpdate() == 0) {
                    throw new SQLException("Dom " + homeId + " nie istnieje w bazie danych");
                }
            }
            return null;
        });
    }

    public CompletableFuture<Void> addShare(UUID homeId, UUID target, long sharedAt) {
        return database.submit("udostępnienie domu " + homeId, connection -> {
            insertShare(connection, homeId, target, sharedAt);
            return null;
        });
    }

    public CompletableFuture<Void> removeShare(UUID homeId, UUID target) {
        return database.submit("odebranie dostępu do domu " + homeId, connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "DELETE FROM home_shares WHERE home_id = ? AND target_uuid = ?")) {
                statement.setString(1, homeId.toString());
                statement.setString(2, target.toString());
                statement.executeUpdate();
            }
            return null;
        });
    }

    /** Zapisuje lub aktualizuje nick gracza (np. po zmianie nicku). */
    public CompletableFuture<Void> upsertPlayer(KnownPlayer player) {
        return database.submit("zapis gracza " + player.name(), connection -> {
            try (PreparedStatement statement = connection.prepareStatement("""
                    INSERT INTO players (uuid, name, name_lower, last_seen) VALUES (?, ?, ?, ?)
                    ON CONFLICT(uuid) DO UPDATE SET name = excluded.name, name_lower = excluded.name_lower,
                    last_seen = excluded.last_seen""")) {
                statement.setString(1, player.uuid().toString());
                statement.setString(2, player.name());
                statement.setString(3, HomeNames.key(player.name()));
                statement.setLong(4, player.lastSeen());
                statement.executeUpdate();
            }
            return null;
        });
    }

    private static void insertShare(Connection connection, UUID homeId, UUID target, long sharedAt) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO home_shares (home_id, target_uuid, shared_at) VALUES (?, ?, ?)")) {
            statement.setString(1, homeId.toString());
            statement.setString(2, target.toString());
            statement.setLong(3, sharedAt);
            statement.executeUpdate();
        }
    }

    private static UUID parseUuid(String raw) {
        if (raw == null) {
            return null;
        }
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException error) {
            return null;
        }
    }
}

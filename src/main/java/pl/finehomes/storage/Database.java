package pl.finehomes.storage;

import pl.finehomes.util.DebugLog;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Połączenie z bazą SQLite obsługiwane przez jeden dedykowany wątek.
 *
 * <p>Wszystkie operacje (odczyty, zapisy, kopie zapasowe) trafiają do jednej kolejki,
 * więc zapisy nigdy nie konkurują ze sobą, a główny wątek serwera nie czeka na dysk.
 * Przy wyłączaniu pluginu kolejka jest dokańczana przed zamknięciem połączenia.</p>
 */
public final class Database {

    private static final int MAX_ATTEMPTS = 3;
    private static final int SQLITE_BUSY = 5;
    private static final int SQLITE_LOCKED = 6;

    private final Path file;
    private final Logger logger;
    private final DebugLog debug;
    private final ScheduledThreadPoolExecutor executor;

    /** Dostępne wyłącznie z wątku bazy danych. */
    private Connection connection;
    private volatile boolean closed;

    public Database(Path file, Logger logger, DebugLog debug) {
        this.file = file;
        this.logger = logger;
        this.debug = debug;
        this.executor = new ScheduledThreadPoolExecutor(1, runnable -> {
            Thread thread = new Thread(runnable, "FineHomes-Database");
            thread.setDaemon(true);
            return thread;
        });
        executor.setRemoveOnCancelPolicy(true);
        executor.setContinueExistingPeriodicTasksAfterShutdownPolicy(false);
        executor.setExecuteExistingDelayedTasksAfterShutdownPolicy(false);
    }

    public Path file() {
        return file;
    }

    /**
     * Otwiera połączenie i wykonuje migracje schematu. Blokuje wątek wywołujący
     * (używane wyłącznie podczas uruchamiania pluginu).
     */
    public void open(Migrations.BackupHook backupBeforeMigration) throws StorageException {
        CompletableFuture<Void> future = new CompletableFuture<>();
        try {
            executor.execute(() -> {
                try {
                    openConnection();
                    Migrations.migrate(connection, logger, backupBeforeMigration);
                    future.complete(null);
                } catch (Throwable error) {
                    future.completeExceptionally(error);
                }
            });
        } catch (RejectedExecutionException error) {
            throw new StorageException("Baza danych jest już zamknięta", error);
        }
        await(future, Duration.ofMinutes(5), "otwarcie bazy danych");
    }

    private void openConnection() throws SQLException, StorageException {
        try {
            Files.createDirectories(file.toAbsolutePath().getParent());
        } catch (Exception error) {
            throw new StorageException("Nie można utworzyć folderu bazy danych: " + file.getParent(), error);
        }
        try {
            // Sterownik SQLite jest dołączony do Paper i Purpur. Jawne załadowanie rejestruje go w DriverManager.
            Class.forName("org.sqlite.JDBC");
        } catch (ClassNotFoundException error) {
            throw new StorageException("Serwer nie udostępnia sterownika SQLite (org.sqlite.JDBC)", error);
        }
        connection = DriverManager.getConnection("jdbc:sqlite:" + file.toAbsolutePath());
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA foreign_keys = ON");
            statement.execute("PRAGMA journal_mode = WAL");
            statement.execute("PRAGMA synchronous = NORMAL");
            statement.execute("PRAGMA busy_timeout = 5000");
        }
        debug.log(() -> "Otwarto bazę danych " + file.toAbsolutePath());
    }

    /**
     * Wykonuje pracę na wątku bazy danych. Chwilowa blokada pliku (SQLITE_BUSY) jest ponawiana,
     * pozostałe błędy kończą future wyjątkiem {@link StorageException} i są logowane.
     */
    public <T> CompletableFuture<T> submit(String operation, SqlWork<T> work) {
        CompletableFuture<T> future = new CompletableFuture<>();
        if (closed) {
            future.completeExceptionally(new StorageException("Baza danych jest zamknięta (" + operation + ")"));
            return future;
        }
        try {
            executor.execute(() -> runWithRetry(operation, work, future));
        } catch (RejectedExecutionException error) {
            future.completeExceptionally(new StorageException("Baza danych jest zamknięta (" + operation + ")", error));
        }
        return future;
    }

    private <T> void runWithRetry(String operation, SqlWork<T> work, CompletableFuture<T> future) {
        long started = System.nanoTime();
        for (int attempt = 1; ; attempt++) {
            try {
                if (connection == null) {
                    throw new SQLException("Brak połączenia z bazą danych");
                }
                T result = work.run(connection);
                final int attempts = attempt;
                debug.log(() -> String.format("SQL %s: OK w %.2f ms (próby: %d)",
                        operation, (System.nanoTime() - started) / 1_000_000.0, attempts));
                future.complete(result);
                return;
            } catch (SQLException error) {
                if (isBusy(error) && attempt < MAX_ATTEMPTS) {
                    logger.warning("Baza danych jest chwilowo zablokowana (" + operation + "), ponawiam próbę " + (attempt + 1));
                    sleepQuietly(150L * attempt);
                    continue;
                }
                logger.log(Level.SEVERE, "Operacja na bazie danych nie powiodła się (" + operation + "): " + error.getMessage(), error);
                future.completeExceptionally(new StorageException("Operacja " + operation + " nie powiodła się: " + error.getMessage(), error));
                return;
            } catch (RuntimeException error) {
                logger.log(Level.SEVERE, "Nieoczekiwany błąd operacji na bazie danych (" + operation + ")", error);
                future.completeExceptionally(error);
                return;
            }
        }
    }

    /** Uruchamia zadanie cykliczne na wątku bazy danych (np. kopie zapasowe). */
    public ScheduledFuture<?> scheduleAtFixedRate(Runnable task, long initialDelay, long period, TimeUnit unit) {
        return executor.scheduleAtFixedRate(() -> {
            try {
                task.run();
            } catch (RuntimeException error) {
                logger.log(Level.SEVERE, "Błąd zadania cyklicznego bazy danych", error);
            }
        }, initialDelay, period, unit);
    }

    /**
     * Kończy wszystkie oczekujące zapisy i zamyka połączenie.
     * Zadania cykliczne (kopie zapasowe) są anulowane.
     */
    public void close(Duration timeout) {
        if (closed) {
            return;
        }
        closed = true;
        executor.shutdown();
        boolean terminated;
        try {
            terminated = executor.awaitTermination(timeout.toMillis(), TimeUnit.MILLISECONDS);
            if (!terminated) {
                logger.severe("Zapisy do bazy danych nie zakończyły się w ciągu " + timeout.toSeconds()
                        + " s. Przerywam oczekiwanie - niezapisane zmiany mogą zostać utracone.");
                executor.shutdownNow();
                terminated = executor.awaitTermination(5, TimeUnit.SECONDS);
            }
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            executor.shutdownNow();
            terminated = false;
        }
        if (!terminated) {
            // Wątek bazy może nadal używać połączenia - nie zamykamy go z innego wątku.
            logger.severe("Wątek bazy danych nadal pracuje - połączenie zostanie zamknięte wraz z procesem serwera.");
            return;
        }
        if (connection != null) {
            try (Statement statement = connection.createStatement()) {
                statement.execute("PRAGMA wal_checkpoint(TRUNCATE)");
            } catch (SQLException error) {
                logger.log(Level.WARNING, "Nie udało się scalić dziennika WAL przy zamykaniu bazy", error);
            }
            try {
                connection.close();
                debug.log(() -> "Zamknięto bazę danych");
            } catch (SQLException error) {
                logger.log(Level.WARNING, "Błąd przy zamykaniu połączenia z bazą danych", error);
            }
            connection = null;
        }
    }

    /** Wykonuje pracę w transakcji: zatwierdza po sukcesie, wycofuje po błędzie. */
    public static <T> T inTransaction(Connection connection, SqlWork<T> work) throws SQLException {
        boolean autoCommit = connection.getAutoCommit();
        connection.setAutoCommit(false);
        try {
            T result = work.run(connection);
            connection.commit();
            return result;
        } catch (SQLException | RuntimeException error) {
            try {
                connection.rollback();
            } catch (SQLException rollbackError) {
                error.addSuppressed(rollbackError);
            }
            throw error;
        } finally {
            connection.setAutoCommit(autoCommit);
        }
    }

    /** Czeka na wynik (tylko poza głównym wątkiem albo przy starcie pluginu). */
    public static <T> T await(CompletableFuture<T> future, Duration timeout, String what) throws StorageException {
        try {
            return future.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new StorageException("Przerwano oczekiwanie: " + what, error);
        } catch (ExecutionException error) {
            Throwable cause = error.getCause();
            if (cause instanceof StorageException storage) {
                throw storage;
            }
            throw new StorageException(what + " nie powiodło się: " + cause.getMessage(), cause);
        } catch (TimeoutException error) {
            throw new StorageException("Przekroczono czas oczekiwania: " + what, error);
        }
    }

    private static boolean isBusy(SQLException error) {
        int code = error.getErrorCode() & 0xFF;
        return code == SQLITE_BUSY || code == SQLITE_LOCKED;
    }

    private static void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
        }
    }
}

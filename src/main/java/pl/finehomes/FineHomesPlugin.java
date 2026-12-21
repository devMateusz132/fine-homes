package pl.finehomes;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;
import pl.finehomes.command.CommandRegistrar;
import pl.finehomes.command.DeleteConfirmations;
import pl.finehomes.command.HomeActions;
import pl.finehomes.config.ConfigManager;
import pl.finehomes.config.PluginSettings;
import pl.finehomes.gui.ChatInputService;
import pl.finehomes.gui.GuiService;
import pl.finehomes.gui.MenuListener;
import pl.finehomes.home.HomeRegistry;
import pl.finehomes.home.HomeResolver;
import pl.finehomes.home.HomeService;
import pl.finehomes.home.OwnerLocks;
import pl.finehomes.home.PlayerDirectory;
import pl.finehomes.home.ShareService;
import pl.finehomes.hook.PlaceholderHook;
import pl.finehomes.listener.PlayerConnectionListener;
import pl.finehomes.listener.TeleportListener;
import pl.finehomes.message.MessageService;
import pl.finehomes.storage.BackupService;
import pl.finehomes.storage.Database;
import pl.finehomes.storage.HomeStorage;
import pl.finehomes.storage.StoredData;
import pl.finehomes.teleport.SafeLocationFinder;
import pl.finehomes.teleport.TeleportEffects;
import pl.finehomes.teleport.TeleportService;
import pl.finehomes.util.DebugLog;
import pl.finehomes.util.MainThreadExecutor;

import java.nio.file.Path;
import java.time.Duration;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.logging.Level;

/**
 * Fine Homes - domy graczy z udostępnianiem, bezpieczną teleportacją między wymiarami i GUI.
 *
 * <p>Klasa główna tylko składa moduły i zarządza ich cyklem życia. Logika jest w pakietach:
 * {@code config}, {@code message}, {@code storage}, {@code home}, {@code teleport},
 * {@code command}, {@code gui}, {@code listener}, {@code permission}.</p>
 */
public final class FineHomesPlugin extends JavaPlugin {

    private static final Duration SHUTDOWN_TIMEOUT = Duration.ofSeconds(30);

    private ConfigManager configManager;
    private DebugLog debug;
    private MessageService messages;
    private Executor mainThread;
    private Database database;
    private HomeStorage storage;
    private BackupService backups;
    private HomeRegistry registry;
    private PlayerDirectory directory;
    private HomeService homeService;
    private ShareService shareService;
    private HomeResolver resolver;
    private SafeLocationFinder safeLocations;
    private TeleportService teleportService;
    private HomeActions actions;
    private GuiService gui;
    private ChatInputService chatInput;
    private DeleteConfirmations confirmations;
    private CommandRegistrar commands;
    private String storageFile;
    /** Wyrejestrowanie placeholderów PlaceholderAPI albo {@code null}, gdy nie są zarejestrowane. */
    private Runnable placeholderUnregister;

    @Override
    public void onEnable() {
        long started = System.nanoTime();
        try {
            debug = new DebugLog(getLogger());
            configManager = new ConfigManager(this);
            configManager.load();
            PluginSettings settings = configManager.settings();
            debug.setEnabled(settings.general().debug());

            messages = new MessageService(this, configManager);
            messages.load();
            mainThread = new MainThreadExecutor(this);

            storageFile = settings.storage().file();
            Path dataPath = getDataPath();
            database = new Database(dataPath.resolve(storageFile), getLogger(), debug);
            backups = new BackupService(database, dataPath.resolve("backups"), getLogger(), debug);
            database.open(backups);
            storage = new HomeStorage(database, getLogger());
            StoredData data = Database.await(storage.loadAll(), Duration.ofMinutes(2), "wczytanie domów");

            registry = new HomeRegistry();
            registry.loadAll(data.homes());
            directory = new PlayerDirectory(FineHomesPlugin::serverName, FineHomesPlugin::serverUuid);
            directory.load(data.players());

            OwnerLocks locks = new OwnerLocks();
            homeService = new HomeService(registry, storage, locks, mainThread, configManager, debug, System::currentTimeMillis);
            shareService = new ShareService(registry, storage, locks, mainThread, configManager, debug, System::currentTimeMillis);
            resolver = new HomeResolver(registry, directory);
            safeLocations = new SafeLocationFinder(mainThread);
            teleportService = new TeleportService(this, registry, directory, safeLocations,
                    new TeleportEffects(messages, configManager), messages, configManager, mainThread, debug);
            actions = new HomeActions(this);
            gui = new GuiService(this);
            chatInput = new ChatInputService(this);
            confirmations = new DeleteConfirmations(System::currentTimeMillis);

            commands = new CommandRegistrar(this);
            commands.registerAll();
            PluginManager plugins = getServer().getPluginManager();
            plugins.registerEvents(new PlayerConnectionListener(this), this);
            plugins.registerEvents(new TeleportListener(teleportService), this);
            plugins.registerEvents(new MenuListener(this), this);
            plugins.registerEvents(chatInput, this);
            plugins.registerEvents(commands, this);

            Bukkit.getOnlinePlayers().forEach(player -> directory.observe(player.getUniqueId(), player.getName()));
            applyBackupSettings(settings);
            placeholderUnregister = PlaceholderHook.registerIfPresent(this);

            long millis = (System.nanoTime() - started) / 1_000_000;
            getLogger().info(String.format("Wczytano %d domów i %d udostępnień (%d znanych graczy) w %d ms.",
                    registry.size(), data.shareCount(), directory.size(), millis));
            if (data.skippedRows() > 0) {
                getLogger().warning("Pominięto uszkodzone wiersze w bazie: " + data.skippedRows()
                        + ". Pozostały w pliku bez zmian - sprawdź logi powyżej.");
            }
        } catch (Exception error) {
            getLogger().log(Level.SEVERE, "Nie udało się uruchomić Fine Homes. Plugin zostaje wyłączony, "
                    + "a dane w bazie pozostają nienaruszone. Powód: " + error.getMessage(), error);
            getServer().getPluginManager().disablePlugin(this);
        }
    }

    @Override
    public void onDisable() {
        if (placeholderUnregister != null) {
            placeholderUnregister.run();
            placeholderUnregister = null;
        }
        if (teleportService != null) {
            teleportService.shutdown();
        }
        if (gui != null) {
            gui.closeAll();
        }
        if (chatInput != null) {
            chatInput.clearAll();
        }
        if (confirmations != null) {
            confirmations.clearAll();
        }
        if (backups != null) {
            backups.cancel();
        }
        if (database != null) {
            database.close(SHUTDOWN_TIMEOUT);
        }
    }

    /**
     * Przeładowuje config.yml i messages.yml bez ruszania domów i udostępnień.
     *
     * @return liczba ostrzeżeń (wartości zastąpionych domyślnymi)
     */
    public int reloadSettings() throws Exception {
        int warnings = configManager.load().size();
        PluginSettings settings = configManager.settings();
        debug.setEnabled(settings.general().debug());
        warnings += messages.load().size();
        applyBackupSettings(settings);
        if (!Objects.equals(storageFile, settings.storage().file())) {
            getLogger().warning("Zmiana storage.sqlite.file zacznie działać po restarcie serwera. "
                    + "Do tego czasu używany jest plik " + storageFile + ".");
            warnings++;
        }
        debug.log(() -> "Przeładowano konfigurację");
        return warnings;
    }

    private void applyBackupSettings(PluginSettings settings) {
        PluginSettings.Storage storageSettings = settings.storage();
        backups.configure(storageSettings.backupsEnabled(), storageSettings.backupIntervalMinutes(), storageSettings.backupKeep());
    }

    /** Nick z danych serwera bez zapytań sieciowych. */
    private static String serverName(UUID uuid) {
        OfflinePlayer player = Bukkit.getOfflinePlayer(uuid);
        return player.getName();
    }

    /** UUID gracza, który był już na serwerze (pamięć podręczna serwera, bez zapytań sieciowych). */
    private static UUID serverUuid(String name) {
        OfflinePlayer player = Bukkit.getOfflinePlayerIfCached(name);
        return player == null ? null : player.getUniqueId();
    }

    public PluginSettings settings() {
        return configManager.settings();
    }

    public MessageService messages() {
        return messages;
    }

    public DebugLog debug() {
        return debug;
    }

    public Executor mainThread() {
        return mainThread;
    }

    public HomeStorage storage() {
        return storage;
    }

    public BackupService backups() {
        return backups;
    }

    public HomeRegistry registry() {
        return registry;
    }

    public PlayerDirectory directory() {
        return directory;
    }

    public HomeService homeService() {
        return homeService;
    }

    public ShareService shareService() {
        return shareService;
    }

    public HomeResolver resolver() {
        return resolver;
    }

    public TeleportService teleportService() {
        return teleportService;
    }

    public SafeLocationFinder safeLocations() {
        return safeLocations;
    }

    public HomeActions actions() {
        return actions;
    }

    public GuiService gui() {
        return gui;
    }

    public ChatInputService chatInput() {
        return chatInput;
    }

    public DeleteConfirmations confirmations() {
        return confirmations;
    }
}

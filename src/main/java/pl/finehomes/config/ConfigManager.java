package pl.finehomes.config;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.util.List;
import java.util.function.Supplier;
import java.util.logging.Logger;

/**
 * Wczytuje {@code config.yml} i udostępnia aktualną migawkę ustawień.
 * Przy błędzie składni podczas przeładowania stara konfiguracja pozostaje aktywna.
 */
public final class ConfigManager implements Supplier<PluginSettings> {

    private final JavaPlugin plugin;
    private final Logger logger;
    private volatile PluginSettings settings;

    public ConfigManager(JavaPlugin plugin) {
        this.plugin = plugin;
        this.logger = plugin.getLogger();
    }

    /**
     * Wczytuje konfigurację. Zwraca listę ostrzeżeń (wartości poprawione na domyślne).
     *
     * @throws IOException                   gdy pliku nie da się odczytać
     * @throws InvalidConfigurationException gdy plik ma błędną składnię YAML
     */
    public List<String> load() throws IOException, InvalidConfigurationException {
        YamlFiles.Loaded loaded = YamlFiles.load(plugin, "config.yml");
        if (!loaded.addedKeys().isEmpty()) {
            logger.info("config.yml: dopisano nowe ustawienia z wartościami domyślnymi: " + String.join(", ", loaded.addedKeys()));
        }
        SettingsParser.Result result = SettingsParser.parse(loaded.yaml());
        for (String warning : result.warnings()) {
            logger.warning("config.yml: " + warning);
        }
        settings = result.settings();
        return result.warnings();
    }

    @Override
    public PluginSettings get() {
        return settings;
    }

    public PluginSettings settings() {
        return settings;
    }
}

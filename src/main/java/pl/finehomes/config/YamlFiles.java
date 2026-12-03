package pl.finehomes.config;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Wczytywanie plików YAML z folderu pluginu. Brakujący plik jest tworzony z wersji wbudowanej,
 * a brakujące klucze (np. po aktualizacji pluginu) są dopisywane bez ruszania zmian administratora.
 */
public final class YamlFiles {

    private YamlFiles() {
    }

    public record Loaded(YamlConfiguration yaml, List<String> addedKeys) {
    }

    public static Loaded load(JavaPlugin plugin, String fileName) throws IOException, InvalidConfigurationException {
        Path file = plugin.getDataPath().resolve(fileName);
        if (Files.notExists(file)) {
            plugin.saveResource(fileName, false);
        }
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.options().parseComments(true);
        yaml.loadFromString(Files.readString(file, StandardCharsets.UTF_8));

        YamlConfiguration defaults = bundled(plugin, fileName);
        List<String> added = new ArrayList<>();
        for (String key : defaults.getKeys(true)) {
            if (defaults.isConfigurationSection(key) || yaml.contains(key, true)) {
                continue;
            }
            yaml.set(key, defaults.get(key));
            yaml.setComments(key, defaults.getComments(key));
            added.add(key);
        }
        if (!added.isEmpty()) {
            Files.writeString(file, yaml.saveToString(), StandardCharsets.UTF_8);
        }
        yaml.setDefaults(defaults);
        return new Loaded(yaml, added);
    }

    public static YamlConfiguration bundled(JavaPlugin plugin, String fileName) throws IOException, InvalidConfigurationException {
        try (InputStream input = plugin.getResource(fileName)) {
            if (input == null) {
                throw new IOException("Brak wbudowanego pliku " + fileName + " w FineHomes.jar");
            }
            try (Reader reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
                YamlConfiguration yaml = new YamlConfiguration();
                yaml.options().parseComments(true);
                StringBuilder text = new StringBuilder();
                char[] buffer = new char[8192];
                for (int read; (read = reader.read(buffer)) != -1; ) {
                    text.append(buffer, 0, read);
                }
                yaml.loadFromString(text.toString());
                return yaml;
            }
        }
    }
}

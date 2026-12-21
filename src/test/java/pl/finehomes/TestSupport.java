package pl.finehomes;

import org.bukkit.Material;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import pl.finehomes.config.PluginSettings;
import pl.finehomes.config.SettingsParser;
import pl.finehomes.model.Home;
import pl.finehomes.model.HomePosition;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/** Wspólne dane testowe: ustawienia z wbudowanego config.yml i przykładowe domy. */
public final class TestSupport {

    public static final UUID OVERWORLD = UUID.fromString("00000000-0000-0000-0000-00000000000a");

    private TestSupport() {
    }

    public static String resourceText(String name) {
        try (InputStream input = TestSupport.class.getResourceAsStream("/" + name)) {
            if (input == null) {
                throw new IllegalStateException("Brak zasobu " + name);
            }
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException error) {
            throw new IllegalStateException(error);
        }
    }

    public static YamlConfiguration resourceYaml(String name) {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.loadFromString(resourceText(name));
        } catch (InvalidConfigurationException error) {
            throw new IllegalStateException(error);
        }
        return yaml;
    }

    /** Parsowanie bez serwera: rejestry bloków nie są dostępne, więc każdy znany materiał uznajemy za blok i przedmiot. */
    public static SettingsParser.Result parse(YamlConfiguration yaml) {
        return SettingsParser.parse(yaml, material -> true, material -> material != Material.AIR);
    }

    public static PluginSettings defaultSettings() {
        return parse(resourceYaml("config.yml")).settings();
    }

    public static PluginSettings settingsWith(Consumer<YamlConfiguration> changes) {
        YamlConfiguration yaml = resourceYaml("config.yml");
        changes.accept(yaml);
        return parse(yaml).settings();
    }

    public static HomePosition position() {
        return new HomePosition(OVERWORLD, "world", 10.5, 64.0, -3.5, 90f, 10f);
    }

    public static Home home(UUID owner, String name, UUID... sharedWith) {
        return new Home(UUID.randomUUID(), owner, name, position(), 1_000L, "", Set.of(sharedWith));
    }
}

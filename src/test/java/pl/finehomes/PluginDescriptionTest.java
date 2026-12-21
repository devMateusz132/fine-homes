package pl.finehomes;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import pl.finehomes.permission.Permissions;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Sprawdza plugin.yml: komendy z aliasami i komplet uprawnień z domyślnymi wartościami ze specyfikacji. */
class PluginDescriptionTest {

    private final YamlConfiguration plugin = TestSupport.resourceYaml("plugin.yml");

    @Test
    void basicInfo() {
        assertEquals("FineHomes", plugin.getString("name"));
        assertEquals("pl.finehomes.FineHomesPlugin", plugin.getString("main"));
        assertEquals("26.1", plugin.getString("api-version"));
        assertEquals(List.of("PlaceholderAPI"), plugin.getStringList("softdepend"), "PlaceholderAPI opcjonalnie");
        assertTrue(plugin.getString("version").matches("\\d+\\.\\d+\\.\\d+(-[0-9A-Za-z.]+)?"), "wersja z gradle.properties");
    }

    @Test
    void commandsAndAliases() {
        Map<String, List<String>> expected = Map.of(
                "sethome", List.of("sh"), "delhome", List.of("dh"), "home", List.of("h"), "renhome", List.of("rh"),
                "homes", List.of(), "sharehome", List.of(), "unsharehome", List.of(), "finehomes", List.of(),
                "homegui", List.of("hgui"), "homedesc", List.of("hdesc"));
        ConfigurationSection commands = plugin.getConfigurationSection("commands");
        assertNotNull(commands);
        assertEquals(expected.keySet(), commands.getKeys(false));
        expected.forEach((command, aliases) -> {
            assertEquals(aliases, commands.getStringList(command + ".aliases"), command);
            assertNotNull(commands.getString(command + ".description"), command + " bez opisu");
        });
    }

    @Test
    void permissionDefaultsMatchSpecification() {
        Map<String, String> expected = Map.ofEntries(
                Map.entry(Permissions.SETHOME, "true"), Map.entry(Permissions.DELHOME, "true"),
                Map.entry(Permissions.HOME, "true"), Map.entry(Permissions.RENAME, "true"),
                Map.entry(Permissions.HOMES, "true"), Map.entry(Permissions.HOMES_OTHERS, "op"),
                Map.entry(Permissions.SHARE, "true"), Map.entry(Permissions.UNSHARE, "true"),
                Map.entry("finehomes.limit.5", "false"), Map.entry("finehomes.limit.10", "false"),
                Map.entry("finehomes.limit.25", "false"), Map.entry(Permissions.LIMIT_UNLIMITED, "false"),
                Map.entry(Permissions.LIMIT_BYPASS, "op"), Map.entry(Permissions.TELEPORT_BYPASS, "op"),
                Map.entry(Permissions.COOLDOWN_BYPASS, "op"), Map.entry(Permissions.ADMIN_RELOAD, "op"),
                Map.entry(Permissions.ADMIN_DELETE, "op"), Map.entry(Permissions.ADMIN_VIEWSHARES, "op"),
                Map.entry(Permissions.ADMIN_TELEPORT, "op"), Map.entry(Permissions.ADMIN_BACKUP, "op"),
                Map.entry(Permissions.GUI, "true"), Map.entry(Permissions.DESCRIPTION, "true"));
        expected.forEach((node, value) -> assertEquals(value, String.valueOf(findDefault(node)), node));
    }

    /** Węzły z kropkami są w YAML kluczami najwyższego poziomu sekcji permissions. */
    private Object findDefault(String node) {
        YamlConfiguration flat = new YamlConfiguration();
        flat.options().pathSeparator('|');
        try {
            flat.loadFromString(TestSupport.resourceText("plugin.yml"));
        } catch (Exception error) {
            throw new IllegalStateException(error);
        }
        Object value = flat.get("permissions|" + node + "|default");
        assertNotNull(value, "Brak uprawnienia " + node + " w plugin.yml");
        return value;
    }
}

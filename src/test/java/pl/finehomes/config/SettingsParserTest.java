package pl.finehomes.config;

import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import pl.finehomes.TestSupport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SettingsParserTest {

    @Test
    void bundledConfigHasDocumentedDefaults() {
        SettingsParser.Result result = TestSupport.parse(TestSupport.resourceYaml("config.yml"));
        assertTrue(result.warnings().isEmpty(), () -> "Ostrzeżenia: " + result.warnings());
        PluginSettings settings = result.settings();
        assertEquals("Fine Homes", settings.general().displayName());
        assertTrue(settings.general().prefixEnabled());
        assertEquals(3, settings.limits().defaultLimit());
        assertEquals(3, settings.teleport().warmupSeconds());
        assertEquals(10, settings.teleport().cooldownSeconds());
        assertTrue(settings.teleport().cancelOnMove());
        assertTrue(settings.sharing().enabled());
        assertEquals("<aqua>[shared]</aqua>", settings.sharing().sharedTag());
        assertTrue(settings.safety().enabled());
        assertTrue(settings.safety().dangerousBlocks().contains(Material.LAVA));
        assertTrue(settings.safety().dangerousBlocks().contains(Material.FIRE));
        assertEquals("SQLITE", settings.storage().type());
        assertEquals("homes.db", settings.storage().file());
        assertFalse(settings.effects().bossBar().enabled(), "pasek bossa domyślnie wyłączony (lekkie efekty)");
        assertTrue(settings.effects().particles().count() <= 20, "cząsteczki domyślnie oszczędne");
    }

    @Test
    void invalidValuesFallBackWithWarnings() {
        YamlConfiguration yaml = TestSupport.resourceYaml("config.yml");
        yaml.set("teleport.warmup-seconds", "dużo");
        yaml.set("teleport.cooldown-seconds", -5);
        yaml.set("names.allowed-characters", "[");
        yaml.set("effects.particles.type", "DUST");
        yaml.set("safe-location.search-radius", 500);
        yaml.set("storage.sqlite.file", "../poza.db");
        yaml.set("gui.items.own-home", "NIE_MA_TAKIEGO");
        SettingsParser.Result result = TestSupport.parse(yaml);
        PluginSettings settings = result.settings();
        assertEquals(3, settings.teleport().warmupSeconds());
        assertEquals(0, settings.teleport().cooldownSeconds());
        assertTrue(settings.names().allowedCharacter().matcher("ą").matches());
        assertEquals(org.bukkit.Particle.PORTAL, settings.effects().particles().type());
        assertEquals(16, settings.safety().searchRadius());
        assertEquals("homes.db", settings.storage().file());
        assertEquals(Material.RED_BED, settings.gui().ownHome());
        assertEquals(7, result.warnings().size(), () -> "Ostrzeżenia: " + result.warnings());
    }

    @Test
    void unlimitedValues() {
        PluginSettings settings = TestSupport.settingsWith(yaml -> {
            yaml.set("limits.default", -1);
            yaml.set("sharing.max-recipients", -1);
        });
        assertEquals(-1, settings.limits().defaultLimit());
        assertEquals(-1, settings.sharing().maxRecipients());
    }

    @Test
    void worldFilters() {
        WorldFilter blacklist = new WorldFilter(WorldFilter.Mode.BLACKLIST, java.util.Set.of("World_Nether"));
        assertFalse(blacklist.allows("world_nether"));
        assertTrue(blacklist.allows("world"));
        WorldFilter whitelist = new WorldFilter(WorldFilter.Mode.WHITELIST, java.util.Set.of("world"));
        assertTrue(whitelist.allows("WORLD"));
        assertFalse(whitelist.allows("world_the_end"));
    }
}

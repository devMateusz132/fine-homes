package pl.finehomes.message;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import pl.finehomes.StorageFixture;
import pl.finehomes.TestSupport;
import pl.finehomes.config.PluginSettings;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MessagesFileTest {

    private final PluginSettings settings = TestSupport.defaultSettings();

    private MessageService service(YamlConfiguration yaml) {
        MessageService messages = new MessageService(StorageFixture.LOGGER, () -> settings);
        List<String> warnings = messages.apply(yaml);
        assertTrue(warnings.isEmpty(), () -> "Ostrzeżenia: " + warnings);
        return messages;
    }

    private static String plain(Component component) {
        return PlainTextComponentSerializer.plainText().serialize(component);
    }

    @Test
    void everyKeyExistsAndRenders() {
        YamlConfiguration yaml = TestSupport.resourceYaml("messages.yml");
        MessageService messages = service(yaml);
        for (MessageKey key : MessageKey.values()) {
            assertTrue(yaml.contains(key.path()), "Brak klucza " + key.path());
            messages.lines(key, Placeholders.text("home", "Baza"), Placeholders.text("player", "Steve"));
        }
    }

    @Test
    void noLongDashesAndNoHardcodedCodeTexts() {
        for (String file : List.of("messages.yml", "config.yml", "plugin.yml")) {
            String text = TestSupport.resourceText(file);
            assertFalse(text.contains("—"), file + " zawiera długi myślnik");
            assertFalse(text.contains("–"), file + " zawiera półpauzę");
        }
    }

    @Test
    void userTextCannotInjectFormatting() {
        MessageService messages = service(TestSupport.resourceYaml("messages.yml"));
        Component rendered = messages.render(MessageKey.SHARE_SUCCESS,
                Placeholders.text("home", "<click:run_command:'/op x'>Baza"), Placeholders.text("player", "<red>Steve"));
        String text = plain(rendered);
        assertTrue(text.contains("<click:run_command:'/op x'>Baza"));
        assertTrue(text.contains("<red>Steve"));
    }

    @Test
    void prefixCanBeDisabledGloballyAndPerMessage() {
        YamlConfiguration yaml = TestSupport.resourceYaml("messages.yml");
        MessageService messages = service(yaml);
        String withPrefix = plain(messages.renderWithPrefix(MessageKey.NO_PERMISSION));
        assertTrue(withPrefix.startsWith("[Fine Homes]"), withPrefix);
        String noPrefix = plain(messages.renderWithPrefix(MessageKey.HOMES_HINT));
        assertFalse(noPrefix.startsWith("["), noPrefix);

        PluginSettings disabled = TestSupport.settingsWith(config -> config.set("plugin.prefix.enabled", false));
        MessageService withoutPrefix = new MessageService(StorageFixture.LOGGER, () -> disabled);
        withoutPrefix.apply(yaml);
        assertFalse(plain(withoutPrefix.renderWithPrefix(MessageKey.NO_PERMISSION)).startsWith("["));
    }

    @Test
    void defaultMessagesArePolishAndShowSharedInfo() {
        MessageService messages = service(TestSupport.resourceYaml("messages.yml"));
        String entry = plain(messages.render(MessageKey.HOMES_SHARED_ENTRY,
                Placeholders.component("home", Component.text("Spawn")),
                Placeholders.component("tag", messages.parse(settings.sharing().sharedTag())),
                Placeholders.component("world", Component.text("world")),
                Placeholders.text("owner", "Steve")));
        assertEquals(" • Spawn [shared] (world) - Właściciel: Steve", entry);
        String own = plain(messages.render(MessageKey.HOMES_ENTRY_SHARED,
                Placeholders.component("home", Component.text("Baza")),
                Placeholders.component("world", Component.text("world")),
                Placeholders.component("recipients", Component.text("Steve, Alex"))));
        assertEquals(" • Baza (world) - Udostępniono: Steve, Alex", own);
    }

    @Test
    void emptyMessageIsNotSent() {
        YamlConfiguration yaml = TestSupport.resourceYaml("messages.yml");
        yaml.set(MessageKey.HOMES_HINT.path(), "");
        MessageService messages = service(yaml);
        assertTrue(messages.isEmpty(MessageKey.HOMES_HINT));
    }
}

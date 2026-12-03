package pl.finehomes.message;

import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.ParsingException;
import net.kyori.adventure.text.minimessage.tag.Tag;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.plugin.java.JavaPlugin;
import pl.finehomes.config.PluginSettings;
import pl.finehomes.config.YamlFiles;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import java.util.logging.Logger;

/**
 * Wiadomości pluginu z messages.yml w formacie MiniMessage.
 *
 * <p>Teksty od graczy (nazwy domów, nicki) są wstawiane jako zwykły tekst, więc nie da się
 * nimi wstrzyknąć formatowania ani klikalnych akcji. Pusta wiadomość w pliku oznacza,
 * że komunikat nie jest wysyłany.</p>
 */
public final class MessageService {

    private static final String NO_PREFIX = "<no-prefix>";
    private static final String FILE = "messages.yml";

    private final JavaPlugin plugin;
    private final Supplier<PluginSettings> settings;
    private final Logger logger;
    private final MiniMessage miniMessage = MiniMessage.miniMessage();

    private volatile Map<MessageKey, List<String>> templates = new EnumMap<>(MessageKey.class);
    private volatile TagResolver styles = TagResolver.empty();
    private volatile Component prefix = Component.empty();

    public MessageService(JavaPlugin plugin, Supplier<PluginSettings> settings) {
        this.plugin = plugin;
        this.settings = settings;
        this.logger = plugin.getLogger();
    }

    /** Wersja bez pluginu (testy): wiadomości ustawia się metodą {@link #apply(ConfigurationSection)}. */
    public MessageService(Logger logger, Supplier<PluginSettings> settings) {
        this.plugin = null;
        this.settings = settings;
        this.logger = logger;
    }

    /** Wczytuje messages.yml. Przy błędzie składni zostają poprzednie wiadomości. */
    public List<String> load() throws IOException, InvalidConfigurationException {
        if (plugin == null) {
            throw new IllegalStateException("Brak pluginu - użyj apply()");
        }
        YamlFiles.Loaded loaded = YamlFiles.load(plugin, FILE);
        if (!loaded.addedKeys().isEmpty()) {
            logger.info(FILE + ": dopisano nowe wiadomości: " + String.join(", ", loaded.addedKeys()));
        }
        List<String> warnings = apply(loaded.yaml());
        warnings.forEach(warning -> logger.warning(FILE + ": " + warning));
        return warnings;
    }

    /** Ustawia wiadomości z gotowej sekcji YAML (także w testach). */
    public List<String> apply(ConfigurationSection yaml) {
        List<String> warnings = new ArrayList<>();
        Map<MessageKey, List<String>> loaded = new EnumMap<>(MessageKey.class);
        for (MessageKey key : MessageKey.values()) {
            List<String> lines;
            if (yaml.isList(key.path())) {
                lines = List.copyOf(yaml.getStringList(key.path()));
            } else {
                String value = yaml.getString(key.path());
                if (value == null) {
                    warnings.add("brak wiadomości " + key.path());
                    value = "<error>[" + key.path() + "]";
                }
                lines = List.of(value);
            }
            loaded.put(key, lines);
        }
        templates = loaded;
        styles = parseStyles(yaml.getConfigurationSection("styles"), warnings);
        refreshPrefix();
        return warnings;
    }

    /** Odświeża prefix po zmianie config.yml. */
    public void refreshPrefix() {
        PluginSettings.General general = settings.get().general();
        try {
            prefix = miniMessage.deserialize(general.prefixFormat(),
                    TagResolver.resolver(styles, Placeholder.parsed("name", general.displayName())));
        } catch (ParsingException error) {
            logger.warning("config.yml: błędny format prefixu (" + error.getMessage() + ")");
            prefix = Component.text("[" + general.displayName() + "] ");
        }
    }

    private static TagResolver parseStyles(ConfigurationSection section, List<String> warnings) {
        TagResolver.Builder builder = TagResolver.builder();
        String[][] defaults = {
                {"success", "#7CE38B"}, {"error", "#FF6B6B"}, {"info", "#C9D1D9"},
                {"highlight", "#FFD866"}, {"muted", "#8B949E"}};
        for (String[] entry : defaults) {
            String raw = section == null ? entry[1] : section.getString(entry[0], entry[1]);
            TextColor color = parseColor(raw);
            if (color == null) {
                warnings.add("styles." + entry[0] + ": nieznany kolor '" + raw + "', używam " + entry[1]);
                color = parseColor(entry[1]);
            }
            builder.resolver(TagResolver.resolver(entry[0], Tag.styling(color)));
        }
        return builder.build();
    }

    private static TextColor parseColor(String raw) {
        if (raw == null) {
            return null;
        }
        String value = raw.trim();
        if (value.startsWith("#")) {
            return TextColor.fromHexString(value);
        }
        return NamedTextColor.NAMES.value(value.toLowerCase(Locale.ROOT));
    }

    /** Wysyła wiadomość (z prefixem, jeśli włączony i wiadomość nie ma znacznika no-prefix). */
    public void send(Audience target, MessageKey key, TagResolver... placeholders) {
        for (String line : templates.get(key)) {
            Component message = compose(line, true, placeholders);
            if (message != null) {
                target.sendMessage(message);
            }
        }
    }

    /** Wysyła już zbudowaną linię (np. wpis listy z klikalnymi elementami) bez prefixu. */
    public void sendRaw(Audience target, Component line) {
        target.sendMessage(line);
    }

    /** Wiadomość jako komponent bez prefixu (np. do list, paska akcji, GUI). Kilka linii łączy znakiem nowej linii. */
    public Component render(MessageKey key, TagResolver... placeholders) {
        List<Component> lines = lines(key, placeholders);
        if (lines.isEmpty()) {
            return Component.empty();
        }
        return Component.join(net.kyori.adventure.text.JoinConfiguration.newlines(), lines);
    }

    /** Wiadomość z prefixem (gdy włączony), np. do wiadomości budowanych z elementów klikalnych. */
    public Component renderWithPrefix(MessageKey key, TagResolver... placeholders) {
        List<String> source = templates.get(key);
        Component message = source.isEmpty() ? null : compose(source.getFirst(), true, placeholders);
        return message == null ? Component.empty() : message;
    }

    /** Wszystkie linie wiadomości (lista w YAML albo jedna linia). Puste linie listy są zachowane. */
    public List<Component> lines(MessageKey key, TagResolver... placeholders) {
        List<String> source = templates.get(key);
        List<Component> result = new ArrayList<>(source.size());
        for (String line : source) {
            Component component = compose(line, false, placeholders);
            result.add(component == null ? Component.empty() : component);
        }
        return result;
    }

    /** Linie do opisu przedmiotu w GUI: bez domyślnej kursywy Minecrafta. */
    public List<Component> itemLines(MessageKey key, TagResolver... placeholders) {
        return lines(key, placeholders).stream().map(MessageService::noItalic).toList();
    }

    /** Nazwa przedmiotu w GUI: bez domyślnej kursywy Minecrafta. */
    public Component itemName(MessageKey key, TagResolver... placeholders) {
        return noItalic(render(key, placeholders));
    }

    /** Tekst MiniMessage spoza messages.yml (np. oznaczenie [shared] z config.yml). */
    public Component parse(String miniMessageText, TagResolver... placeholders) {
        try {
            return miniMessage.deserialize(miniMessageText, TagResolver.resolver(styles, TagResolver.resolver(placeholders)));
        } catch (ParsingException error) {
            logger.warning("Błędny format MiniMessage: " + miniMessageText + " (" + error.getMessage() + ")");
            return Component.text(miniMessageText);
        }
    }

    public boolean isEmpty(MessageKey key) {
        List<String> source = templates.get(key);
        return source.isEmpty() || source.stream().allMatch(String::isEmpty);
    }

    private Component compose(String template, boolean allowPrefix, TagResolver... placeholders) {
        if (template.isEmpty()) {
            return null;
        }
        boolean usePrefix = allowPrefix;
        String text = template;
        if (text.startsWith(NO_PREFIX)) {
            text = text.substring(NO_PREFIX.length());
            usePrefix = false;
        }
        Component body;
        try {
            body = miniMessage.deserialize(text, TagResolver.resolver(styles, TagResolver.resolver(placeholders)));
        } catch (ParsingException error) {
            logger.warning("Błędny format wiadomości: " + template + " (" + error.getMessage() + ")");
            body = Component.text(text);
        }
        if (usePrefix && settings.get().general().prefixEnabled()) {
            return prefix.append(body);
        }
        return body;
    }

    private static Component noItalic(Component component) {
        return component.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }
}

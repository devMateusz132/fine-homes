package pl.finehomes.config;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.key.InvalidKeyException;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Zamienia {@code config.yml} na {@link PluginSettings}. Błędne wartości nie zatrzymują pluginu:
 * zostają zastąpione bezpiecznymi wartościami domyślnymi, a problem trafia na listę ostrzeżeń.
 */
public final class SettingsParser {

    private static final String DEFAULT_ALLOWED = "[\\p{L}\\p{N}_-]";

    private final ConfigurationSection root;
    private final Predicate<Material> isBlock;
    private final Predicate<Material> isItem;
    private final List<String> warnings = new ArrayList<>();

    private SettingsParser(ConfigurationSection root, Predicate<Material> isBlock, Predicate<Material> isItem) {
        this.root = root;
        this.isBlock = isBlock;
        this.isItem = isItem;
    }

    public record Result(PluginSettings settings, List<String> warnings) {
    }

    /** Parsowanie na serwerze (rodzaj materiału sprawdzany przez rejestry serwera). */
    public static Result parse(ConfigurationSection root) {
        return parse(root, Material::isBlock, material -> material.isItem() && !material.isAir());
    }

    /**
     * Parsowanie z własnym sprawdzaniem materiałów (testy bez serwera).
     *
     * @param isBlock czy materiał jest blokiem
     * @param isItem  czy materiał może być przedmiotem w GUI
     */
    public static Result parse(ConfigurationSection root, Predicate<Material> isBlock, Predicate<Material> isItem) {
        SettingsParser parser = new SettingsParser(root, isBlock, isItem);
        PluginSettings settings = parser.parseAll();
        return new Result(settings, Collections.unmodifiableList(parser.warnings));
    }

    private PluginSettings parseAll() {
        PluginSettings.General general = new PluginSettings.General(
                string("plugin.display-name", "Fine Homes"),
                bool("plugin.prefix.enabled", true),
                string("plugin.prefix.format", "<dark_gray>[<aqua><name></aqua>]</dark_gray> "),
                bool("plugin.debug", false));

        PluginSettings.Limits limits = new PluginSettings.Limits(
                bool("limits.creation-enabled", true),
                limit("limits.default", 3));

        int minLength = integer("names.min-length", 1, 1, 64);
        int maxLength = integer("names.max-length", 16, 1, 64);
        if (maxLength < minLength) {
            warn("names.max-length (" + maxLength + ") jest mniejsze niż names.min-length (" + minLength + "), używam " + minLength);
            maxLength = minLength;
        }
        PluginSettings.Names names = new PluginSettings.Names(minLength, maxLength, allowedCharacterPattern());

        PluginSettings.Sharing sharing = new PluginSettings.Sharing(
                bool("sharing.enabled", true),
                limit("sharing.max-recipients", 10),
                bool("sharing.allow-offline-players", true),
                bool("sharing.notify-target", true),
                string("sharing.display.shared-tag", "<aqua>[shared]</aqua>"),
                bool("sharing.display.show-owner", true),
                bool("sharing.display.show-recipients", true),
                enumValue("sharing.display.recipients-mode", PluginSettings.RecipientsMode.class, PluginSettings.RecipientsMode.NAMES),
                integer("sharing.display.max-names", 10, 1, 100));

        PluginSettings.Teleport teleport = new PluginSettings.Teleport(
                integer("teleport.warmup-seconds", 3, 0, 300),
                integer("teleport.cooldown-seconds", 10, 0, 86_400),
                bool("teleport.cancel-on-move", true),
                decimal("teleport.move-threshold", 0.5, 0.05, 16.0),
                bool("teleport.cancel-on-damage", true),
                bool("teleport.cancel-on-quit", true));

        PluginSettings.Effects effects = new PluginSettings.Effects(
                bool("effects.action-bar", true),
                new PluginSettings.BossBarEffect(
                        bool("effects.boss-bar.enabled", false),
                        bossBarColor(),
                        bossBarOverlay()),
                sound("effects.sounds.start", "block.note_block.chime"),
                sound("effects.sounds.finish", "entity.enderman.teleport"),
                sound("effects.sounds.cancel", "block.note_block.bass"),
                particles());

        PluginSettings.Safety safety = new PluginSettings.Safety(
                bool("safe-location.enabled", true),
                bool("safe-location.search-nearby", true),
                integer("safe-location.search-radius", 3, 0, 16),
                integer("safe-location.vertical-range", 4, 0, 16),
                bool("safe-location.check-headroom", true),
                bool("safe-location.check-ground", true),
                bool("safe-location.block-dangerous", true),
                bool("safe-location.block-void", true),
                dangerousBlocks());

        PluginSettings.Worlds worlds = new PluginSettings.Worlds(worldFilter("worlds.sethome"), worldFilter("worlds.teleport"));

        PluginSettings.Homes homes = new PluginSettings.Homes(
                bool("homes.delete-confirmation", false),
                integer("homes.confirmation-seconds", 15, 3, 300));

        PluginSettings.Gui gui = new PluginSettings.Gui(
                bool("gui.enabled", true),
                bool("gui.open-on-homes-command", false),
                bool("gui.show-recipient-names", true),
                integer("gui.max-recipient-names", 8, 1, 30),
                itemMaterial("gui.items.own-home", Material.RED_BED),
                itemMaterial("gui.items.shared-home", Material.LIGHT_BLUE_BED),
                itemMaterial("gui.items.unavailable-home", Material.BARRIER));

        String type = string("storage.type", "SQLITE").toUpperCase(Locale.ROOT);
        if (!type.equals("SQLITE")) {
            warn("storage.type: nieobsługiwany system '" + type + "', używam SQLITE");
            type = "SQLITE";
        }
        String file = string("storage.sqlite.file", "homes.db").trim();
        if (file.isEmpty() || file.contains("..") || file.contains("/") || file.contains("\\")) {
            warn("storage.sqlite.file: niedozwolona nazwa pliku '" + file + "', używam homes.db");
            file = "homes.db";
        }
        PluginSettings.Storage storage = new PluginSettings.Storage(type, file,
                bool("storage.backups.enabled", true),
                integer("storage.backups.interval-minutes", 360, 5, 10_080),
                integer("storage.backups.keep", 10, 1, 1000));

        return new PluginSettings(general, limits, names, sharing, teleport, effects, safety, worlds, homes, gui, storage);
    }

    private Pattern allowedCharacterPattern() {
        String raw = string("names.allowed-characters", DEFAULT_ALLOWED);
        try {
            return Pattern.compile(raw);
        } catch (PatternSyntaxException error) {
            warn("names.allowed-characters: błędne wyrażenie regularne (" + error.getDescription() + "), używam domyślnego");
            return Pattern.compile(DEFAULT_ALLOWED);
        }
    }

    private BossBar.Color bossBarColor() {
        String raw = string("effects.boss-bar.color", "BLUE").toLowerCase(Locale.ROOT);
        BossBar.Color color = BossBar.Color.NAMES.value(raw);
        if (color == null) {
            warn("effects.boss-bar.color: nieznany kolor '" + raw + "', używam BLUE");
            return BossBar.Color.BLUE;
        }
        return color;
    }

    private BossBar.Overlay bossBarOverlay() {
        String raw = string("effects.boss-bar.overlay", "PROGRESS").toLowerCase(Locale.ROOT);
        BossBar.Overlay overlay = BossBar.Overlay.NAMES.value(raw);
        if (overlay == null) {
            warn("effects.boss-bar.overlay: nieznany styl '" + raw + "', używam PROGRESS");
            return BossBar.Overlay.PROGRESS;
        }
        return overlay;
    }

    private PluginSettings.SoundEffect sound(String path, String defaultKey) {
        if (!bool(path + ".enabled", true)) {
            return new PluginSettings.SoundEffect(null);
        }
        String raw = string(path + ".sound", defaultKey).trim().toLowerCase(Locale.ROOT);
        float volume = (float) decimal(path + ".volume", 0.7, 0.0, 10.0);
        float pitch = (float) decimal(path + ".pitch", 1.0, 0.5, 2.0);
        try {
            return new PluginSettings.SoundEffect(Sound.sound(Key.key(raw), Sound.Source.PLAYER, volume, pitch));
        } catch (InvalidKeyException error) {
            warn(path + ".sound: błędna nazwa dźwięku '" + raw + "', dźwięk wyłączony");
            return new PluginSettings.SoundEffect(null);
        }
    }

    private PluginSettings.ParticleEffect particles() {
        boolean enabled = bool("effects.particles.enabled", true);
        int count = integer("effects.particles.count", 16, 0, 100);
        String raw = string("effects.particles.type", "PORTAL").trim().toUpperCase(Locale.ROOT);
        Particle particle;
        try {
            particle = Particle.valueOf(raw);
        } catch (IllegalArgumentException error) {
            warn("effects.particles.type: nieznana cząsteczka '" + raw + "', używam PORTAL");
            particle = Particle.PORTAL;
        }
        if (particle.getDataType() != Void.class) {
            warn("effects.particles.type: cząsteczka " + raw + " wymaga dodatkowych danych, używam PORTAL");
            particle = Particle.PORTAL;
        }
        return new PluginSettings.ParticleEffect(enabled && count > 0, particle, count);
    }

    private Set<Material> dangerousBlocks() {
        Set<Material> result = EnumSet.noneOf(Material.class);
        for (String raw : root.getStringList("safe-location.dangerous-blocks")) {
            Material material = Material.matchMaterial(raw.trim());
            if (material == null || !isBlock.test(material)) {
                warn("safe-location.dangerous-blocks: nieznany blok '" + raw + "', pomijam");
                continue;
            }
            result.add(material);
        }
        if (!root.isSet("safe-location.dangerous-blocks")) {
            result.addAll(EnumSet.of(Material.LAVA, Material.FIRE, Material.SOUL_FIRE, Material.MAGMA_BLOCK,
                    Material.CAMPFIRE, Material.SOUL_CAMPFIRE, Material.CACTUS, Material.SWEET_BERRY_BUSH,
                    Material.WITHER_ROSE, Material.POWDER_SNOW, Material.NETHER_PORTAL, Material.END_PORTAL,
                    Material.END_GATEWAY));
        }
        return Collections.unmodifiableSet(result);
    }

    private WorldFilter worldFilter(String path) {
        WorldFilter.Mode mode = enumValue(path + ".mode", WorldFilter.Mode.class, WorldFilter.Mode.BLACKLIST);
        return new WorldFilter(mode, new HashSet<>(root.getStringList(path + ".worlds")));
    }

    private Material itemMaterial(String path, Material fallback) {
        String raw = string(path, fallback.name());
        Material material = Material.matchMaterial(raw.trim());
        if (material == null || !isItem.test(material)) {
            warn(path + ": '" + raw + "' nie jest przedmiotem, używam " + fallback.name());
            return fallback;
        }
        return material;
    }

    private String string(String path, String fallback) {
        Object value = root.get(path);
        if (value == null) {
            return fallback;
        }
        if (value instanceof ConfigurationSection || value instanceof List<?>) {
            warn(path + ": oczekiwano tekstu, używam wartości domyślnej");
            return fallback;
        }
        return String.valueOf(value);
    }

    private boolean bool(String path, boolean fallback) {
        Object value = root.get(path);
        if (value == null) {
            return fallback;
        }
        if (value instanceof Boolean flag) {
            return flag;
        }
        String text = String.valueOf(value).trim().toLowerCase(Locale.ROOT);
        if (text.equals("true") || text.equals("tak")) {
            return true;
        }
        if (text.equals("false") || text.equals("nie")) {
            return false;
        }
        warn(path + ": oczekiwano true/false, jest '" + value + "', używam " + fallback);
        return fallback;
    }

    private int integer(String path, int fallback, int min, int max) {
        Object value = root.get(path);
        if (value == null) {
            return fallback;
        }
        int parsed;
        if (value instanceof Number number) {
            parsed = number.intValue();
        } else {
            try {
                parsed = Integer.parseInt(String.valueOf(value).trim());
            } catch (NumberFormatException error) {
                warn(path + ": oczekiwano liczby całkowitej, jest '" + value + "', używam " + fallback);
                return fallback;
            }
        }
        if (parsed < min || parsed > max) {
            int clamped = Math.max(min, Math.min(max, parsed));
            warn(path + ": wartość " + parsed + " poza zakresem " + min + "-" + max + ", używam " + clamped);
            return clamped;
        }
        return parsed;
    }

    /** Limit liczbowy: -1 oznacza brak limitu, pozostałe wartości muszą być nieujemne. */
    private int limit(String path, int fallback) {
        int value = integer(path, fallback, -1, 1_000_000);
        return value < 0 ? -1 : value;
    }

    private double decimal(String path, double fallback, double min, double max) {
        Object value = root.get(path);
        if (value == null) {
            return fallback;
        }
        double parsed;
        if (value instanceof Number number) {
            parsed = number.doubleValue();
        } else {
            try {
                parsed = Double.parseDouble(String.valueOf(value).trim().replace(',', '.'));
            } catch (NumberFormatException error) {
                warn(path + ": oczekiwano liczby, jest '" + value + "', używam " + fallback);
                return fallback;
            }
        }
        if (!Double.isFinite(parsed) || parsed < min || parsed > max) {
            double clamped = Double.isFinite(parsed) ? Math.max(min, Math.min(max, parsed)) : fallback;
            warn(path + ": wartość " + parsed + " poza zakresem " + min + "-" + max + ", używam " + clamped);
            return clamped;
        }
        return parsed;
    }

    private <E extends Enum<E>> E enumValue(String path, Class<E> type, E fallback) {
        String raw = string(path, fallback.name()).trim().toUpperCase(Locale.ROOT);
        try {
            return Enum.valueOf(type, raw);
        } catch (IllegalArgumentException error) {
            warn(path + ": nieznana wartość '" + raw + "', używam " + fallback.name());
            return fallback;
        }
    }

    private void warn(String message) {
        warnings.add(message);
    }
}

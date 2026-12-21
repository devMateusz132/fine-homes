package pl.finehomes.hook;

import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import pl.finehomes.FineHomesPlugin;
import pl.finehomes.message.MessageKey;
import pl.finehomes.permission.PlayerLimits;

import java.util.logging.Level;

/**
 * Rejestracja placeholderów w PlaceholderAPI. Klasy PlaceholderAPI są używane dopiero tutaj,
 * więc bez PlaceholderAPI na serwerze plugin działa normalnie.
 */
public final class PlaceholderHook {

    public static final String PLUGIN_NAME = "PlaceholderAPI";

    private PlaceholderHook() {
    }

    /**
     * Rejestruje rozszerzenie, jeśli PlaceholderAPI jest włączony.
     *
     * @return akcja wyrejestrowania albo {@code null}, gdy PlaceholderAPI nie ma albo rejestracja się nie udała
     */
    public static Runnable registerIfPresent(FineHomesPlugin plugin) {
        if (!Bukkit.getPluginManager().isPluginEnabled(PLUGIN_NAME)) {
            return null;
        }
        try {
            HomePlaceholders placeholders = new HomePlaceholders(plugin.registry(),
                    player -> plugin.teleportService().cooldownRemaining(player),
                    player -> {
                        Player online = Bukkit.getPlayer(player);
                        if (online == null) {
                            return null;
                        }
                        try {
                            return PlayerLimits.homeLimit(online, plugin.settings().limits().defaultLimit());
                        } catch (RuntimeException error) {
                            // Uprawnienia zmieniane w tej chwili na głównym wątku - wartość przy kolejnym odświeżeniu.
                            return null;
                        }
                    },
                    () -> plain(plugin, MessageKey.HOMES_UNLIMITED),
                    () -> plain(plugin, MessageKey.HOMES_LIMIT_UNKNOWN));
            FineHomesExpansion expansion = new FineHomesExpansion(placeholders, plugin.getPluginMeta().getVersion());
            if (!expansion.register()) {
                plugin.getLogger().warning("PlaceholderAPI odrzucił rejestrację placeholderów %finehomes_...%.");
                return null;
            }
            plugin.getLogger().info("Zarejestrowano placeholdery PlaceholderAPI: %finehomes_...%.");
            return expansion::unregister;
        } catch (LinkageError | RuntimeException error) {
            plugin.getLogger().log(Level.WARNING, "Nie udało się zarejestrować placeholderów PlaceholderAPI. "
                    + "Plugin działa dalej bez nich.", error);
            return null;
        }
    }

    private static String plain(FineHomesPlugin plugin, MessageKey key) {
        return PlainTextComponentSerializer.plainText().serialize(plugin.messages().render(key));
    }
}

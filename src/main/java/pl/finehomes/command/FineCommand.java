package pl.finehomes.command;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import pl.finehomes.FineHomesPlugin;
import pl.finehomes.config.PluginSettings;
import pl.finehomes.home.HomeLimits;
import pl.finehomes.home.HomeResolver;
import pl.finehomes.home.OperationResult;
import pl.finehomes.home.OperationStatus;
import pl.finehomes.message.MessageKey;
import pl.finehomes.message.MessageService;
import pl.finehomes.message.Placeholders;
import pl.finehomes.model.Home;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.logging.Level;

/**
 * Wspólna podstawa komend: sprawdzanie uprawnień przy każdym wywołaniu, obsługa błędów,
 * komunikaty dla typowych wyników i filtrowanie podpowiedzi.
 */
public abstract class FineCommand implements TabExecutor {

    protected static final int MAX_SUGGESTIONS = 100;

    protected final FineHomesPlugin plugin;
    private final String permission;
    private final boolean playersOnly;

    protected FineCommand(FineHomesPlugin plugin, String permission, boolean playersOnly) {
        this.plugin = plugin;
        this.permission = permission;
        this.playersOnly = playersOnly;
    }

    @Override
    public final boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (permission != null && !sender.hasPermission(permission)) {
            messages().send(sender, MessageKey.NO_PERMISSION);
            return true;
        }
        if (playersOnly && !(sender instanceof Player)) {
            messages().send(sender, MessageKey.PLAYERS_ONLY);
            return true;
        }
        try {
            execute(sender, label, args);
        } catch (RuntimeException error) {
            plugin.getLogger().log(Level.SEVERE, "Błąd komendy /" + label + " wykonanej przez " + sender.getName(), error);
            messages().send(sender, MessageKey.INTERNAL_ERROR);
        }
        return true;
    }

    @Override
    public final List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (permission != null && !sender.hasPermission(permission)) {
            return List.of();
        }
        if (playersOnly && !(sender instanceof Player)) {
            return List.of();
        }
        try {
            List<String> candidates = complete(sender, args);
            String typed = args.length == 0 ? "" : args[args.length - 1].toLowerCase(Locale.ROOT);
            List<String> result = new ArrayList<>();
            for (String candidate : candidates) {
                if (candidate.toLowerCase(Locale.ROOT).startsWith(typed) && !result.contains(candidate)) {
                    result.add(candidate);
                    if (result.size() >= MAX_SUGGESTIONS) {
                        break;
                    }
                }
            }
            return result;
        } catch (RuntimeException error) {
            plugin.getLogger().log(Level.WARNING, "Błąd podpowiedzi komendy /" + alias, error);
            return List.of();
        }
    }

    protected abstract void execute(CommandSender sender, String label, String[] args);

    protected List<String> complete(CommandSender sender, String[] args) {
        return List.of();
    }

    protected MessageService messages() {
        return plugin.messages();
    }

    protected PluginSettings settings() {
        return plugin.settings();
    }

    /** Obsługa wyniku operacji na głównym wątku, z logowaniem nieoczekiwanych wyjątków. */
    protected <T> void onResult(CommandSender sender, CompletableFuture<OperationResult<T>> future,
                                Consumer<OperationResult<T>> handler) {
        plugin.actions().handle(sender, future, handler);
    }

    /** Komunikaty dla statusów wspólnych dla wielu komend. */
    protected void sendCommonStatus(CommandSender sender, OperationStatus status, String homeName) {
        plugin.actions().sendStatus(sender, status, homeName);
    }

    /**
     * Wysyła komunikat dla nieudanego wskazania domu.
     *
     * @return znaleziony dom albo {@code null}, gdy wyszukiwanie się nie powiodło (komunikat już wysłany)
     */
    protected HomeResolver.Found requireFound(CommandSender sender, HomeResolver.Resolution resolution) {
        switch (resolution) {
            case HomeResolver.Found found -> {
                return found;
            }
            case HomeResolver.NotFound notFound ->
                    messages().send(sender, MessageKey.HOME_NOT_FOUND, Placeholders.text("home", notFound.input()));
            case HomeResolver.UnknownOwner unknown ->
                    messages().send(sender, MessageKey.HOME_UNKNOWN_OWNER, Placeholders.text("player", unknown.ownerName()));
            case HomeResolver.NotOwner notOwner ->
                    messages().send(sender, MessageKey.HOME_NOT_OWNER, Placeholders.text("home", notOwner.home().name()));
            case HomeResolver.Ambiguous ambiguous -> sendAmbiguous(sender, ambiguous);
        }
        return null;
    }

    private void sendAmbiguous(CommandSender sender, HomeResolver.Ambiguous ambiguous) {
        Component options = Component.empty();
        boolean first = true;
        for (Home home : ambiguous.candidates()) {
            String argument = plugin.directory().displayName(home.owner()) + ":" + home.name();
            if (!first) {
                options = options.append(messages().render(MessageKey.HOME_AMBIGUOUS_SEPARATOR));
            }
            first = false;
            options = options.append(messages().render(MessageKey.HOME_AMBIGUOUS_OPTION, Placeholders.text("option", argument))
                    .clickEvent(ClickEvent.runCommand("/home " + argument))
                    .hoverEvent(HoverEvent.showText(Component.text("/home " + argument))));
        }
        messages().send(sender, MessageKey.HOME_AMBIGUOUS,
                Placeholders.text("home", ambiguous.input()), Placeholders.component("options", options));
    }

    /** Limit do wyświetlenia (symbol nieskończoności dla braku limitu). */
    protected Component limitComponent(int limit) {
        return limit == HomeLimits.UNLIMITED ? messages().render(MessageKey.HOMES_UNLIMITED) : Component.text(limit);
    }
}

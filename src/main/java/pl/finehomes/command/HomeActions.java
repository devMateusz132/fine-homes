package pl.finehomes.command;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import pl.finehomes.FineHomesPlugin;
import pl.finehomes.home.HomeResolver;
import pl.finehomes.home.OperationResult;
import pl.finehomes.home.OperationStatus;
import pl.finehomes.message.MessageKey;
import pl.finehomes.message.Placeholders;
import pl.finehomes.model.Home;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.logging.Level;

/**
 * Akcje na domach wspólne dla komend i GUI: usuwanie, udostępnianie i odbieranie dostępu
 * razem z komunikatami dla wykonującego i powiadomieniami odbiorcy.
 */
public final class HomeActions {

    private final FineHomesPlugin plugin;

    public HomeActions(FineHomesPlugin plugin) {
        this.plugin = plugin;
    }

    /** Usuwa dom. {@code after} wykonuje się po zakończeniu (także po błędzie). */
    public void delete(Player actor, Home home, HomeResolver.Access access, Runnable after) {
        handle(actor, plugin.homeService().delete(home), result -> {
            if (!result.isSuccess()) {
                sendStatus(actor, result.status(), home.name());
            } else if (access == HomeResolver.Access.ADMIN) {
                plugin.messages().send(actor, MessageKey.DELHOME_SUCCESS_OTHER, Placeholders.text("home", home.name()),
                        Placeholders.text("owner", plugin.directory().displayName(home.owner())));
            } else if (result.count() > 0) {
                plugin.messages().send(actor, MessageKey.DELHOME_SUCCESS_WITH_SHARES, Placeholders.text("home", home.name()),
                        Placeholders.text("count", result.count()));
            } else {
                plugin.messages().send(actor, MessageKey.DELHOME_SUCCESS, Placeholders.text("home", home.name()));
            }
            after.run();
        });
    }

    /** Udostępnia dom i powiadamia odbiorcę, jeśli jest online. */
    public void share(CommandSender actor, Home home, UUID target, Runnable after) {
        String targetName = plugin.directory().displayName(target);
        handle(actor, plugin.shareService().share(home, target), result -> {
            switch (result.status()) {
                case SUCCESS -> {
                    plugin.messages().send(actor, MessageKey.SHARE_SUCCESS,
                            Placeholders.text("home", result.value().name()), Placeholders.text("player", targetName));
                    notifyShared(result.value(), target);
                }
                case SHARE_SELF -> plugin.messages().send(actor, MessageKey.SHARE_SELF);
                case ALREADY_SHARED -> plugin.messages().send(actor, MessageKey.SHARE_ALREADY,
                        Placeholders.text("home", home.name()), Placeholders.text("player", targetName));
                case SHARE_LIMIT -> plugin.messages().send(actor, MessageKey.SHARE_LIMIT,
                        Placeholders.text("limit", plugin.settings().sharing().maxRecipients()));
                default -> sendStatus(actor, result.status(), home.name());
            }
            after.run();
        });
    }

    /** Odbiera dostęp i powiadamia byłego odbiorcę, jeśli jest online. */
    public void unshare(CommandSender actor, Home home, UUID target, Runnable after) {
        String targetName = plugin.directory().displayName(target);
        handle(actor, plugin.shareService().unshare(home, target), result -> {
            switch (result.status()) {
                case SUCCESS -> {
                    plugin.messages().send(actor, MessageKey.UNSHARE_SUCCESS,
                            Placeholders.text("home", home.name()), Placeholders.text("player", targetName));
                    Player online = Bukkit.getPlayer(target);
                    if (online != null && plugin.settings().sharing().notifyTarget()) {
                        plugin.messages().send(online, MessageKey.UNSHARE_TARGET_NOTIFY,
                                Placeholders.text("owner", plugin.directory().displayName(home.owner())),
                                Placeholders.text("home", home.name()));
                    }
                }
                case NOT_SHARED -> plugin.messages().send(actor, MessageKey.UNSHARE_NOT_SHARED,
                        Placeholders.text("home", home.name()), Placeholders.text("player", targetName));
                default -> sendStatus(actor, result.status(), home.name());
            }
            after.run();
        });
    }

    private void notifyShared(Home home, UUID target) {
        Player online = Bukkit.getPlayer(target);
        if (online == null || !plugin.settings().sharing().notifyTarget()) {
            return;
        }
        String argument = plugin.resolver().commandArgument(home, target);
        Component link = plugin.messages().render(MessageKey.HOMES_HOME_NAME, Placeholders.text("home", home.name()))
                .clickEvent(ClickEvent.runCommand("/home " + argument))
                .hoverEvent(HoverEvent.showText(plugin.messages().render(MessageKey.HOMES_HOVER,
                        Placeholders.text("home", home.name()),
                        Placeholders.text("world", home.position().worldName()),
                        Placeholders.text("x", home.position().blockX()),
                        Placeholders.text("y", home.position().blockY()),
                        Placeholders.text("z", home.position().blockZ()))));
        plugin.messages().send(online, MessageKey.SHARE_TARGET_NOTIFY,
                Placeholders.text("owner", plugin.directory().displayName(home.owner())),
                Placeholders.component("home", link));
    }

    void sendStatus(CommandSender sender, OperationStatus status, String homeName) {
        switch (status) {
            case NAME_TOO_SHORT -> plugin.messages().send(sender, MessageKey.NAME_TOO_SHORT,
                    Placeholders.text("min", plugin.settings().names().minLength()));
            case NAME_TOO_LONG -> plugin.messages().send(sender, MessageKey.NAME_TOO_LONG,
                    Placeholders.text("max", plugin.settings().names().maxLength()));
            case NAME_INVALID -> plugin.messages().send(sender, MessageKey.NAME_INVALID);
            case NOT_FOUND -> plugin.messages().send(sender, MessageKey.HOME_NOT_FOUND, Placeholders.text("home", homeName));
            case BUSY -> plugin.messages().send(sender, MessageKey.BUSY);
            case STORAGE_ERROR -> plugin.messages().send(sender, MessageKey.STORAGE_ERROR);
            case SHARING_DISABLED -> plugin.messages().send(sender, MessageKey.SHARE_DISABLED);
            default -> plugin.messages().send(sender, MessageKey.INTERNAL_ERROR);
        }
    }

    <T> void handle(CommandSender sender, CompletableFuture<OperationResult<T>> future, Consumer<OperationResult<T>> handler) {
        future.whenComplete((result, error) -> {
            if (error != null) {
                plugin.getLogger().log(Level.SEVERE, "Nieoczekiwany błąd operacji dla " + sender.getName(), error);
                plugin.messages().send(sender, MessageKey.INTERNAL_ERROR);
                return;
            }
            try {
                handler.accept(result);
            } catch (RuntimeException failure) {
                plugin.getLogger().log(Level.SEVERE, "Błąd obsługi wyniku operacji dla " + sender.getName(), failure);
                plugin.messages().send(sender, MessageKey.INTERNAL_ERROR);
            }
        });
    }
}

package pl.finehomes.command;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import pl.finehomes.FineHomesPlugin;
import pl.finehomes.config.PluginSettings;
import pl.finehomes.home.HomeLimits;
import pl.finehomes.message.MessageKey;
import pl.finehomes.message.MessageService;
import pl.finehomes.message.Placeholders;
import pl.finehomes.message.RecipientsFormat;
import pl.finehomes.model.Home;
import pl.finehomes.model.HomeNames;
import pl.finehomes.permission.Permissions;
import pl.finehomes.permission.PlayerLimits;
import pl.finehomes.util.Locations;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Lista domów na czacie (/homes): domy własne (z informacją, komu je udostępniono)
 * oraz domy udostępnione przez innych graczy z oznaczeniem [shared].
 */
final class HomeListRenderer {

    private final FineHomesPlugin plugin;

    HomeListRenderer(FineHomesPlugin plugin) {
        this.plugin = plugin;
    }

    /** Lista gracza: własne domy i domy udostępnione mu przez innych. */
    void showOwn(Player viewer) {
        UUID viewerId = viewer.getUniqueId();
        PluginSettings settings = plugin.settings();
        List<Home> own = plugin.registry().ownedBy(viewerId);
        List<Home> shared = settings.sharing().enabled() ? sortedShared(plugin.registry().sharedWith(viewerId)) : List.of();
        MessageService messages = plugin.messages();
        if (own.isEmpty() && shared.isEmpty()) {
            messages.send(viewer, MessageKey.HOMES_EMPTY);
            return;
        }
        boolean canTeleport = viewer.hasPermission(Permissions.HOME);
        int limit = PlayerLimits.homeLimit(viewer, settings.limits().defaultLimit());
        if (own.isEmpty()) {
            messages.send(viewer, MessageKey.HOMES_EMPTY);
        } else {
            messages.send(viewer, MessageKey.HOMES_HEADER, Placeholders.text("count", own.size()),
                    Placeholders.component("limit", limit(limit)));
            for (Home home : own) {
                messages.sendRaw(viewer, ownEntry(home, home.name(), canTeleport, settings.sharing().showRecipients()));
            }
        }
        if (!shared.isEmpty()) {
            messages.send(viewer, MessageKey.HOMES_SHARED_HEADER, Placeholders.text("count", shared.size()));
            boolean adminView = viewer.hasPermission(Permissions.ADMIN_VIEWSHARES);
            for (Home home : shared) {
                messages.sendRaw(viewer, sharedEntry(home, plugin.resolver().commandArgument(home, viewerId), canTeleport, adminView));
            }
        }
        if (canTeleport) {
            messages.send(viewer, MessageKey.HOMES_HINT);
        }
    }

    /** Lista innego gracza (uprawnienie finehomes.homes.others). Udostępnienia widzi tylko administrator. */
    void showOther(CommandSender viewer, UUID target) {
        String targetName = plugin.directory().displayName(target);
        MessageService messages = plugin.messages();
        List<Home> own = plugin.registry().ownedBy(target);
        boolean adminView = viewer.hasPermission(Permissions.ADMIN_VIEWSHARES);
        List<Home> shared = adminView ? sortedShared(plugin.registry().sharedWith(target)) : List.of();
        if (own.isEmpty() && shared.isEmpty()) {
            messages.send(viewer, MessageKey.HOMES_EMPTY_OTHER, Placeholders.text("player", targetName));
            return;
        }
        boolean clickable = viewer instanceof Player && viewer.hasPermission(Permissions.ADMIN_TELEPORT);
        if (own.isEmpty()) {
            messages.send(viewer, MessageKey.HOMES_EMPTY_OTHER, Placeholders.text("player", targetName));
        } else {
            Player online = Bukkit.getPlayer(target);
            Component limit = online != null
                    ? limit(PlayerLimits.homeLimit(online, plugin.settings().limits().defaultLimit()))
                    : messages.render(MessageKey.HOMES_LIMIT_UNKNOWN);
            messages.send(viewer, MessageKey.HOMES_HEADER_OTHER, Placeholders.text("player", targetName),
                    Placeholders.text("count", own.size()), Placeholders.component("limit", limit));
            for (Home home : own) {
                messages.sendRaw(viewer, ownEntry(home, targetName + HomeNames.OWNER_SEPARATOR + home.name(), clickable, adminView));
            }
        }
        if (!shared.isEmpty()) {
            messages.send(viewer, MessageKey.HOMES_SHARED_HEADER_OTHER, Placeholders.text("player", targetName),
                    Placeholders.text("count", shared.size()));
            for (Home home : shared) {
                String argument = plugin.directory().displayName(home.owner()) + HomeNames.OWNER_SEPARATOR + home.name();
                messages.sendRaw(viewer, sharedEntry(home, argument, clickable, true));
            }
        }
    }

    private Component ownEntry(Home home, String commandArgument, boolean clickable, boolean showRecipients) {
        MessageService messages = plugin.messages();
        Component link = homeLink(home, commandArgument, clickable);
        Component world = world(home);
        if (!home.isShared() || !showRecipients) {
            return messages.render(MessageKey.HOMES_ENTRY, Placeholders.component("home", link), Placeholders.component("world", world));
        }
        if (plugin.settings().sharing().recipientsMode() == PluginSettings.RecipientsMode.COUNT) {
            return messages.render(MessageKey.HOMES_ENTRY_SHARED_COUNT, Placeholders.component("home", link),
                    Placeholders.component("world", world), Placeholders.text("count", home.sharedWith().size()));
        }
        return messages.render(MessageKey.HOMES_ENTRY_SHARED, Placeholders.component("home", link),
                Placeholders.component("world", world), Placeholders.component("recipients", recipients(home)));
    }

    private Component sharedEntry(Home home, String commandArgument, boolean clickable, boolean withRecipients) {
        MessageService messages = plugin.messages();
        PluginSettings.Sharing sharing = plugin.settings().sharing();
        Component link = homeLink(home, commandArgument, clickable);
        Component tag = messages.parse(sharing.sharedTag());
        Component line = sharing.showOwner()
                ? messages.render(MessageKey.HOMES_SHARED_ENTRY, Placeholders.component("home", link),
                Placeholders.component("tag", tag), Placeholders.component("world", world(home)),
                Placeholders.text("owner", plugin.directory().displayName(home.owner())))
                : messages.render(MessageKey.HOMES_SHARED_ENTRY_NO_OWNER, Placeholders.component("home", link),
                Placeholders.component("tag", tag), Placeholders.component("world", world(home)));
        if (withRecipients && home.isShared()) {
            line = line.append(messages.render(MessageKey.HOMES_RECIPIENTS_SUFFIX,
                    Placeholders.component("recipients", recipients(home))));
        }
        return line;
    }

    private Component homeLink(Home home, String commandArgument, boolean clickable) {
        MessageService messages = plugin.messages();
        MessageKey hoverKey = clickable ? MessageKey.HOMES_HOVER : MessageKey.HOMES_HOVER_NO_TELEPORT;
        Component hover = messages.render(hoverKey, Placeholders.text("home", home.name()),
                Placeholders.text("world", home.position().worldName()),
                Placeholders.text("x", home.position().blockX()),
                Placeholders.text("y", home.position().blockY()),
                Placeholders.text("z", home.position().blockZ()));
        if (home.hasDescription()) {
            hover = hover.append(messages.render(MessageKey.HOMES_HOVER_DESCRIPTION,
                    Placeholders.text("description", home.description())));
        }
        Component link = messages.render(MessageKey.HOMES_HOME_NAME, Placeholders.text("home", home.name()))
                .hoverEvent(HoverEvent.showText(hover));
        return clickable ? link.clickEvent(ClickEvent.runCommand("/home " + commandArgument)) : link;
    }

    private Component world(Home home) {
        World world = Locations.resolveWorld(home.position());
        if (world == null) {
            return plugin.messages().render(MessageKey.HOMES_WORLD_UNAVAILABLE, Placeholders.text("world", home.position().worldName()));
        }
        return Component.text(world.getName());
    }

    /** Aktualne nicki odbiorców (posortowane), najwyżej {@code max-names}, reszta jako +N. */
    private Component recipients(Home home) {
        return RecipientsFormat.format(plugin.messages(), plugin.directory(), home.sharedWith(),
                plugin.settings().sharing().maxNames());
    }

    private List<Home> sortedShared(List<Home> homes) {
        return homes.stream()
                .sorted(Comparator.comparing((Home home) -> HomeNames.key(plugin.directory().displayName(home.owner())))
                        .thenComparing(Home::key))
                .toList();
    }

    private Component limit(int limit) {
        return limit == HomeLimits.UNLIMITED ? plugin.messages().render(MessageKey.HOMES_UNLIMITED) : Component.text(limit);
    }
}

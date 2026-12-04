package pl.finehomes.command;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import pl.finehomes.FineHomesPlugin;
import pl.finehomes.home.HomeResolver;
import pl.finehomes.message.MessageKey;
import pl.finehomes.message.Placeholders;
import pl.finehomes.model.Home;
import pl.finehomes.permission.Permissions;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * /unsharehome &lt;dom&gt; &lt;gracz&gt; - odbiera dostęp do domu. Wykonuje właściciel albo administrator
 * z uprawnieniem finehomes.admin.delete (zapis właściciel:nazwa).
 */
final class UnshareHomeCommand extends FineCommand {

    private final Completions completions;

    UnshareHomeCommand(FineHomesPlugin plugin) {
        super(plugin, Permissions.UNSHARE, true);
        this.completions = new Completions(plugin);
    }

    @Override
    protected void execute(CommandSender sender, String label, String[] args) {
        Player player = (Player) sender;
        if (args.length != 2) {
            messages().send(player, MessageKey.USAGE_UNSHAREHOME);
            return;
        }
        HomeResolver.Found found = requireFound(player, plugin.resolver()
                .forManagement(player.getUniqueId(), args[0], player.hasPermission(Permissions.ADMIN_DELETE)));
        if (found == null) {
            return;
        }
        Home home = found.home();
        Optional<UUID> target = resolveRecipient(home, args[1]);
        if (target.isEmpty()) {
            messages().send(player, MessageKey.PLAYER_NOT_FOUND, Placeholders.text("player", args[1]));
            return;
        }
        plugin.actions().unshare(player, home, target.get(), () -> { });
    }

    /**
     * Odbiorca po nicku. Najpierw obecny właściciel nicku (najnowsze wejście na serwer), potem jedyny
     * odbiorca o takim wyświetlanym nicku. Dzięki temu po przejęciu nicku przez innego gracza
     * nie zostanie przypadkiem odebrany dostęp niewłaściwej osobie.
     */
    private Optional<UUID> resolveRecipient(Home home, String name) {
        Optional<UUID> current = plugin.directory().findByName(name);
        if (current.isPresent() && home.isSharedWith(current.get())) {
            return current;
        }
        List<UUID> matching = home.sharedWith().stream()
                .filter(uuid -> plugin.directory().displayName(uuid).equalsIgnoreCase(name))
                .toList();
        if (matching.size() == 1) {
            return Optional.of(matching.getFirst());
        }
        return current;
    }

    @Override
    protected List<String> complete(CommandSender sender, String[] args) {
        Player player = (Player) sender;
        if (args.length == 1) {
            return completions.ownSharedHomes(player.getUniqueId());
        }
        if (args.length == 2) {
            return plugin.registry().find(player.getUniqueId(), args[0])
                    .map(completions::recipients)
                    .orElse(List.of());
        }
        return List.of();
    }
}

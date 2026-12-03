package pl.finehomes.command;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import pl.finehomes.FineHomesPlugin;
import pl.finehomes.home.HomeResolver;
import pl.finehomes.message.MessageKey;
import pl.finehomes.message.Placeholders;
import pl.finehomes.permission.Permissions;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** /sharehome &lt;dom&gt; &lt;gracz&gt; - udostępnia własny dom innemu graczowi (dostęp przypisany do UUID). */
final class ShareHomeCommand extends FineCommand {

    private final Completions completions;

    ShareHomeCommand(FineHomesPlugin plugin) {
        super(plugin, Permissions.SHARE, true);
        this.completions = new Completions(plugin);
    }

    @Override
    protected void execute(CommandSender sender, String label, String[] args) {
        Player player = (Player) sender;
        if (!settings().sharing().enabled()) {
            messages().send(player, MessageKey.SHARE_DISABLED);
            return;
        }
        if (args.length != 2) {
            messages().send(player, MessageKey.USAGE_SHAREHOME);
            return;
        }
        // Udostępniać może wyłącznie właściciel, dlatego bez dostępu administracyjnego.
        HomeResolver.Found found = requireFound(player, plugin.resolver().forManagement(player.getUniqueId(), args[0], false));
        if (found == null) {
            return;
        }
        Player online = Bukkit.getPlayerExact(args[1]);
        UUID target;
        if (online != null) {
            target = online.getUniqueId();
            plugin.directory().observe(target, online.getName());
        } else {
            Optional<UUID> known = plugin.directory().findByName(args[1]);
            if (known.isEmpty()) {
                messages().send(player, MessageKey.PLAYER_NOT_FOUND, Placeholders.text("player", args[1]));
                return;
            }
            if (!settings().sharing().allowOfflinePlayers()) {
                messages().send(player, MessageKey.SHARE_OFFLINE_DISABLED,
                        Placeholders.text("player", plugin.directory().displayName(known.get())));
                return;
            }
            target = known.get();
        }
        plugin.actions().share(player, found.home(), target, () -> { });
    }

    @Override
    protected List<String> complete(CommandSender sender, String[] args) {
        Player player = (Player) sender;
        if (args.length == 1) {
            return completions.ownHomes(player.getUniqueId());
        }
        if (args.length == 2) {
            List<String> players = completions.players(sender, args[1], settings().sharing().allowOfflinePlayers());
            return players.stream().filter(name -> !name.equalsIgnoreCase(player.getName())).toList();
        }
        return List.of();
    }
}

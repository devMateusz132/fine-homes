package pl.finehomes.command;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import pl.finehomes.FineHomesPlugin;
import pl.finehomes.home.HomeResolver;
import pl.finehomes.message.MessageKey;
import pl.finehomes.model.Home;
import pl.finehomes.permission.Permissions;

import java.util.List;

/**
 * /home &lt;nazwa&gt; - teleportacja do własnego lub udostępnionego domu.
 * Zapis właściciel:nazwa wskazuje jednoznacznie dom innego gracza.
 */
final class HomeCommand extends FineCommand {

    private final Completions completions;

    HomeCommand(FineHomesPlugin plugin) {
        super(plugin, Permissions.HOME, true);
        this.completions = new Completions(plugin);
    }

    @Override
    protected void execute(CommandSender sender, String label, String[] args) {
        Player player = (Player) sender;
        if (args.length == 0) {
            List<Home> own = plugin.registry().ownedBy(player.getUniqueId());
            if (own.size() == 1) {
                plugin.teleportService().request(player, own.getFirst(), HomeResolver.Access.OWNER);
            } else if (own.isEmpty()) {
                messages().send(player, MessageKey.HOME_NO_HOMES);
            } else {
                messages().send(player, MessageKey.USAGE_HOME);
            }
            return;
        }
        if (args.length != 1) {
            messages().send(player, MessageKey.USAGE_HOME);
            return;
        }
        HomeResolver.Found found = requireFound(player, plugin.resolver().forTeleport(player.getUniqueId(), args[0],
                player.hasPermission(Permissions.ADMIN_TELEPORT), plugin.shareService().sharingEnabled()));
        if (found != null) {
            plugin.teleportService().request(player, found.home(), found.access());
        }
    }

    @Override
    protected List<String> complete(CommandSender sender, String[] args) {
        if (args.length != 1) {
            return List.of();
        }
        Player player = (Player) sender;
        return completions.teleportTargets(player.getUniqueId(), args[0], player.hasPermission(Permissions.ADMIN_TELEPORT));
    }
}

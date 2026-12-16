package pl.finehomes.command;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import pl.finehomes.FineHomesPlugin;
import pl.finehomes.home.HomeResolver;
import pl.finehomes.message.MessageKey;
import pl.finehomes.permission.Permissions;

import java.util.List;

/** /renhome &lt;stara&gt; &lt;nowa&gt; - zmienia nazwę domu, zachowując lokalizację i udostępnienia. */
final class RenHomeCommand extends FineCommand {

    private final Completions completions;

    RenHomeCommand(FineHomesPlugin plugin) {
        super(plugin, Permissions.RENAME, true);
        this.completions = new Completions(plugin);
    }

    @Override
    protected void execute(CommandSender sender, String label, String[] args) {
        Player player = (Player) sender;
        if (args.length != 2) {
            messages().send(player, MessageKey.USAGE_RENHOME);
            return;
        }
        HomeResolver.Found found = requireFound(player, plugin.resolver()
                .forManagement(player.getUniqueId(), args[0], player.hasPermission(Permissions.ADMIN_DELETE)));
        if (found == null) {
            return;
        }
        plugin.actions().rename(player, found.home(), args[1], () -> { });
    }

    @Override
    protected List<String> complete(CommandSender sender, String[] args) {
        if (args.length != 1) {
            return List.of();
        }
        return completions.ownHomes(((Player) sender).getUniqueId());
    }
}

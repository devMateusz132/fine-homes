package pl.finehomes.command;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import pl.finehomes.FineHomesPlugin;
import pl.finehomes.home.HomeDescriptions;
import pl.finehomes.home.HomeResolver;
import pl.finehomes.message.MessageKey;
import pl.finehomes.message.Placeholders;
import pl.finehomes.model.Home;
import pl.finehomes.permission.Permissions;

import java.util.Arrays;
import java.util.List;

/**
 * /homedesc &lt;dom&gt; [opis] - pokazuje, ustawia albo usuwa opis domu.
 * Bez opisu pokazuje obecny opis, {@code -} zamiast opisu usuwa go.
 */
final class HomeDescCommand extends FineCommand {

    private final Completions completions;

    HomeDescCommand(FineHomesPlugin plugin) {
        super(plugin, Permissions.DESCRIPTION, true);
        this.completions = new Completions(plugin);
    }

    @Override
    protected void execute(CommandSender sender, String label, String[] args) {
        Player player = (Player) sender;
        if (args.length == 0) {
            messages().send(player, MessageKey.USAGE_HOMEDESC);
            return;
        }
        HomeResolver.Found found = requireFound(player, plugin.resolver()
                .forManagement(player.getUniqueId(), args[0], player.hasPermission(Permissions.ADMIN_DELETE)));
        if (found == null) {
            return;
        }
        Home home = found.home();
        if (args.length == 1) {
            if (home.hasDescription()) {
                messages().send(player, MessageKey.DESCRIPTION_SHOW, Placeholders.text("home", home.name()),
                        Placeholders.text("description", home.description()));
            } else {
                messages().send(player, MessageKey.DESCRIPTION_NONE, Placeholders.text("home", home.name()));
            }
            return;
        }
        String description = String.join(" ", Arrays.copyOfRange(args, 1, args.length));
        plugin.actions().describe(player, home, description, () -> { });
    }

    @Override
    protected List<String> complete(CommandSender sender, String[] args) {
        if (args.length == 1) {
            return completions.ownHomes(((Player) sender).getUniqueId());
        }
        if (args.length == 2) {
            return List.of(HomeDescriptions.CLEAR);
        }
        return List.of();
    }
}

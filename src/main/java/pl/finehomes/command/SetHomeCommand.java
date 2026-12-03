package pl.finehomes.command;

import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import pl.finehomes.FineHomesPlugin;
import pl.finehomes.message.MessageKey;
import pl.finehomes.message.Placeholders;
import pl.finehomes.model.Home;
import pl.finehomes.permission.Permissions;
import pl.finehomes.permission.PlayerLimits;
import pl.finehomes.util.Locations;

import java.util.List;

/** /sethome &lt;nazwa&gt; - tworzy dom w aktualnej lokalizacji gracza. */
final class SetHomeCommand extends FineCommand {

    SetHomeCommand(FineHomesPlugin plugin) {
        super(plugin, Permissions.SETHOME, true);
    }

    @Override
    protected void execute(CommandSender sender, String label, String[] args) {
        Player player = (Player) sender;
        if (args.length != 1) {
            messages().send(player, MessageKey.USAGE_SETHOME);
            return;
        }
        Location location = player.getLocation();
        String worldName = location.getWorld().getName();
        if (!settings().worlds().sethome().allows(worldName)) {
            messages().send(player, MessageKey.SETHOME_WORLD_BLOCKED, Placeholders.text("world", worldName));
            return;
        }
        int limit = PlayerLimits.homeLimit(player, settings().limits().defaultLimit());
        String name = args[0];
        onResult(player, plugin.homeService().create(player.getUniqueId(), name, Locations.toPosition(location), limit), result -> {
            switch (result.status()) {
                case SUCCESS -> {
                    Home home = result.value();
                    messages().send(player, MessageKey.SETHOME_SUCCESS,
                            Placeholders.text("home", home.name()),
                            Placeholders.text("world", home.position().worldName()),
                            Placeholders.text("x", home.position().blockX()),
                            Placeholders.text("y", home.position().blockY()),
                            Placeholders.text("z", home.position().blockZ()),
                            Placeholders.text("count", plugin.registry().countOwnedBy(player.getUniqueId())),
                            Placeholders.component("limit", limitComponent(limit)));
                }
                case NAME_TAKEN -> messages().send(player, MessageKey.SETHOME_NAME_TAKEN, Placeholders.text("home", name));
                case LIMIT_REACHED -> messages().send(player, MessageKey.SETHOME_LIMIT_REACHED,
                        Placeholders.text("count", plugin.registry().countOwnedBy(player.getUniqueId())),
                        Placeholders.component("limit", limitComponent(limit)));
                case CREATION_DISABLED -> messages().send(player, MessageKey.SETHOME_DISABLED);
                default -> sendCommonStatus(player, result.status(), name);
            }
        });
    }

    @Override
    protected List<String> complete(CommandSender sender, String[] args) {
        return List.of();
    }
}

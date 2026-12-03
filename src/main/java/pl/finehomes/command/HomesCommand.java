package pl.finehomes.command;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import pl.finehomes.FineHomesPlugin;
import pl.finehomes.message.MessageKey;
import pl.finehomes.message.Placeholders;
import pl.finehomes.permission.Permissions;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** /homes [gracz] - lista własnych domów albo (z uprawnieniem) domów innego gracza. */
final class HomesCommand extends FineCommand {

    private final HomeListRenderer renderer;
    private final Completions completions;

    HomesCommand(FineHomesPlugin plugin) {
        super(plugin, Permissions.HOMES, false);
        this.renderer = new HomeListRenderer(plugin);
        this.completions = new Completions(plugin);
    }

    @Override
    protected void execute(CommandSender sender, String label, String[] args) {
        if (args.length == 0) {
            if (!(sender instanceof Player player)) {
                messages().send(sender, MessageKey.USAGE_HOMES);
                return;
            }
            if (settings().gui().enabled() && settings().gui().openOnHomesCommand() && player.hasPermission(Permissions.GUI)) {
                plugin.gui().openHomes(player, 0);
            } else {
                renderer.showOwn(player);
            }
            return;
        }
        if (args.length != 1) {
            messages().send(sender, MessageKey.USAGE_HOMES);
            return;
        }
        if (!sender.hasPermission(Permissions.HOMES_OTHERS)) {
            messages().send(sender, MessageKey.NO_PERMISSION);
            return;
        }
        Optional<UUID> target = findPlayer(args[0]);
        if (target.isEmpty()) {
            messages().send(sender, MessageKey.PLAYER_NOT_FOUND, Placeholders.text("player", args[0]));
            return;
        }
        if (sender instanceof Player player && player.getUniqueId().equals(target.get())) {
            renderer.showOwn(player);
            return;
        }
        renderer.showOther(sender, target.get());
    }

    private Optional<UUID> findPlayer(String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) {
            return Optional.of(online.getUniqueId());
        }
        return plugin.directory().findByName(name);
    }

    @Override
    protected List<String> complete(CommandSender sender, String[] args) {
        if (args.length != 1 || !sender.hasPermission(Permissions.HOMES_OTHERS)) {
            return List.of();
        }
        return completions.players(sender, args[0], true);
    }
}

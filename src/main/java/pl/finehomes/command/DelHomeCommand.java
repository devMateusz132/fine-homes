package pl.finehomes.command;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import pl.finehomes.FineHomesPlugin;
import pl.finehomes.config.PluginSettings;
import pl.finehomes.home.HomeResolver;
import pl.finehomes.message.MessageKey;
import pl.finehomes.message.Placeholders;
import pl.finehomes.model.Home;
import pl.finehomes.permission.Permissions;

import java.util.List;

/** /delhome &lt;nazwa&gt; - usuwa własny dom (administrator: także cudzy przez właściciel:nazwa). */
final class DelHomeCommand extends FineCommand {

    private final Completions completions;

    DelHomeCommand(FineHomesPlugin plugin) {
        super(plugin, Permissions.DELHOME, true);
        this.completions = new Completions(plugin);
    }

    @Override
    protected void execute(CommandSender sender, String label, String[] args) {
        Player player = (Player) sender;
        if (args.length != 1) {
            messages().send(player, MessageKey.USAGE_DELHOME);
            return;
        }
        HomeResolver.Found found = requireFound(player, plugin.resolver()
                .forManagement(player.getUniqueId(), args[0], player.hasPermission(Permissions.ADMIN_DELETE)));
        if (found == null) {
            return;
        }
        Home home = found.home();
        PluginSettings.Homes rules = settings().homes();
        if (rules.deleteConfirmation() && !plugin.confirmations().consume(player.getUniqueId(), home.id())) {
            plugin.confirmations().request(player.getUniqueId(), home.id(), rules.confirmationSeconds());
            Component button = messages().render(MessageKey.DELHOME_CONFIRM_BUTTON)
                    .clickEvent(ClickEvent.runCommand("/delhome " + args[0]))
                    .hoverEvent(HoverEvent.showText(messages().render(MessageKey.DELHOME_CONFIRM_HOVER,
                            Placeholders.text("home", home.name()))));
            messages().send(player, MessageKey.DELHOME_CONFIRM, Placeholders.text("home", home.name()),
                    Placeholders.text("seconds", rules.confirmationSeconds()), Placeholders.component("confirm", button));
            return;
        }
        plugin.actions().delete(player, home, found.access(), () -> { });
    }

    @Override
    protected List<String> complete(CommandSender sender, String[] args) {
        if (args.length != 1) {
            return List.of();
        }
        return completions.ownHomes(((Player) sender).getUniqueId());
    }
}

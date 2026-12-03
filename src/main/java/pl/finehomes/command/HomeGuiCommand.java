package pl.finehomes.command;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import pl.finehomes.FineHomesPlugin;
import pl.finehomes.message.MessageKey;
import pl.finehomes.permission.Permissions;

/** /homegui - menu domów z teleportacją i zarządzaniem. */
final class HomeGuiCommand extends FineCommand {

    HomeGuiCommand(FineHomesPlugin plugin) {
        super(plugin, Permissions.GUI, true);
    }

    @Override
    protected void execute(CommandSender sender, String label, String[] args) {
        Player player = (Player) sender;
        if (!settings().gui().enabled()) {
            messages().send(player, MessageKey.GUI_DISABLED);
            return;
        }
        plugin.gui().openHomes(player, 0);
    }
}

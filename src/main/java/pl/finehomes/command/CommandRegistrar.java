package pl.finehomes.command;

import org.bukkit.command.Command;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandSendEvent;
import pl.finehomes.FineHomesPlugin;
import pl.finehomes.permission.Permissions;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Rejestracja komend z plugin.yml oraz ukrywanie komend, do których gracz nie ma uprawnień
 * (lista komend i podpowiedzi klienta). Komunikat o braku uprawnień pochodzi z messages.yml.
 */
public final class CommandRegistrar implements Listener {

    private final FineHomesPlugin plugin;
    /** Nazwa komendy i uprawnienia, z których wystarczy jedno, by komenda była widoczna. */
    private final Map<String, List<String>> visibility = new HashMap<>();

    public CommandRegistrar(FineHomesPlugin plugin) {
        this.plugin = plugin;
    }

    public void registerAll() {
        register("sethome", new SetHomeCommand(plugin), Permissions.SETHOME);
        register("delhome", new DelHomeCommand(plugin), Permissions.DELHOME);
        register("home", new HomeCommand(plugin), Permissions.HOME);
        register("renhome", new RenHomeCommand(plugin), Permissions.RENAME);
        register("homedesc", new HomeDescCommand(plugin), Permissions.DESCRIPTION);
        register("homes", new HomesCommand(plugin), Permissions.HOMES);
        register("sharehome", new ShareHomeCommand(plugin), Permissions.SHARE);
        register("unsharehome", new UnshareHomeCommand(plugin), Permissions.UNSHARE);
        register("finehomes", new FineHomesCommand(plugin), Permissions.ADMIN_RELOAD, Permissions.ADMIN_BACKUP);
        register("homegui", new HomeGuiCommand(plugin), Permissions.GUI);
    }

    private void register(String name, FineCommand executor, String... permissions) {
        PluginCommand command = Objects.requireNonNull(plugin.getCommand(name), "Brak komendy /" + name + " w plugin.yml");
        command.setExecutor(executor);
        command.setTabCompleter(executor);
        visibility.put(command.getName(), List.of(permissions));
    }

    /** Usuwa z listy wysyłanej do klienta komendy Fine Homes, do których gracz nie ma uprawnień. */
    @EventHandler
    public void onCommandSend(PlayerCommandSendEvent event) {
        Player player = event.getPlayer();
        event.getCommands().removeIf(label -> {
            Command command = plugin.getServer().getCommandMap().getCommand(label);
            if (!(command instanceof PluginCommand pluginCommand) || pluginCommand.getPlugin() != plugin) {
                return false;
            }
            List<String> required = visibility.get(pluginCommand.getName());
            return required != null && required.stream().noneMatch(player::hasPermission);
        });
    }
}

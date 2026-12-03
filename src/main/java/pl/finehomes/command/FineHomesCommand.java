package pl.finehomes.command;

import org.bukkit.command.CommandSender;
import pl.finehomes.FineHomesPlugin;
import pl.finehomes.message.MessageKey;
import pl.finehomes.message.Placeholders;
import pl.finehomes.permission.Permissions;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** /finehomes [reload|backup] - polecenia administracyjne. */
final class FineHomesCommand extends FineCommand {

    FineHomesCommand(FineHomesPlugin plugin) {
        super(plugin, null, false);
    }

    @Override
    protected void execute(CommandSender sender, String label, String[] args) {
        if (args.length == 0) {
            if (!sender.hasPermission(Permissions.ADMIN_RELOAD) && !sender.hasPermission(Permissions.ADMIN_BACKUP)) {
                messages().send(sender, MessageKey.NO_PERMISSION);
                return;
            }
            messages().send(sender, MessageKey.HELP, Placeholders.text("version", plugin.getPluginMeta().getVersion()));
            return;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "reload" -> reload(sender);
            case "backup" -> backup(sender);
            default -> messages().send(sender, MessageKey.USAGE_FINEHOMES);
        }
    }

    private void reload(CommandSender sender) {
        if (!sender.hasPermission(Permissions.ADMIN_RELOAD)) {
            messages().send(sender, MessageKey.NO_PERMISSION);
            return;
        }
        long started = System.nanoTime();
        try {
            int warnings = plugin.reloadSettings();
            long millis = (System.nanoTime() - started) / 1_000_000;
            messages().send(sender, MessageKey.RELOAD_SUCCESS, Placeholders.text("millis", millis));
            if (warnings > 0) {
                messages().send(sender, MessageKey.RELOAD_WARNINGS, Placeholders.text("count", warnings));
            }
        } catch (Exception error) {
            plugin.getLogger().warning("Przeładowanie konfiguracji nie powiodło się: " + error.getMessage());
            messages().send(sender, MessageKey.RELOAD_FAILED, Placeholders.text("reason", String.valueOf(error.getMessage())));
        }
    }

    private void backup(CommandSender sender) {
        if (!sender.hasPermission(Permissions.ADMIN_BACKUP)) {
            messages().send(sender, MessageKey.NO_PERMISSION);
            return;
        }
        messages().send(sender, MessageKey.BACKUP_STARTED);
        plugin.backups().backupNow(true).whenCompleteAsync((file, error) -> {
            if (error != null) {
                messages().send(sender, MessageKey.BACKUP_FAILED);
            } else {
                messages().send(sender, MessageKey.BACKUP_SUCCESS, Placeholders.text("file", file.getFileName().toString()));
            }
        }, plugin.mainThread());
    }

    @Override
    protected List<String> complete(CommandSender sender, String[] args) {
        if (args.length != 1) {
            return List.of();
        }
        List<String> result = new ArrayList<>();
        if (sender.hasPermission(Permissions.ADMIN_RELOAD)) {
            result.add("reload");
        }
        if (sender.hasPermission(Permissions.ADMIN_BACKUP)) {
            result.add("backup");
        }
        return result;
    }
}

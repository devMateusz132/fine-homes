package pl.finehomes.command;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import pl.finehomes.FineHomesPlugin;
import pl.finehomes.home.HomeResolver;
import pl.finehomes.model.Home;
import pl.finehomes.model.HomeNames;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Podpowiedzi (Tab) oparte wyłącznie na danych w pamięci - bez zapytań do bazy. */
final class Completions {

    private static final int DIRECTORY_SUGGESTIONS = 30;

    private final FineHomesPlugin plugin;

    Completions(FineHomesPlugin plugin) {
        this.plugin = plugin;
    }

    List<String> ownHomes(UUID owner) {
        return plugin.registry().ownedBy(owner).stream().map(Home::name).toList();
    }

    /** Własne domy, które są komuś udostępnione. */
    List<String> ownSharedHomes(UUID owner) {
        return plugin.registry().ownedBy(owner).stream().filter(Home::isShared).map(Home::name).toList();
    }

    /**
     * Domy, do których gracz może się teleportować: własne i udostępnione (bez dopisku [shared]).
     * Gdy nazwa udostępnionego domu się powtarza, podpowiedź ma postać właściciel:nazwa.
     */
    List<String> teleportTargets(UUID viewer, String typed, boolean adminAccess) {
        Optional<HomeResolver.Qualified> qualified = typed.indexOf(HomeNames.OWNER_SEPARATOR) > 0
                ? Optional.of(new HomeResolver.Qualified(typed.substring(0, typed.indexOf(HomeNames.OWNER_SEPARATOR)), ""))
                : Optional.empty();
        List<String> result = new ArrayList<>();
        if (qualified.isPresent() && adminAccess) {
            plugin.directory().findByName(qualified.get().owner()).ifPresent(owner -> {
                String ownerName = plugin.directory().displayName(owner);
                for (Home home : plugin.registry().ownedBy(owner)) {
                    result.add(ownerName + HomeNames.OWNER_SEPARATOR + home.name());
                }
            });
        }
        List<Home> own = plugin.registry().ownedBy(viewer);
        own.forEach(home -> result.add(home.name()));
        if (!plugin.settings().sharing().enabled()) {
            return result;
        }
        List<Home> shared = plugin.registry().sharedWith(viewer);
        Map<String, Integer> occurrences = new HashMap<>();
        own.forEach(home -> occurrences.merge(home.key(), 1, Integer::sum));
        shared.forEach(home -> occurrences.merge(home.key(), 1, Integer::sum));
        for (Home home : shared) {
            String qualifiedName = plugin.directory().displayName(home.owner()) + HomeNames.OWNER_SEPARATOR + home.name();
            if (occurrences.getOrDefault(home.key(), 0) > 1 || qualified.isPresent()) {
                result.add(qualifiedName);
            } else {
                result.add(home.name());
            }
        }
        return result;
    }

    /** Nicki graczy online (widocznych dla wywołującego) oraz znanych graczy offline. */
    List<String> players(CommandSender sender, String typed, boolean includeOffline) {
        List<String> result = new ArrayList<>();
        Player viewer = sender instanceof Player player ? player : null;
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (viewer == null || viewer.canSee(online)) {
                result.add(online.getName());
            }
        }
        if (includeOffline && !typed.isEmpty()) {
            result.addAll(plugin.directory().namesStartingWith(typed, DIRECTORY_SUGGESTIONS));
        }
        return result;
    }

    /** Nicki graczy, którym udostępniono dany dom. */
    List<String> recipients(Home home) {
        return home.sharedWith().stream().map(plugin.directory()::displayName).sorted(String.CASE_INSENSITIVE_ORDER).toList();
    }
}

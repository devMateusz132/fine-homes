package pl.finehomes.home;

import pl.finehomes.model.Home;
import pl.finehomes.model.HomeNames;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Rejestr domów w pamięci z indeksami po właścicielu i po odbiorcach udostępnień.
 *
 * <p>Używany wyłącznie z głównego wątku serwera. Zawiera tylko stan potwierdzony
 * zapisem w bazie danych, więc lista domów, podpowiedzi i teleportacja nie wykonują
 * żadnych zapytań do bazy.</p>
 */
public final class HomeRegistry {

    private final Map<UUID, Home> byId = new HashMap<>();
    private final Map<UUID, TreeMap<String, Home>> byOwner = new HashMap<>();
    private final Map<UUID, Set<UUID>> sharedWith = new HashMap<>();

    public void loadAll(Collection<Home> homes) {
        byId.clear();
        byOwner.clear();
        sharedWith.clear();
        homes.forEach(this::put);
    }

    /** Dodaje dom albo zastępuje jego poprzednią wersję (po zmianie nazwy lub udostępnień). */
    public void put(Home home) {
        Home previous = byId.get(home.id());
        if (previous != null) {
            unindex(previous);
        }
        byId.put(home.id(), home);
        byOwner.computeIfAbsent(home.owner(), owner -> new TreeMap<>()).put(home.key(), home);
        for (UUID target : home.sharedWith()) {
            sharedWith.computeIfAbsent(target, key -> new HashSet<>()).add(home.id());
        }
    }

    public Optional<Home> remove(UUID homeId) {
        Home removed = byId.remove(homeId);
        if (removed != null) {
            unindex(removed);
        }
        return Optional.ofNullable(removed);
    }

    private void unindex(Home home) {
        TreeMap<String, Home> owned = byOwner.get(home.owner());
        if (owned != null) {
            owned.remove(home.key());
            if (owned.isEmpty()) {
                byOwner.remove(home.owner());
            }
        }
        for (UUID target : home.sharedWith()) {
            Set<UUID> ids = sharedWith.get(target);
            if (ids != null) {
                ids.remove(home.id());
                if (ids.isEmpty()) {
                    sharedWith.remove(target);
                }
            }
        }
    }

    public Optional<Home> byId(UUID homeId) {
        return Optional.ofNullable(byId.get(homeId));
    }

    public Optional<Home> find(UUID owner, String name) {
        TreeMap<String, Home> owned = byOwner.get(owner);
        return owned == null ? Optional.empty() : Optional.ofNullable(owned.get(HomeNames.key(name)));
    }

    /** Domy właściciela posortowane alfabetycznie. */
    public List<Home> ownedBy(UUID owner) {
        TreeMap<String, Home> owned = byOwner.get(owner);
        return owned == null ? List.of() : List.copyOf(owned.values());
    }

    public int countOwnedBy(UUID owner) {
        TreeMap<String, Home> owned = byOwner.get(owner);
        return owned == null ? 0 : owned.size();
    }

    /** Domy innych graczy udostępnione podanemu graczowi (bez określonej kolejności). */
    public List<Home> sharedWith(UUID player) {
        Set<UUID> ids = sharedWith.get(player);
        if (ids == null) {
            return List.of();
        }
        return ids.stream().map(byId::get).filter(home -> home != null).toList();
    }

    public int size() {
        return byId.size();
    }

    public int shareCount() {
        return byId.values().stream().mapToInt(home -> home.sharedWith().size()).sum();
    }
}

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
import java.util.concurrent.ConcurrentHashMap;

/**
 * Rejestr domów w pamięci z indeksami po właścicielu i po odbiorcach udostępnień.
 *
 * <p>Używany z głównego wątku serwera; wyjątkiem są metody {@code ...Snapshot}, bezpieczne
 * z dowolnego wątku. Zawiera tylko stan potwierdzony
 * zapisem w bazie danych, więc lista domów, podpowiedzi i teleportacja nie wykonują
 * żadnych zapytań do bazy.</p>
 */
public final class HomeRegistry {

    private final Map<UUID, Home> byId = new HashMap<>();
    private final Map<UUID, TreeMap<String, Home>> byOwner = new HashMap<>();
    private final Map<UUID, Set<UUID>> sharedWith = new HashMap<>();

    // Niezmienne migawki do odczytu z dowolnego wątku (placeholdery PlaceholderAPI bywają
    // odpytywane poza głównym wątkiem). Aktualizowane na głównym wątku po każdej zmianie.
    private final Map<UUID, List<Home>> ownedSnapshot = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> sharedCountSnapshot = new ConcurrentHashMap<>();

    public void loadAll(Collection<Home> homes) {
        byId.clear();
        byOwner.clear();
        sharedWith.clear();
        ownedSnapshot.clear();
        sharedCountSnapshot.clear();
        homes.forEach(this::put);
    }

    /** Dodaje dom albo zastępuje jego poprzednią wersję (po zmianie nazwy, opisu lub udostępnień). */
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
        refreshSnapshots(previous, home);
    }

    public Optional<Home> remove(UUID homeId) {
        Home removed = byId.remove(homeId);
        if (removed != null) {
            unindex(removed);
            refreshSnapshots(removed, null);
        }
        return Optional.ofNullable(removed);
    }

    private void refreshSnapshots(Home before, Home after) {
        Set<UUID> owners = new HashSet<>();
        Set<UUID> targets = new HashSet<>();
        for (Home home : new Home[] {before, after}) {
            if (home != null) {
                owners.add(home.owner());
                targets.addAll(home.sharedWith());
            }
        }
        for (UUID owner : owners) {
            List<Home> owned = ownedBy(owner);
            if (owned.isEmpty()) {
                ownedSnapshot.remove(owner);
            } else {
                ownedSnapshot.put(owner, owned);
            }
        }
        for (UUID target : targets) {
            Set<UUID> ids = sharedWith.get(target);
            if (ids == null || ids.isEmpty()) {
                sharedCountSnapshot.remove(target);
            } else {
                sharedCountSnapshot.put(target, ids.size());
            }
        }
    }

    /** Domy właściciela posortowane alfabetycznie. Bezpieczne z dowolnego wątku. */
    public List<Home> ownedSnapshot(UUID owner) {
        return ownedSnapshot.getOrDefault(owner, List.of());
    }

    /** Liczba domów udostępnionych graczowi przez innych. Bezpieczne z dowolnego wątku. */
    public int sharedCountSnapshot(UUID player) {
        return sharedCountSnapshot.getOrDefault(player, 0);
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

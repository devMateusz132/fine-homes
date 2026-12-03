package pl.finehomes.home;

import pl.finehomes.model.HomeNames;
import pl.finehomes.model.KnownPlayer;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Function;

/**
 * Katalog znanych graczy: UUID i ich aktualne nicki.
 *
 * <p>Udostępnienia są przypisane do UUID, a nick służy tylko do wyświetlania i wyszukiwania.
 * Po zmianie nicku katalog aktualizuje się przy najbliższym wejściu gracza na serwer.
 * Używany wyłącznie z głównego wątku.</p>
 */
public final class PlayerDirectory {

    private final Map<UUID, String> names = new HashMap<>();
    private final TreeMap<String, UUID> byName = new TreeMap<>();
    private final Function<UUID, String> serverNameLookup;
    private final Function<String, UUID> serverUuidLookup;

    /**
     * @param serverNameLookup nieblokujące pobranie nicku z serwera (np. z danych graczy), może zwrócić null
     * @param serverUuidLookup nieblokujące pobranie UUID po nicku z pamięci serwera, może zwrócić null
     */
    public PlayerDirectory(Function<UUID, String> serverNameLookup, Function<String, UUID> serverUuidLookup) {
        this.serverNameLookup = serverNameLookup;
        this.serverUuidLookup = serverUuidLookup;
    }

    /** Wczytuje graczy z bazy. Lista powinna być posortowana od najstarszej wizyty, by nowsze wpisy wygrywały. */
    public void load(Collection<KnownPlayer> players) {
        names.clear();
        byName.clear();
        for (KnownPlayer player : players) {
            remember(player.uuid(), player.name());
        }
    }

    /**
     * Zapamiętuje aktualny nick gracza.
     *
     * @return true, gdy gracz jest nowy albo zmienił nick
     */
    public boolean observe(UUID uuid, String name) {
        String previous = names.get(uuid);
        if (name.equals(previous)) {
            byName.put(HomeNames.key(name), uuid);
            return false;
        }
        remember(uuid, name);
        return true;
    }

    private void remember(UUID uuid, String name) {
        String previous = names.put(uuid, name);
        if (previous != null) {
            byName.remove(HomeNames.key(previous), uuid);
        }
        // Nick mógł należeć wcześniej do innego gracza - najnowsze wejście jest rozstrzygające.
        byName.put(HomeNames.key(name), uuid);
    }

    public Optional<String> knownName(UUID uuid) {
        return Optional.ofNullable(names.get(uuid));
    }

    /** Nick do wyświetlenia. Gdy gracz nie jest znany, zwraca skrócone UUID. */
    public String displayName(UUID uuid) {
        String name = names.get(uuid);
        if (name != null) {
            return name;
        }
        String fromServer = serverNameLookup.apply(uuid);
        if (fromServer != null && !fromServer.isBlank()) {
            remember(uuid, fromServer);
            return fromServer;
        }
        return uuid.toString().substring(0, 8);
    }

    /** Wyszukuje UUID po nicku (bez rozróżniania wielkości liter). */
    public Optional<UUID> findByName(String name) {
        UUID uuid = byName.get(HomeNames.key(name));
        if (uuid != null) {
            return Optional.of(uuid);
        }
        return Optional.ofNullable(serverUuidLookup.apply(name));
    }

    /** Nicki zaczynające się od podanego tekstu (do podpowiedzi), najwyżej {@code limit} wyników. */
    public List<String> namesStartingWith(String prefix, int limit) {
        String key = HomeNames.key(prefix);
        List<String> result = new ArrayList<>();
        for (Map.Entry<String, UUID> entry : byName.tailMap(key, true).entrySet()) {
            if (!entry.getKey().startsWith(key) || result.size() >= limit) {
                break;
            }
            String name = names.get(entry.getValue());
            if (name != null) {
                result.add(name);
            }
        }
        return result;
    }

    public int size() {
        return names.size();
    }
}

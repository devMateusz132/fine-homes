package pl.finehomes.config;

import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Lista światów działająca jako czarna lista (zablokowane wymienione) albo biała lista
 * (dozwolone tylko wymienione). Nazwy światów bez rozróżniania wielkości liter.
 */
public record WorldFilter(Mode mode, Set<String> worlds) {

    public enum Mode { BLACKLIST, WHITELIST }

    public WorldFilter {
        worlds = worlds.stream().map(name -> name.toLowerCase(Locale.ROOT)).collect(Collectors.toUnmodifiableSet());
    }

    public static WorldFilter allowAll() {
        return new WorldFilter(Mode.BLACKLIST, Set.of());
    }

    public boolean allows(String worldName) {
        boolean listed = worlds.contains(worldName.toLowerCase(Locale.ROOT));
        return mode == Mode.WHITELIST ? listed : !listed;
    }
}

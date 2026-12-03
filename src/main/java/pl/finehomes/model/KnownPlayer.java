package pl.finehomes.model;

import java.util.Objects;
import java.util.UUID;

/**
 * Gracz znany pluginowi: UUID i ostatnio widziany nick. Pozwala pokazywać aktualne nicki
 * odbiorców udostępnień także wtedy, gdy są offline.
 */
public record KnownPlayer(UUID uuid, String name, long lastSeen) {

    public KnownPlayer {
        Objects.requireNonNull(uuid, "uuid");
        Objects.requireNonNull(name, "name");
    }
}

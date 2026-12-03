package pl.finehomes.teleport;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.LongSupplier;

/**
 * Cooldowny teleportacji. Wygasłe wpisy są usuwane przy sprawdzaniu i okresowo,
 * więc mapa nie rośnie bez końca. Tylko główny wątek.
 */
public final class CooldownTracker {

    private static final int PRUNE_THRESHOLD = 128;

    private final Map<UUID, Long> until = new HashMap<>();
    private final LongSupplier clock;

    public CooldownTracker(LongSupplier clock) {
        this.clock = clock;
    }

    /** Pozostały czas w pełnych sekundach (zaokrąglony w górę), 0 gdy brak cooldownu. */
    public long remainingSeconds(UUID player) {
        Long end = until.get(player);
        if (end == null) {
            return 0;
        }
        long left = end - clock.getAsLong();
        if (left <= 0) {
            until.remove(player);
            return 0;
        }
        return (left + 999) / 1000;
    }

    public void start(UUID player, int seconds) {
        if (seconds <= 0) {
            return;
        }
        until.put(player, clock.getAsLong() + seconds * 1000L);
        if (until.size() > PRUNE_THRESHOLD) {
            prune();
        }
    }

    public void prune() {
        long now = clock.getAsLong();
        until.values().removeIf(end -> end <= now);
    }

    public int size() {
        return until.size();
    }

    public void clear() {
        until.clear();
    }
}

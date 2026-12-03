package pl.finehomes.command;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.LongSupplier;

/** Oczekujące potwierdzenia usunięcia domu (gdy włączone {@code homes.delete-confirmation}). Tylko główny wątek. */
public final class DeleteConfirmations {

    private record Pending(UUID homeId, long expiresAt) {
    }

    private final Map<UUID, Pending> pending = new HashMap<>();
    private final LongSupplier clock;

    public DeleteConfirmations(LongSupplier clock) {
        this.clock = clock;
    }

    public void request(UUID player, UUID homeId, int seconds) {
        pending.put(player, new Pending(homeId, clock.getAsLong() + seconds * 1000L));
    }

    /** @return true, gdy gracz ma ważne potwierdzenie dla tego domu (potwierdzenie zostaje zużyte) */
    public boolean consume(UUID player, UUID homeId) {
        Pending entry = pending.get(player);
        if (entry == null) {
            return false;
        }
        if (entry.expiresAt() < clock.getAsLong() || !entry.homeId().equals(homeId)) {
            pending.remove(player);
            return false;
        }
        pending.remove(player);
        return true;
    }

    public void clear(UUID player) {
        pending.remove(player);
    }

    public void clearAll() {
        pending.clear();
    }
}

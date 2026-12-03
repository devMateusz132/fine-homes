package pl.finehomes.home;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Blokada zmian domów jednego właściciela na czas zapisu do bazy.
 *
 * <p>Dzięki niej dwie szybkie komendy (np. dwa {@code /sethome}) nie mogą ominąć limitu
 * ani utworzyć konfliktu nazw. Zapis trwa zwykle kilka milisekund. Tylko główny wątek.</p>
 */
public final class OwnerLocks {

    private final Set<UUID> locked = new HashSet<>();

    /** @return true, gdy blokada została założona; false, gdy trwa już inna operacja */
    public boolean tryLock(UUID owner) {
        return locked.add(owner);
    }

    public void unlock(UUID owner) {
        locked.remove(owner);
    }

    public boolean isLocked(UUID owner) {
        return locked.contains(owner);
    }
}

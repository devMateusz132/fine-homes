package pl.finehomes.teleport;

import org.junit.jupiter.api.Test;
import pl.finehomes.command.DeleteConfirmations;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CooldownTrackerTest {

    private final AtomicLong now = new AtomicLong(1_000_000L);
    private final UUID player = UUID.randomUUID();

    @Test
    void countsDownAndExpires() {
        CooldownTracker cooldowns = new CooldownTracker(now::get);
        assertEquals(0, cooldowns.remainingSeconds(player));
        cooldowns.start(player, 10);
        assertEquals(10, cooldowns.remainingSeconds(player));
        now.addAndGet(9_100);
        assertEquals(1, cooldowns.remainingSeconds(player));
        now.addAndGet(900);
        assertEquals(0, cooldowns.remainingSeconds(player));
        assertEquals(0, cooldowns.size());
    }

    @Test
    void zeroCooldownIsIgnoredAndPruneRemovesExpired() {
        CooldownTracker cooldowns = new CooldownTracker(now::get);
        cooldowns.start(player, 0);
        assertEquals(0, cooldowns.size());
        for (int index = 0; index < 10; index++) {
            cooldowns.start(UUID.randomUUID(), 1);
        }
        now.addAndGet(1_000);
        cooldowns.prune();
        assertEquals(0, cooldowns.size());
    }

    @Test
    void deleteConfirmationExpiresAndIsBoundToHome() {
        DeleteConfirmations confirmations = new DeleteConfirmations(now::get);
        UUID home = UUID.randomUUID();
        assertFalse(confirmations.consume(player, home));
        confirmations.request(player, home, 15);
        assertFalse(confirmations.consume(player, UUID.randomUUID()));
        confirmations.request(player, home, 15);
        assertTrue(confirmations.consume(player, home));
        assertFalse(confirmations.consume(player, home));
        confirmations.request(player, home, 15);
        now.addAndGet(16_000);
        assertFalse(confirmations.consume(player, home));
    }
}

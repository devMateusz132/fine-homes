package pl.finehomes.home;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HomeLimitsTest {

    private static int resolve(int defaultLimit, String... granted) {
        Set<String> nodes = Set.of(granted);
        return HomeLimits.resolve(defaultLimit, nodes::contains, List.of(granted));
    }

    @Test
    void usesDefaultWithoutLimitPermissions() {
        assertEquals(3, resolve(3));
        assertEquals(3, resolve(3, "finehomes.home", "other.limit.50"));
    }

    @Test
    void highestPermissionLimitWins() {
        assertEquals(25, resolve(3, "finehomes.limit.5", "finehomes.limit.25", "finehomes.limit.10"));
        assertEquals(40, resolve(3, "finehomes.limit.40"));
    }

    @Test
    void permissionLimitReplacesDefaultEvenWhenLower() {
        assertEquals(1, resolve(3, "finehomes.limit.1"));
    }

    @Test
    void unlimitedAndBypass() {
        assertEquals(HomeLimits.UNLIMITED, resolve(3, "finehomes.limit.unlimited", "finehomes.limit.5"));
        assertEquals(HomeLimits.UNLIMITED, resolve(3, "finehomes.limit.bypass"));
        assertEquals(HomeLimits.UNLIMITED, resolve(-1));
    }

    @Test
    void ignoresMalformedNodes() {
        assertEquals(3, resolve(3, "finehomes.limit.", "finehomes.limit.abc", "finehomes.limit.-5"));
    }

    @Test
    void reachedCheck() {
        assertTrue(HomeLimits.isReached(3, 3));
        assertFalse(HomeLimits.isReached(2, 3));
        assertFalse(HomeLimits.isReached(1000, HomeLimits.UNLIMITED));
    }
}

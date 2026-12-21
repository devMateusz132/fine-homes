package pl.finehomes.hook;

import org.junit.jupiter.api.Test;
import pl.finehomes.TestSupport;
import pl.finehomes.home.HomeLimits;
import pl.finehomes.home.HomeRegistry;
import pl.finehomes.model.Home;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class HomePlaceholdersTest {

    private final UUID steve = UUID.randomUUID();
    private final UUID alex = UUID.randomUUID();
    private final UUID offline = UUID.randomUUID();
    private final HomeRegistry registry = new HomeRegistry();
    private final Map<UUID, Integer> limits = new HashMap<>(Map.of(steve, 5, alex, HomeLimits.UNLIMITED));
    private final HomePlaceholders placeholders = new HomePlaceholders(registry,
            player -> player.equals(steve) ? 7L : 0L, limits::get, () -> "∞", () -> "?");

    private void fill() {
        Home base = TestSupport.home(steve, "Baza", alex).withDescription("Główna baza");
        registry.loadAll(List.of(base, TestSupport.home(steve, "Farma"), TestSupport.home(alex, "Wieża", steve)));
    }

    @Test
    void countsAndLimits() {
        fill();
        assertEquals("2", placeholders.resolve(steve, "count"));
        assertEquals("5", placeholders.resolve(steve, "limit"));
        assertEquals("3", placeholders.resolve(steve, "remaining"));
        assertEquals("∞", placeholders.resolve(alex, "limit"));
        assertEquals("∞", placeholders.resolve(alex, "remaining"));
        assertEquals("?", placeholders.resolve(offline, "limit"));
        assertEquals("0", placeholders.resolve(offline, "count"));
        assertEquals("1", placeholders.resolve(steve, "shared"));
        assertEquals("1", placeholders.resolve(steve, "shared_out"));
        assertEquals("7", placeholders.resolve(steve, "cooldown"));
    }

    @Test
    void namesAndDescriptions() {
        fill();
        assertEquals("Baza, Farma", placeholders.resolve(steve, "homes"));
        assertEquals("Baza", placeholders.resolve(steve, "home_1"));
        assertEquals("Farma", placeholders.resolve(steve, "HOME_2"));
        assertEquals("", placeholders.resolve(steve, "home_3"));
        assertEquals("Główna baza", placeholders.resolve(steve, "description_baza"));
        assertEquals("", placeholders.resolve(steve, "description_Farma"));
        assertEquals("", placeholders.resolve(steve, "description_Wieża"));
    }

    @Test
    void unknownPlaceholdersReturnNull() {
        assertNull(placeholders.resolve(steve, "nieznany"));
        assertNull(placeholders.resolve(steve, "home_x"));
    }

    @Test
    void remainingNeverNegative() {
        limits.put(steve, 1);
        fill();
        assertEquals("0", placeholders.resolve(steve, "remaining"));
    }
}

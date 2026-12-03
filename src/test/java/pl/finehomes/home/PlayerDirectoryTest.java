package pl.finehomes.home;

import org.junit.jupiter.api.Test;
import pl.finehomes.model.KnownPlayer;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlayerDirectoryTest {

    private final UUID steve = UUID.randomUUID();
    private final UUID alex = UUID.randomUUID();

    private PlayerDirectory directory() {
        return new PlayerDirectory(uuid -> null, name -> null);
    }

    @Test
    void nameChangeUpdatesDisplayAndLookup() {
        PlayerDirectory directory = directory();
        assertTrue(directory.observe(steve, "Steve"));
        assertFalse(directory.observe(steve, "Steve"));
        assertTrue(directory.observe(steve, "SteveNowy"));

        assertEquals("SteveNowy", directory.displayName(steve));
        assertEquals(steve, directory.findByName("stevenowy").orElseThrow());
        assertTrue(directory.findByName("Steve").isEmpty());
    }

    @Test
    void newestPlayerWinsReusedName() {
        PlayerDirectory directory = directory();
        directory.load(List.of(new KnownPlayer(steve, "Gracz", 1L), new KnownPlayer(alex, "Gracz", 2L)));
        assertEquals(alex, directory.findByName("gracz").orElseThrow());
        directory.observe(steve, "Gracz");
        assertEquals(steve, directory.findByName("Gracz").orElseThrow());
    }

    @Test
    void fallsBackToServerDataAndShortUuid() {
        UUID unknown = UUID.fromString("12345678-0000-0000-0000-000000000000");
        PlayerDirectory directory = new PlayerDirectory(Map.of(alex, "Alex")::get, Map.of("notch", steve)::get);
        assertEquals("Alex", directory.displayName(alex));
        assertEquals(alex, directory.findByName("alex").orElseThrow());
        assertEquals("12345678", directory.displayName(unknown));
        assertEquals(steve, directory.findByName("notch").orElseThrow());
    }

    @Test
    void completesNamesByPrefix() {
        PlayerDirectory directory = directory();
        directory.observe(steve, "Steve");
        directory.observe(alex, "Stefan");
        directory.observe(UUID.randomUUID(), "Alex");
        assertEquals(List.of("Stefan", "Steve"), directory.namesStartingWith("ste", 10));
        assertEquals(List.of("Stefan"), directory.namesStartingWith("ST", 1));
        assertTrue(directory.namesStartingWith("zz", 10).isEmpty());
    }
}

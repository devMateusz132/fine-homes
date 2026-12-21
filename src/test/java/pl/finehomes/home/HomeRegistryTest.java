package pl.finehomes.home;

import org.junit.jupiter.api.Test;
import pl.finehomes.TestSupport;
import pl.finehomes.model.Home;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HomeRegistryTest {

    private final UUID owner = UUID.randomUUID();
    private final UUID friend = UUID.randomUUID();

    @Test
    void findsHomesIgnoringCase() {
        HomeRegistry registry = new HomeRegistry();
        Home home = TestSupport.home(owner, "Baza");
        registry.put(home);
        assertEquals(home, registry.find(owner, "baza").orElseThrow());
        assertEquals(home, registry.find(owner, "BAZA").orElseThrow());
        assertTrue(registry.find(friend, "Baza").isEmpty());
    }

    @Test
    void listsOwnHomesAlphabetically() {
        HomeRegistry registry = new HomeRegistry();
        registry.put(TestSupport.home(owner, "magazyn"));
        registry.put(TestSupport.home(owner, "Baza"));
        registry.put(TestSupport.home(owner, "farma"));
        assertEquals(List.of("Baza", "farma", "magazyn"), registry.ownedBy(owner).stream().map(Home::name).toList());
        assertEquals(3, registry.countOwnedBy(owner));
    }

    @Test
    void sharedIndexFollowsChanges() {
        HomeRegistry registry = new HomeRegistry();
        Home home = TestSupport.home(owner, "Baza", friend);
        registry.put(home);
        assertEquals(List.of(home), registry.sharedWith(friend));

        Home renamed = home.withName("Dom");
        registry.put(renamed);
        assertEquals("Dom", registry.sharedWith(friend).getFirst().name());
        assertTrue(registry.find(owner, "Baza").isEmpty());
        assertTrue(registry.find(owner, "dom").isPresent());

        registry.put(renamed.withoutShare(friend));
        assertTrue(registry.sharedWith(friend).isEmpty());
    }

    @Test
    void removingHomeRemovesItsShares() {
        HomeRegistry registry = new HomeRegistry();
        Home home = TestSupport.home(owner, "Baza", friend);
        registry.put(home);
        registry.remove(home.id());
        assertTrue(registry.sharedWith(friend).isEmpty());
        assertEquals(0, registry.countOwnedBy(owner));
        assertEquals(0, registry.size());
    }

    @Test
    void snapshotsFollowEveryChange() {
        HomeRegistry registry = new HomeRegistry();
        Home base = TestSupport.home(owner, "Baza", friend);
        Home farm = TestSupport.home(owner, "Farma");
        registry.loadAll(List.of(base, farm));
        assertEquals(List.of("Baza", "Farma"), registry.ownedSnapshot(owner).stream().map(Home::name).toList());
        assertEquals(1, registry.sharedCountSnapshot(friend));

        registry.put(farm.withShare(friend).withDescription("Pola pszenicy"));
        assertEquals(2, registry.sharedCountSnapshot(friend));
        assertEquals("Pola pszenicy", registry.ownedSnapshot(owner).get(1).description());

        registry.put(base.withoutShare(friend));
        assertEquals(1, registry.sharedCountSnapshot(friend));

        registry.remove(farm.id());
        registry.remove(base.id());
        assertTrue(registry.ownedSnapshot(owner).isEmpty());
        assertEquals(0, registry.sharedCountSnapshot(friend));
    }
}

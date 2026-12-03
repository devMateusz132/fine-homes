package pl.finehomes.home;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import pl.finehomes.TestSupport;
import pl.finehomes.model.Home;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

class HomeResolverTest {

    private final UUID steve = UUID.randomUUID();
    private final UUID alex = UUID.randomUUID();
    private final UUID notch = UUID.randomUUID();
    private HomeRegistry registry;
    private HomeResolver resolver;
    private Home steveBase;
    private Home steveFarm;
    private Home alexFarm;

    @BeforeEach
    void setUp() {
        registry = new HomeRegistry();
        PlayerDirectory directory = new PlayerDirectory(uuid -> null, name -> null);
        directory.observe(steve, "Steve");
        directory.observe(alex, "Alex");
        directory.observe(notch, "Notch");
        steveBase = TestSupport.home(steve, "Baza", notch);
        steveFarm = TestSupport.home(steve, "Farma", notch);
        alexFarm = TestSupport.home(alex, "farma", notch);
        registry.put(steveBase);
        registry.put(steveFarm);
        registry.put(alexFarm);
        registry.put(TestSupport.home(alex, "Sekret"));
        resolver = new HomeResolver(registry, directory);
    }

    @Test
    void ownHomeHasPriority() {
        HomeResolver.Found found = assertInstanceOf(HomeResolver.Found.class, resolver.forTeleport(steve, "farma", false, true));
        assertEquals(steveFarm, found.home());
        assertEquals(HomeResolver.Access.OWNER, found.access());
    }

    @Test
    void sharedHomeWithoutTagOrOwner() {
        HomeResolver.Found found = assertInstanceOf(HomeResolver.Found.class, resolver.forTeleport(notch, "baza", false, true));
        assertEquals(steveBase, found.home());
        assertEquals(HomeResolver.Access.SHARED, found.access());
    }

    @Test
    void ambiguousSharedNamesRequireOwnerPrefix() {
        HomeResolver.Ambiguous ambiguous = assertInstanceOf(HomeResolver.Ambiguous.class,
                resolver.forTeleport(notch, "Farma", false, true));
        assertEquals(2, ambiguous.candidates().size());
        HomeResolver.Found found = assertInstanceOf(HomeResolver.Found.class, resolver.forTeleport(notch, "alex:FARMA", false, true));
        assertEquals(alexFarm, found.home());
    }

    @Test
    void foreignHomeWithoutAccessLooksLikeMissing() {
        assertInstanceOf(HomeResolver.NotFound.class, resolver.forTeleport(steve, "Alex:Sekret", false, true));
        HomeResolver.Found admin = assertInstanceOf(HomeResolver.Found.class, resolver.forTeleport(steve, "Alex:Sekret", true, true));
        assertEquals(HomeResolver.Access.ADMIN, admin.access());
        assertInstanceOf(HomeResolver.UnknownOwner.class, resolver.forTeleport(steve, "Herobrine:dom", true, true));
    }

    @Test
    void disabledSharingRemovesSharedAccess() {
        assertInstanceOf(HomeResolver.NotFound.class, resolver.forTeleport(notch, "baza", false, false));
        assertInstanceOf(HomeResolver.NotFound.class, resolver.forTeleport(notch, "Steve:baza", false, false));
    }

    @Test
    void managementIsReservedForOwnerOrAdmin() {
        assertInstanceOf(HomeResolver.NotOwner.class, resolver.forManagement(notch, "baza", false));
        assertInstanceOf(HomeResolver.NotOwner.class, resolver.forManagement(notch, "Steve:baza", false));
        assertInstanceOf(HomeResolver.NotFound.class, resolver.forManagement(alex, "Steve:baza", false));
        HomeResolver.Found admin = assertInstanceOf(HomeResolver.Found.class, resolver.forManagement(alex, "Steve:baza", true));
        assertEquals(HomeResolver.Access.ADMIN, admin.access());
        HomeResolver.Found own = assertInstanceOf(HomeResolver.Found.class, resolver.forManagement(steve, "Steve:Baza", false));
        assertEquals(HomeResolver.Access.OWNER, own.access());
    }

    @Test
    void commandArgumentIsUnambiguous() {
        assertEquals("Baza", resolver.commandArgument(steveBase, steve));
        assertEquals("Steve:Baza", resolver.commandArgument(steveBase, notch));
    }

    @Test
    void splitsQualifiedNames() {
        assertEquals(new HomeResolver.Qualified("Steve", "Baza"), HomeResolver.split("Steve:Baza").orElseThrow());
        assertEquals(java.util.Optional.empty(), HomeResolver.split(":Baza"));
        assertEquals(java.util.Optional.empty(), HomeResolver.split("Steve:"));
        assertEquals(java.util.Optional.empty(), HomeResolver.split("a:b:c"));
    }
}

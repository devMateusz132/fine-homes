package pl.finehomes.home;

import pl.finehomes.model.Home;
import pl.finehomes.model.HomeNames;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Rozpoznaje dom wskazany w komendzie: {@code nazwa} albo {@code właściciel:nazwa}.
 *
 * <p>Cudze domy bez dostępu są zgłaszane jako nieznalezione, aby nie ujawniać,
 * jakie domy mają inni gracze.</p>
 */
public final class HomeResolver {

    /** Rodzaj dostępu do znalezionego domu. */
    public enum Access { OWNER, SHARED, ADMIN }

    public sealed interface Resolution permits Found, NotFound, Ambiguous, UnknownOwner, NotOwner {
    }

    public record Found(Home home, Access access) implements Resolution {
    }

    public record NotFound(String input) implements Resolution {
    }

    /** Kilka udostępnionych domów o tej samej nazwie - trzeba użyć zapisu właściciel:nazwa. */
    public record Ambiguous(String input, List<Home> candidates) implements Resolution {
    }

    public record UnknownOwner(String ownerName) implements Resolution {
    }

    /** Dom istnieje i gracz ma do niego dostęp, ale nie jest właścicielem (operacja zarezerwowana dla właściciela). */
    public record NotOwner(Home home) implements Resolution {
    }

    /** Argument rozdzielony na właściciela i nazwę domu. */
    public record Qualified(String owner, String home) {
    }

    private final HomeRegistry registry;
    private final PlayerDirectory directory;

    public HomeResolver(HomeRegistry registry, PlayerDirectory directory) {
        this.registry = registry;
        this.directory = directory;
    }

    public static Optional<Qualified> split(String input) {
        int separator = input.indexOf(HomeNames.OWNER_SEPARATOR);
        if (separator <= 0 || separator == input.length() - 1 || input.indexOf(HomeNames.OWNER_SEPARATOR, separator + 1) >= 0) {
            return Optional.empty();
        }
        return Optional.of(new Qualified(input.substring(0, separator), input.substring(separator + 1)));
    }

    /**
     * Dom, do którego gracz może się teleportować.
     *
     * @param adminAccess    gracz ma uprawnienie do teleportacji do dowolnego domu
     * @param sharingEnabled czy udostępnienia dają obecnie dostęp
     */
    public Resolution forTeleport(UUID viewer, String input, boolean adminAccess, boolean sharingEnabled) {
        Optional<Qualified> qualified = split(input);
        if (qualified.isPresent()) {
            Optional<UUID> owner = directory.findByName(qualified.get().owner());
            if (owner.isEmpty()) {
                return new UnknownOwner(qualified.get().owner());
            }
            Optional<Home> home = registry.find(owner.get(), qualified.get().home());
            if (home.isEmpty()) {
                return new NotFound(input);
            }
            if (home.get().isOwnedBy(viewer)) {
                return new Found(home.get(), Access.OWNER);
            }
            if (sharingEnabled && home.get().isSharedWith(viewer)) {
                return new Found(home.get(), Access.SHARED);
            }
            if (adminAccess) {
                return new Found(home.get(), Access.ADMIN);
            }
            return new NotFound(input);
        }

        Optional<Home> own = registry.find(viewer, input);
        if (own.isPresent()) {
            return new Found(own.get(), Access.OWNER);
        }
        if (!sharingEnabled) {
            return new NotFound(input);
        }
        String key = HomeNames.key(input);
        List<Home> shared = registry.sharedWith(viewer).stream()
                .filter(home -> home.key().equals(key))
                .sorted(Comparator.comparing(home -> HomeNames.key(directory.displayName(home.owner()))))
                .toList();
        if (shared.size() == 1) {
            return new Found(shared.getFirst(), Access.SHARED);
        }
        if (shared.size() > 1) {
            return new Ambiguous(input, shared);
        }
        return new NotFound(input);
    }

    /**
     * Dom, którym gracz może zarządzać (usuwanie, zmiana nazwy, udostępnianie).
     *
     * @param adminAccess gracz może zarządzać cudzymi domami przez zapis właściciel:nazwa
     */
    public Resolution forManagement(UUID viewer, String input, boolean adminAccess) {
        Optional<Qualified> qualified = split(input);
        if (qualified.isEmpty()) {
            Optional<Home> own = registry.find(viewer, input);
            if (own.isPresent()) {
                return new Found(own.get(), Access.OWNER);
            }
            String key = HomeNames.key(input);
            Optional<Home> sharedWithViewer = registry.sharedWith(viewer).stream()
                    .filter(home -> home.key().equals(key))
                    .findFirst();
            return sharedWithViewer.<Resolution>map(NotOwner::new).orElseGet(() -> new NotFound(input));
        }
        Optional<UUID> owner = directory.findByName(qualified.get().owner());
        if (owner.isEmpty()) {
            return new UnknownOwner(qualified.get().owner());
        }
        Optional<Home> home = registry.find(owner.get(), qualified.get().home());
        if (home.isEmpty()) {
            return new NotFound(input);
        }
        if (home.get().isOwnedBy(viewer)) {
            return new Found(home.get(), Access.OWNER);
        }
        if (adminAccess) {
            return new Found(home.get(), Access.ADMIN);
        }
        if (home.get().isSharedWith(viewer)) {
            return new NotOwner(home.get());
        }
        return new NotFound(input);
    }

    /** Zapis jednoznacznie wskazujący dom w komendach: sama nazwa dla właściciela, inaczej właściciel:nazwa. */
    public String commandArgument(Home home, UUID viewer) {
        if (home.isOwnedBy(viewer)) {
            return home.name();
        }
        return directory.displayName(home.owner()) + HomeNames.OWNER_SEPARATOR + home.name();
    }
}

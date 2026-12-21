package pl.finehomes.hook;

import pl.finehomes.home.HomeLimits;
import pl.finehomes.home.HomeRegistry;
import pl.finehomes.model.Home;
import pl.finehomes.model.HomeNames;

import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.ToLongFunction;
import java.util.stream.Collectors;

/**
 * Wartości placeholderów {@code %finehomes_...%} niezależne od PlaceholderAPI (dzięki temu
 * dają się testować bez serwera). Korzystają tylko z migawek rejestru, więc są bezpieczne
 * z dowolnego wątku.
 *
 * <ul>
 *   <li>{@code count} - liczba własnych domów,</li>
 *   <li>{@code limit} - limit domów (symbol braku limitu albo "?" dla gracza offline),</li>
 *   <li>{@code remaining} - ile domów gracz może jeszcze ustawić,</li>
 *   <li>{@code shared} - liczba domów udostępnionych graczowi przez innych,</li>
 *   <li>{@code shared_out} - liczba własnych domów udostępnionych komuś,</li>
 *   <li>{@code cooldown} - pozostały cooldown teleportacji w sekundach,</li>
 *   <li>{@code homes} - nazwy własnych domów po przecinku,</li>
 *   <li>{@code home_<n>} - nazwa n-tego domu (od 1, alfabetycznie),</li>
 *   <li>{@code description_<nazwa>} - opis własnego domu o podanej nazwie.</li>
 * </ul>
 */
public final class HomePlaceholders {

    public static final String IDENTIFIER = "finehomes";

    private static final String HOME_PREFIX = "home_";
    private static final String DESCRIPTION_PREFIX = "description_";

    private final HomeRegistry registry;
    private final ToLongFunction<UUID> cooldown;
    private final Function<UUID, Integer> limit;
    private final Supplier<String> unlimitedText;
    private final Supplier<String> unknownText;

    /**
     * @param limit         limit domów gracza; {@code null} oznacza nieznany (gracz offline),
     *                      {@link HomeLimits#UNLIMITED} oznacza brak limitu
     * @param unlimitedText tekst dla braku limitu
     * @param unknownText   tekst dla nieznanego limitu
     */
    public HomePlaceholders(HomeRegistry registry, ToLongFunction<UUID> cooldown, Function<UUID, Integer> limit,
                            Supplier<String> unlimitedText, Supplier<String> unknownText) {
        this.registry = registry;
        this.cooldown = cooldown;
        this.limit = limit;
        this.unlimitedText = unlimitedText;
        this.unknownText = unknownText;
    }

    /** Wartość placeholdera albo {@code null}, gdy placeholder nie istnieje. */
    public String resolve(UUID player, String params) {
        String key = params.toLowerCase(Locale.ROOT);
        List<Home> own = registry.ownedSnapshot(player);
        switch (key) {
            case "count" -> {
                return String.valueOf(own.size());
            }
            case "limit" -> {
                Integer value = limit.apply(player);
                if (value == null) {
                    return unknownText.get();
                }
                return value == HomeLimits.UNLIMITED ? unlimitedText.get() : String.valueOf(value);
            }
            case "remaining" -> {
                Integer value = limit.apply(player);
                if (value == null) {
                    return unknownText.get();
                }
                return value == HomeLimits.UNLIMITED ? unlimitedText.get() : String.valueOf(Math.max(0, value - own.size()));
            }
            case "shared" -> {
                return String.valueOf(registry.sharedCountSnapshot(player));
            }
            case "shared_out" -> {
                return String.valueOf(own.stream().filter(Home::isShared).count());
            }
            case "cooldown" -> {
                return String.valueOf(cooldown.applyAsLong(player));
            }
            case "homes" -> {
                return own.stream().map(Home::name).collect(Collectors.joining(", "));
            }
            default -> {
                if (key.startsWith(HOME_PREFIX)) {
                    return nthHome(own, key.substring(HOME_PREFIX.length()));
                }
                if (key.startsWith(DESCRIPTION_PREFIX)) {
                    String name = HomeNames.key(params.substring(DESCRIPTION_PREFIX.length()));
                    return own.stream().filter(home -> home.key().equals(name)).findFirst()
                            .map(Home::description).orElse("");
                }
                return null;
            }
        }
    }

    private static String nthHome(List<Home> own, String index) {
        try {
            int position = Integer.parseInt(index);
            return position >= 1 && position <= own.size() ? own.get(position - 1).name() : "";
        } catch (NumberFormatException error) {
            return null;
        }
    }
}

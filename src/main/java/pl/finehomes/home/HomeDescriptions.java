package pl.finehomes.home;

import java.util.regex.Pattern;

/**
 * Zasady opisu domu. Opis jest zwykłym tekstem (do wiadomości trafia bez interpretacji
 * formatowania), ma najwyżej {@link #MAX_LENGTH} znaków i nie zawiera znaków sterujących.
 */
public final class HomeDescriptions {

    /** Maksymalna długość opisu w znakach. */
    public static final int MAX_LENGTH = 64;

    /** Wpis, który zamiast opisu usuwa dotychczasowy opis domu. */
    public static final String CLEAR = "-";

    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private HomeDescriptions() {
    }

    /** Usuwa spacje z brzegów i zastępuje ciągi białych znaków pojedynczą spacją. */
    public static String normalize(String raw) {
        return raw == null ? "" : WHITESPACE.matcher(raw.strip()).replaceAll(" ");
    }

    /** Sprawdza znormalizowany opis. Pusty opis jest poprawny i oznacza brak opisu. */
    public static OperationStatus validate(String description) {
        if (description.codePointCount(0, description.length()) > MAX_LENGTH) {
            return OperationStatus.DESCRIPTION_TOO_LONG;
        }
        boolean invalid = description.codePoints().anyMatch(codePoint -> Character.isISOControl(codePoint)
                || Character.getType(codePoint) == Character.FORMAT
                || Character.getType(codePoint) == Character.PRIVATE_USE);
        return invalid ? OperationStatus.DESCRIPTION_INVALID : OperationStatus.SUCCESS;
    }
}

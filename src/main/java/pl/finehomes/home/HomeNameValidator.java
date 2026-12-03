package pl.finehomes.home;

import pl.finehomes.config.PluginSettings;
import pl.finehomes.model.HomeNames;

/** Sprawdzanie poprawności nazwy domu według ustawień {@code names}. */
public final class HomeNameValidator {

    private HomeNameValidator() {
    }

    public static OperationStatus validate(String name, PluginSettings.Names rules) {
        int length = name.codePointCount(0, name.length());
        if (length < rules.minLength()) {
            return OperationStatus.NAME_TOO_SHORT;
        }
        if (length > rules.maxLength()) {
            return OperationStatus.NAME_TOO_LONG;
        }
        for (int offset = 0; offset < name.length(); ) {
            int codePoint = name.codePointAt(offset);
            offset += Character.charCount(codePoint);
            if (isAlwaysForbidden(codePoint)) {
                return OperationStatus.NAME_INVALID;
            }
            if (!rules.allowedCharacter().matcher(new String(Character.toChars(codePoint))).matches()) {
                return OperationStatus.NAME_INVALID;
            }
        }
        return OperationStatus.SUCCESS;
    }

    /** Znaki zabronione niezależnie od konfiguracji (składnia komend i oznaczenie [shared]). */
    private static boolean isAlwaysForbidden(int codePoint) {
        return codePoint == HomeNames.OWNER_SEPARATOR
                || codePoint == '[' || codePoint == ']'
                || codePoint == '<' || codePoint == '>'
                || codePoint == '/' || codePoint == '\\'
                || codePoint == '"' || codePoint == '\''
                || Character.isWhitespace(codePoint)
                || Character.isISOControl(codePoint);
    }
}

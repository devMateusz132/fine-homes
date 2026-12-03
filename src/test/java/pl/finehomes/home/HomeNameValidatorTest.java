package pl.finehomes.home;

import org.junit.jupiter.api.Test;
import pl.finehomes.TestSupport;
import pl.finehomes.config.PluginSettings;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HomeNameValidatorTest {

    private final PluginSettings.Names rules = TestSupport.defaultSettings().names();

    @Test
    void acceptsLettersDigitsAndPolishCharacters() {
        assertEquals(OperationStatus.SUCCESS, HomeNameValidator.validate("Baza", rules));
        assertEquals(OperationStatus.SUCCESS, HomeNameValidator.validate("dom_2", rules));
        assertEquals(OperationStatus.SUCCESS, HomeNameValidator.validate("Żółta-chata", rules));
    }

    @Test
    void rejectsReservedCharactersEvenIfPatternAllowsThem() {
        PluginSettings.Names permissive = new PluginSettings.Names(1, 16, java.util.regex.Pattern.compile("."));
        assertEquals(OperationStatus.NAME_INVALID, HomeNameValidator.validate("gracz:dom", permissive));
        assertEquals(OperationStatus.NAME_INVALID, HomeNameValidator.validate("dom[shared]", permissive));
        assertEquals(OperationStatus.NAME_INVALID, HomeNameValidator.validate("a b", permissive));
        assertEquals(OperationStatus.NAME_INVALID, HomeNameValidator.validate("<red>x", permissive));
    }

    @Test
    void rejectsCharactersOutsideConfiguredPattern() {
        assertEquals(OperationStatus.NAME_INVALID, HomeNameValidator.validate("dom!", rules));
        assertEquals(OperationStatus.NAME_INVALID, HomeNameValidator.validate("dom.1", rules));
    }

    @Test
    void checksLengthInCharactersNotBytes() {
        PluginSettings.Names strict = new PluginSettings.Names(3, 5, rules.allowedCharacter());
        assertEquals(OperationStatus.NAME_TOO_SHORT, HomeNameValidator.validate("ab", strict));
        assertEquals(OperationStatus.SUCCESS, HomeNameValidator.validate("ąęść", strict));
        assertEquals(OperationStatus.NAME_TOO_LONG, HomeNameValidator.validate("abcdef", strict));
    }
}

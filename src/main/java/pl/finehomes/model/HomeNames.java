package pl.finehomes.model;

import java.util.Locale;

/** Pomocnicze operacje na nazwach domów. */
public final class HomeNames {

    /** Separator w zapisie {@code właściciel:dom}. Nigdy nie może wystąpić w nazwie domu. */
    public static final char OWNER_SEPARATOR = ':';

    private HomeNames() {
    }

    /** Klucz porównania nazw: bez rozróżniania wielkości liter, niezależny od języka systemu. */
    public static String key(String name) {
        return name.toLowerCase(Locale.ROOT);
    }
}

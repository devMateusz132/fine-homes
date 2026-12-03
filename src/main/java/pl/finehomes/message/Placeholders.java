package pl.finehomes.message;

import net.kyori.adventure.text.ComponentLike;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;

/** Skróty do placeholderów wiadomości. Tekst zawsze trafia jako zwykły tekst (bez formatowania). */
public final class Placeholders {

    private Placeholders() {
    }

    public static TagResolver text(String name, Object value) {
        return Placeholder.unparsed(name, String.valueOf(value));
    }

    public static TagResolver component(String name, ComponentLike value) {
        return Placeholder.component(name, value);
    }
}

package pl.finehomes.message;

import net.kyori.adventure.text.Component;
import pl.finehomes.home.PlayerDirectory;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/** Lista odbiorców udostępnienia: aktualne nicki, alfabetycznie, najwyżej {@code max}, reszta jako +N. */
public final class RecipientsFormat {

    private RecipientsFormat() {
    }

    public static Component format(MessageService messages, PlayerDirectory directory, Collection<UUID> recipients, int max) {
        List<String> names = recipients.stream()
                .map(directory::displayName)
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList();
        Component result = Component.empty();
        for (int index = 0; index < Math.min(max, names.size()); index++) {
            if (index > 0) {
                result = result.append(messages.render(MessageKey.HOMES_RECIPIENT_SEPARATOR));
            }
            result = result.append(messages.render(MessageKey.HOMES_RECIPIENT, Placeholders.text("player", names.get(index))));
        }
        if (names.size() > max) {
            result = result.append(messages.render(MessageKey.HOMES_RECIPIENTS_MORE, Placeholders.text("count", names.size() - max)));
        }
        return result;
    }
}

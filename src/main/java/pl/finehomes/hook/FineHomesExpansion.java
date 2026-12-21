package pl.finehomes.hook;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Rozszerzenie PlaceholderAPI z placeholderami {@code %finehomes_...%} (lista w {@link HomePlaceholders}).
 * Ta klasa jest ładowana tylko wtedy, gdy PlaceholderAPI jest na serwerze.
 */
final class FineHomesExpansion extends PlaceholderExpansion {

    private final HomePlaceholders placeholders;
    private final String version;

    FineHomesExpansion(HomePlaceholders placeholders, String version) {
        this.placeholders = placeholders;
        this.version = version;
    }

    @Override
    public @NotNull String getIdentifier() {
        return HomePlaceholders.IDENTIFIER;
    }

    @Override
    public @NotNull String getAuthor() {
        return "devMateusz132";
    }

    @Override
    public @NotNull String getVersion() {
        return version;
    }

    /** Rozszerzenie jest częścią pluginu, więc nie może zniknąć po /papi reload. */
    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public @Nullable String onRequest(@Nullable OfflinePlayer player, @NotNull String params) {
        if (player == null) {
            return "";
        }
        return placeholders.resolve(player.getUniqueId(), params);
    }
}

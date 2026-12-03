package pl.finehomes.model;

import java.util.Objects;
import java.util.UUID;

/**
 * Zapisana pozycja domu: świat (UUID i nazwa), współrzędne oraz kierunek patrzenia.
 * Nazwa świata pozwala odnaleźć świat odtworzony z nowym UUID.
 */
public record HomePosition(UUID worldId, String worldName, double x, double y, double z, float yaw, float pitch) {

    public HomePosition {
        Objects.requireNonNull(worldId, "worldId");
        Objects.requireNonNull(worldName, "worldName");
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
            throw new IllegalArgumentException("Współrzędne domu muszą być liczbami skończonymi");
        }
    }

    public int blockX() {
        return (int) Math.floor(x);
    }

    public int blockY() {
        return (int) Math.floor(y);
    }

    public int blockZ() {
        return (int) Math.floor(z);
    }
}

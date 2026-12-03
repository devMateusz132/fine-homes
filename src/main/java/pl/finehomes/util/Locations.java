package pl.finehomes.util;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import pl.finehomes.model.HomePosition;

/** Zamiana między zapisaną pozycją domu a lokalizacją w świecie serwera. */
public final class Locations {

    private Locations() {
    }

    public static HomePosition toPosition(Location location) {
        World world = location.getWorld();
        if (world == null) {
            throw new IllegalArgumentException("Lokalizacja bez świata");
        }
        return new HomePosition(world.getUID(), world.getName(), location.getX(), location.getY(), location.getZ(),
                location.getYaw(), location.getPitch());
    }

    /**
     * Świat domu: najpierw po UUID, a gdy świat odtworzono z nowym UUID - po nazwie.
     *
     * @return świat albo {@code null}, gdy nie istnieje lub nie jest załadowany
     */
    public static World resolveWorld(HomePosition position) {
        World world = Bukkit.getWorld(position.worldId());
        return world != null ? world : Bukkit.getWorld(position.worldName());
    }

    public static Location toLocation(World world, HomePosition position) {
        return new Location(world, position.x(), position.y(), position.z(), position.yaw(), position.pitch());
    }
}

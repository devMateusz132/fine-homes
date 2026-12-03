package pl.finehomes.teleport;

import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Location;
import org.bukkit.scheduler.BukkitTask;
import pl.finehomes.home.HomeResolver;

import java.util.UUID;

/** Teleportacja w toku: odliczanie (WARMUP) albo wykonywanie (EXECUTING). */
final class PendingTeleport {

    enum State { WARMUP, EXECUTING }

    final UUID playerId;
    final UUID homeId;
    final String homeName;
    final HomeResolver.Access access;
    final UUID startWorld;
    final double startX;
    final double startY;
    final double startZ;
    final int totalSeconds;

    int remainingSeconds;
    State state = State.WARMUP;
    BukkitTask task;
    BossBar bossBar;

    PendingTeleport(UUID playerId, UUID homeId, String homeName, HomeResolver.Access access, Location start, int seconds) {
        this.playerId = playerId;
        this.homeId = homeId;
        this.homeName = homeName;
        this.access = access;
        this.startWorld = start.getWorld().getUID();
        this.startX = start.getX();
        this.startY = start.getY();
        this.startZ = start.getZ();
        this.totalSeconds = seconds;
        this.remainingSeconds = seconds;
    }

    /** Czy gracz oddalił się od miejsca startu bardziej niż próg (obrót kamery nie zmienia pozycji). */
    boolean movedAway(Location location, double threshold) {
        if (location.getWorld() == null || !location.getWorld().getUID().equals(startWorld)) {
            return true;
        }
        double dx = location.getX() - startX;
        double dy = location.getY() - startY;
        double dz = location.getZ() - startZ;
        return dx * dx + dy * dy + dz * dz > threshold * threshold;
    }

    void cancelTask() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }
}

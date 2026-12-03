package pl.finehomes.teleport;

import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.util.BoundingBox;
import pl.finehomes.config.PluginSettings;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

/**
 * Sprawdzanie i wyszukiwanie bezpiecznego miejsca teleportacji.
 *
 * <p>Najpierw asynchronicznie ładowane są wyłącznie chunki w zadanym promieniu
 * (najwyżej 3 x 3 chunki przy maksymalnym promieniu 16), potem na głównym wątku
 * sprawdzane są kolejne pozycje, od najbliższej zapisanemu miejscu.</p>
 */
public final class SafeLocationFinder {

    private static final double HALF_WIDTH = 0.299;
    private static final double HEIGHT = 1.799;
    private static final double EPSILON = 0.001;

    private final Executor mainThread;
    private int cachedRadius = -1;
    private int cachedVertical = -1;
    private int[][] cachedOffsets = new int[0][];

    public SafeLocationFinder(Executor mainThread) {
        this.mainThread = mainThread;
    }

    /**
     * Zwraca bezpieczne miejsce (zapisane albo najbliższe bezpieczne) lub {@code null}, gdy go nie ma.
     * Future kończy się na głównym wątku.
     */
    public CompletableFuture<Location> find(Location target, PluginSettings.Safety rules) {
        World world = target.getWorld();
        int radius = rules.searchNearby() ? rules.searchRadius() : 0;
        int blockX = target.getBlockX();
        int blockZ = target.getBlockZ();
        int targetChunkX = blockX >> 4;
        int targetChunkZ = blockZ >> 4;
        List<CompletableFuture<Chunk>> loads = new ArrayList<>();
        for (int chunkX = (blockX - radius - 1) >> 4; chunkX <= (blockX + radius + 1) >> 4; chunkX++) {
            for (int chunkZ = (blockZ - radius - 1) >> 4; chunkZ <= (blockZ + radius + 1) >> 4; chunkZ++) {
                // Chunk domu może zostać wygenerowany, sąsiednie tylko załadowane, jeśli już istnieją.
                boolean generate = chunkX == targetChunkX && chunkZ == targetChunkZ;
                loads.add(world.getChunkAtAsync(chunkX, chunkZ, generate));
            }
        }
        return CompletableFuture.allOf(loads.toArray(new CompletableFuture<?>[0]))
                .thenApplyAsync(ignored -> findLoaded(target, rules), mainThread);
    }

    /** Wyszukiwanie wyłącznie w załadowanych chunkach (główny wątek, bez ładowania nowych chunków). */
    public Location findLoaded(Location target, PluginSettings.Safety rules) {
        World world = target.getWorld();
        if (isLoaded(world, target.getX(), target.getZ()) && isSafe(world, target.getX(), target.getY(), target.getZ(), rules)) {
            return target;
        }
        if (!rules.searchNearby()) {
            return null;
        }
        int baseX = target.getBlockX();
        int baseY = target.getBlockY();
        int baseZ = target.getBlockZ();
        for (int[] offset : offsets(rules.searchRadius(), rules.verticalRange())) {
            double x = baseX + offset[0] + 0.5;
            double y = baseY + offset[1];
            double z = baseZ + offset[2] + 0.5;
            if (!isLoaded(world, x, z)) {
                continue;
            }
            if (isSafe(world, x, y, z, rules)) {
                return new Location(world, x, y, z, target.getYaw(), target.getPitch());
            }
        }
        return null;
    }

    /** Czy gracz może bezpiecznie stanąć w danym miejscu (chunk musi być załadowany). */
    public boolean isSafe(World world, double x, double y, double z, PluginSettings.Safety rules) {
        if (y < world.getMinHeight() || y + HEIGHT > world.getMaxHeight()) {
            return false;
        }
        if (!world.getWorldBorder().isInside(new Location(world, x, y, z))) {
            return false;
        }
        int blockX = (int) Math.floor(x);
        int blockY = (int) Math.floor(y);
        int blockZ = (int) Math.floor(z);
        if (rules.blockDangerous()) {
            Block feet = world.getBlockAt(blockX, blockY, blockZ);
            Block below = world.getBlockAt(blockX, (int) Math.floor(y - EPSILON * 10), blockZ);
            if (isDangerous(feet, rules) || isDangerous(below, rules)) {
                return false;
            }
            if (rules.checkHeadroom() && isDangerous(world.getBlockAt(blockX, (int) Math.floor(y + 1.0), blockZ), rules)) {
                return false;
            }
        }
        double top = rules.checkHeadroom() ? HEIGHT : 0.9;
        BoundingBox body = new BoundingBox(x - HALF_WIDTH, y + EPSILON, z - HALF_WIDTH, x + HALF_WIDTH, y + top, z + HALF_WIDTH);
        if (world.hasCollisionsIn(body)) {
            return false;
        }
        if (rules.checkGround()) {
            BoundingBox ground = new BoundingBox(x - HALF_WIDTH, y - 0.1, z - HALF_WIDTH, x + HALF_WIDTH, y - EPSILON, z + HALF_WIDTH);
            return world.hasCollisionsIn(ground);
        }
        if (rules.blockVoid()) {
            return hasBlockBelow(world, blockX, blockY - 1, blockZ);
        }
        return true;
    }

    private static boolean isDangerous(Block block, PluginSettings.Safety rules) {
        Material type = block.getType();
        return rules.dangerousBlocks().contains(type);
    }

    private static boolean hasBlockBelow(World world, int x, int startY, int z) {
        for (int y = startY; y >= world.getMinHeight(); y--) {
            if (!world.getBlockAt(x, y, z).isPassable()) {
                return true;
            }
        }
        return false;
    }

    private static boolean isLoaded(World world, double x, double z) {
        return world.isChunkLoaded((int) Math.floor(x) >> 4, (int) Math.floor(z) >> 4);
    }

    /** Przesunięcia (x, y, z) posortowane od najbliższego; ruch w pionie liczy się podwójnie. */
    private int[][] offsets(int radius, int vertical) {
        if (radius == cachedRadius && vertical == cachedVertical) {
            return cachedOffsets;
        }
        List<int[]> list = new ArrayList<>();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                for (int dy = -vertical; dy <= vertical; dy++) {
                    list.add(new int[]{dx, dy, dz});
                }
            }
        }
        list.sort(Comparator.<int[]>comparingInt(o -> o[0] * o[0] + o[2] * o[2] + 2 * o[1] * o[1])
                .thenComparingInt(o -> o[1] < 0 ? 1 : 0));
        cachedOffsets = list.toArray(int[][]::new);
        cachedRadius = radius;
        cachedVertical = vertical;
        return cachedOffsets;
    }
}

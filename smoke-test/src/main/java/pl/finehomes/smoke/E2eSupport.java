package pl.finehomes.smoke;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.permissions.PermissionAttachment;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Tryb testów z botami (-Dfinehomes.e2e=true): przygotowuje zamknięte platformy w trzech wymiarach
 * i udostępnia komendę /fhtest, którą boty sterują środowiskiem testu (teleport, uprawnienia,
 * obrażenia, zatrzymanie serwera). Używane wyłącznie na serwerze testowym w CI.
 */
final class E2eSupport implements CommandExecutor, Listener {

    private final JavaPlugin plugin;
    private final Map<UUID, PermissionAttachment> attachments = new HashMap<>();

    E2eSupport(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    void start() {
        World overworld = Bukkit.getWorlds().getFirst();
        World nether = world(World.Environment.NETHER);
        World end = world(World.Environment.THE_END);
        for (int[] spot : List.of(new int[]{64, 180, 64}, new int[]{96, 180, 96}, new int[]{128, 180, 128})) {
            platform(overworld, spot[0], spot[1], spot[2]);
        }
        platform(nether, 64, 100, 64);
        platform(end, 200, 80, 200);
        Bukkit.getPluginManager().registerEvents(this, plugin);
        try {
            Files.createDirectories(plugin.getDataPath());
            Files.writeString(plugin.getDataPath().resolve("e2e-ready"), "ready", StandardCharsets.UTF_8);
        } catch (IOException error) {
            plugin.getLogger().severe("Nie można zapisać znacznika e2e-ready: " + error.getMessage());
        }
        plugin.getLogger().info("[E2E] Serwer gotowy na boty");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            return false;
        }
        switch (args[0]) {
            case "stop" -> Bukkit.getScheduler().runTask(plugin, Bukkit::shutdown);
            case "tp" -> {
                if (sender instanceof Player player && args.length == 5) {
                    World world = Bukkit.getWorld(args[1]);
                    Location target = new Location(world, Double.parseDouble(args[2]) + 0.5, Double.parseDouble(args[3]),
                            Double.parseDouble(args[4]) + 0.5);
                    player.teleportAsync(target, PlayerTeleportEvent.TeleportCause.COMMAND)
                            .thenRun(() -> player.sendMessage("[fhtest] tp ok " + args[1]));
                }
            }
            case "perm" -> {
                if (sender instanceof Player player && args.length == 3) {
                    PermissionAttachment attachment = attachments.computeIfAbsent(player.getUniqueId(),
                            id -> player.addAttachment(plugin));
                    if (args[2].equals("unset")) {
                        attachment.unsetPermission(args[1]);
                    } else {
                        attachment.setPermission(args[1], Boolean.parseBoolean(args[2]));
                    }
                    player.recalculatePermissions();
                    player.updateCommands();
                    player.sendMessage("[fhtest] perm ok " + args[1] + "=" + args[2]);
                }
            }
            case "damage" -> {
                if (sender instanceof Player player) {
                    player.damage(1.0);
                }
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        PermissionAttachment attachment = attachments.remove(event.getPlayer().getUniqueId());
        if (attachment != null) {
            event.getPlayer().removeAttachment(attachment);
        }
    }

    private static World world(World.Environment environment) {
        return Bukkit.getWorlds().stream().filter(world -> world.getEnvironment() == environment).findFirst().orElseThrow();
    }

    private void platform(World world, int x, int y, int z) {
        world.getChunkAt(x >> 4, z >> 4);
        world.addPluginChunkTicket(x >> 4, z >> 4, plugin);
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                boolean wall = Math.abs(dx) == 3 || Math.abs(dz) == 3;
                world.getBlockAt(x + dx, y - 1, z + dz).setType(Material.STONE, false);
                world.getBlockAt(x + dx, y + 4, z + dz).setType(Material.STONE, false);
                for (int dy = 0; dy <= 3; dy++) {
                    world.getBlockAt(x + dx, y + dy, z + dz).setType(wall ? Material.STONE : Material.AIR, false);
                }
            }
        }
    }
}

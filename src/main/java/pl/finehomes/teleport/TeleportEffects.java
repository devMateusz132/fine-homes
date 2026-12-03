package pl.finehomes.teleport;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import pl.finehomes.config.PluginSettings;
import pl.finehomes.message.MessageKey;
import pl.finehomes.message.MessageService;
import pl.finehomes.message.Placeholders;

import java.util.function.Supplier;

/**
 * Lekkie efekty teleportacji: dźwięki tylko dla gracza, pasek akcji i pasek bossa
 * aktualizowane raz na sekundę oraz jednorazowe cząsteczki przy starcie i przybyciu.
 * Każdy element można wyłączyć w config.yml.
 */
public final class TeleportEffects {

    private final MessageService messages;
    private final Supplier<PluginSettings> settings;

    public TeleportEffects(MessageService messages, Supplier<PluginSettings> settings) {
        this.messages = messages;
        this.settings = settings;
    }

    void warmupStarted(Player player, PendingTeleport teleport) {
        PluginSettings.Effects effects = settings.get().effects();
        if (effects.startSound().enabled()) {
            player.playSound(effects.startSound().sound());
        }
        PluginSettings.BossBarEffect bar = effects.bossBar();
        if (bar.enabled()) {
            teleport.bossBar = BossBar.bossBar(bossBarTitle(teleport), 1.0f, bar.color(), bar.overlay());
            player.showBossBar(teleport.bossBar);
        }
        warmupTick(player, teleport);
    }

    void warmupTick(Player player, PendingTeleport teleport) {
        PluginSettings.Effects effects = settings.get().effects();
        if (effects.actionBar()) {
            player.sendActionBar(messages.render(MessageKey.TELEPORT_ACTIONBAR,
                    Placeholders.text("home", teleport.homeName),
                    Placeholders.text("seconds", teleport.remainingSeconds)));
        }
        if (teleport.bossBar != null) {
            float progress = teleport.totalSeconds <= 0 ? 0f : (float) teleport.remainingSeconds / teleport.totalSeconds;
            teleport.bossBar.progress(Math.max(0f, Math.min(1f, progress)));
            teleport.bossBar.name(bossBarTitle(teleport));
        }
    }

    /** Sprząta pasek bossa i pasek akcji (po zakończeniu odliczania, anulowaniu lub wyjściu gracza). */
    void warmupEnded(Player player, PendingTeleport teleport) {
        if (teleport.bossBar != null) {
            player.hideBossBar(teleport.bossBar);
            teleport.bossBar = null;
        }
        if (settings.get().effects().actionBar()) {
            player.sendActionBar(Component.empty());
        }
    }

    void cancelled(Player player, PendingTeleport teleport) {
        warmupEnded(player, teleport);
        PluginSettings.SoundEffect sound = settings.get().effects().cancelSound();
        if (sound.enabled()) {
            player.playSound(sound.sound());
        }
    }

    void arrived(Player player, Location from, Location to) {
        PluginSettings.Effects effects = settings.get().effects();
        if (effects.finishSound().enabled()) {
            player.playSound(effects.finishSound().sound());
        }
        PluginSettings.ParticleEffect particles = effects.particles();
        if (particles.enabled()) {
            burst(from, particles);
            burst(to, particles);
        }
    }

    private static void burst(Location location, PluginSettings.ParticleEffect particles) {
        World world = location.getWorld();
        if (world == null || !world.isChunkLoaded(location.getBlockX() >> 4, location.getBlockZ() >> 4)) {
            return;
        }
        world.spawnParticle(particles.type(), location.getX(), location.getY() + 1.0, location.getZ(),
                particles.count(), 0.3, 0.6, 0.3, 0.05);
    }

    private Component bossBarTitle(PendingTeleport teleport) {
        return messages.render(MessageKey.TELEPORT_BOSSBAR,
                Placeholders.text("home", teleport.homeName),
                Placeholders.text("seconds", teleport.remainingSeconds));
    }
}

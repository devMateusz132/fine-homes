package pl.finehomes.config;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.sound.Sound;
import org.bukkit.Material;
import org.bukkit.Particle;

import java.util.Set;
import java.util.regex.Pattern;

/**
 * Niezmienna migawka ustawień z {@code config.yml}. Po przeładowaniu powstaje nowy obiekt,
 * więc kod nigdy nie widzi połowicznie wczytanej konfiguracji.
 */
public record PluginSettings(
        General general,
        Limits limits,
        Names names,
        Sharing sharing,
        Teleport teleport,
        Effects effects,
        Safety safety,
        Worlds worlds,
        Homes homes,
        Gui gui,
        Storage storage) {

    public record General(String displayName, boolean prefixEnabled, String prefixFormat, boolean debug) {
    }

    /** @param defaultLimit domyślny limit domów, {@code -1} oznacza brak limitu */
    public record Limits(boolean creationEnabled, int defaultLimit) {
    }

    /** @param allowedCharacter wzorzec pojedynczego dozwolonego znaku */
    public record Names(int minLength, int maxLength, Pattern allowedCharacter) {
    }

    public enum RecipientsMode { NAMES, COUNT }

    /** @param maxRecipients maksymalna liczba odbiorców jednego domu, {@code -1} oznacza brak limitu */
    public record Sharing(boolean enabled, int maxRecipients, boolean allowOfflinePlayers, boolean notifyTarget,
                          String sharedTag, boolean showOwner, boolean showRecipients,
                          RecipientsMode recipientsMode, int maxNames) {
    }

    public record Teleport(int warmupSeconds, int cooldownSeconds, boolean cancelOnMove, double moveThreshold,
                           boolean cancelOnDamage, boolean cancelOnQuit) {
    }

    /** @param sound dźwięk albo {@code null}, gdy wyłączony */
    public record SoundEffect(Sound sound) {

        public boolean enabled() {
            return sound != null;
        }
    }

    public record BossBarEffect(boolean enabled, BossBar.Color color, BossBar.Overlay overlay) {
    }

    public record ParticleEffect(boolean enabled, Particle type, int count) {
    }

    public record Effects(boolean actionBar, BossBarEffect bossBar, SoundEffect startSound, SoundEffect finishSound,
                          SoundEffect cancelSound, ParticleEffect particles) {
    }

    public record Safety(boolean enabled, boolean searchNearby, int searchRadius, int verticalRange,
                         boolean checkHeadroom, boolean checkGround, boolean blockDangerous, boolean blockVoid,
                         Set<Material> dangerousBlocks) {
    }

    public record Worlds(WorldFilter sethome, WorldFilter teleport) {
    }

    public record Homes(boolean deleteConfirmation, int confirmationSeconds) {
    }

    public record Gui(boolean enabled, boolean openOnHomesCommand, boolean showRecipientNames, int maxRecipientNames,
                      Material ownHome, Material sharedHome, Material unavailableHome) {
    }

    public record Storage(String type, String file, boolean backupsEnabled, int backupIntervalMinutes, int backupKeep) {
    }
}

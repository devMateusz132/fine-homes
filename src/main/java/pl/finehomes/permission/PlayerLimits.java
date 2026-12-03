package pl.finehomes.permission;

import org.bukkit.permissions.PermissionAttachmentInfo;
import org.bukkit.permissions.Permissible;
import pl.finehomes.home.HomeLimits;

import java.util.ArrayList;
import java.util.List;

/** Limit domów gracza wyliczany z jego aktualnych uprawnień (przy każdym użyciu). */
public final class PlayerLimits {

    private PlayerLimits() {
    }

    public static int homeLimit(Permissible player, int defaultLimit) {
        List<String> granted = new ArrayList<>();
        for (PermissionAttachmentInfo info : player.getEffectivePermissions()) {
            if (info.getValue() && info.getPermission().startsWith(Permissions.LIMIT_PREFIX)) {
                granted.add(info.getPermission());
            }
        }
        return HomeLimits.resolve(defaultLimit, player::hasPermission, granted);
    }
}

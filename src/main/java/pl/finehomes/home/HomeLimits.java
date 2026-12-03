package pl.finehomes.home;

import pl.finehomes.permission.Permissions;

import java.util.function.Predicate;

/**
 * Wyznaczanie limitu domów gracza na podstawie uprawnień.
 *
 * <p>Kolejność: {@code finehomes.limit.bypass} lub {@code finehomes.limit.unlimited} oznacza brak limitu.
 * W przeciwnym razie obowiązuje najwyższa liczba z uprawnień {@code finehomes.limit.<liczba>},
 * a gdy gracz nie ma żadnego z nich - limit domyślny z konfiguracji.</p>
 */
public final class HomeLimits {

    public static final int UNLIMITED = -1;
    private static final String PREFIX = Permissions.LIMIT_PREFIX;

    private HomeLimits() {
    }

    /**
     * @param defaultLimit         limit z konfiguracji ({@code -1} oznacza brak limitu)
     * @param hasPermission        sprawdzenie pojedynczego uprawnienia
     * @param grantedPermissions   węzły uprawnień nadane graczowi z wartością true
     */
    public static int resolve(int defaultLimit, Predicate<String> hasPermission, Iterable<String> grantedPermissions) {
        if (hasPermission.test(Permissions.LIMIT_BYPASS) || hasPermission.test(Permissions.LIMIT_UNLIMITED)) {
            return UNLIMITED;
        }
        int best = Integer.MIN_VALUE;
        for (String node : grantedPermissions) {
            if (node.length() <= PREFIX.length() || !node.regionMatches(true, 0, PREFIX, 0, PREFIX.length())) {
                continue;
            }
            String suffix = node.substring(PREFIX.length());
            if (!suffix.chars().allMatch(Character::isDigit) || suffix.length() > 7) {
                continue;
            }
            best = Math.max(best, Integer.parseInt(suffix));
        }
        if (best != Integer.MIN_VALUE) {
            return best;
        }
        return defaultLimit < 0 ? UNLIMITED : defaultLimit;
    }

    public static boolean isReached(int count, int limit) {
        return limit != UNLIMITED && count >= limit;
    }
}

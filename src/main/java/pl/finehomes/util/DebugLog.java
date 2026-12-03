package pl.finehomes.util;

import java.util.function.Supplier;
import java.util.logging.Logger;

/** Szczegółowe logi włączane opcją {@code plugin.debug}. Treść liczona tylko gdy tryb jest aktywny. */
public final class DebugLog {

    private final Logger logger;
    private volatile boolean enabled;

    public DebugLog(Logger logger) {
        this.logger = logger;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public boolean enabled() {
        return enabled;
    }

    public void log(Supplier<String> message) {
        if (enabled) {
            logger.info("[debug] " + message.get());
        }
    }
}

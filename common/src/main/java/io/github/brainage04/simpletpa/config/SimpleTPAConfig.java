package io.github.brainage04.simpletpa.config;

import com.google.gson.annotations.SerializedName;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

public final class SimpleTPAConfig {
    public static final String AUTO_ACCEPT_KEY = "auto_accept";

    private static final String LANDING_CHECKS_KEY = "landing_checks";
    private static final String RESET_FALL_KEY = "reset_fall";

    public static final List<Setting> SETTINGS =
            List.of(
                    new Setting(
                            AUTO_ACCEPT_KEY,
                            "Auto Accept",
                            SimpleTPAConfig::autoAccept,
                            SimpleTPAConfig::setAutoAccept),
                    new Setting(
                            LANDING_CHECKS_KEY,
                            "Landing Checks",
                            SimpleTPAConfig::landingChecks,
                            (config, value) -> config.landingChecks = value),
                    new Setting(
                            RESET_FALL_KEY,
                            "Reset Fall",
                            SimpleTPAConfig::resetFall,
                            (config, value) -> config.resetFall = value));

    public record Setting(
            String key,
            String label,
            Predicate<SimpleTPAConfig> read,
            BiConsumer<SimpleTPAConfig, Boolean> write) {
        public MutableComponent displayName() {
            return Component.translatableWithFallback("config.simpletpa." + this.key, this.label);
        }

        public boolean enabled() {
            return this.read.test(SimpleTPAConfigManager.config());
        }
    }

    @SerializedName(AUTO_ACCEPT_KEY)
    private boolean autoAccept = true;

    @SerializedName(LANDING_CHECKS_KEY)
    private boolean landingChecks = true;

    @SerializedName(RESET_FALL_KEY)
    private boolean resetFall = true;

    public boolean landingChecks() {
        return this.landingChecks;
    }

    public boolean resetFall() {
        return this.resetFall;
    }

    public boolean autoAccept() {
        return this.autoAccept;
    }

    public void setAutoAccept(final boolean autoAccept) {
        this.autoAccept = autoAccept;
    }
}

package io.github.brainage04.simpletpa.config;

import com.google.gson.annotations.SerializedName;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

public final class SimpleTPAConfig {
    public static final String AUTO_ACCEPT_KEY = "auto_accept";

    /** The setting's name in chat, for players without the mod too. */
    public static MutableComponent autoAcceptName() {
        return Component.translatableWithFallback("config.simpletpa.auto_accept", "Auto Accept");
    }

    @SerializedName(AUTO_ACCEPT_KEY)
    private boolean autoAccept = true;

    public boolean autoAccept() {
        return this.autoAccept;
    }

    public void setAutoAccept(final boolean autoAccept) {
        this.autoAccept = autoAccept;
    }
}

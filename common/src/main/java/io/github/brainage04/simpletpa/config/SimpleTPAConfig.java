package io.github.brainage04.simpletpa.config;

import com.google.gson.annotations.SerializedName;

public final class SimpleTPAConfig {
    public static final String AUTO_ACCEPT_KEY = "auto_accept";

    @SerializedName(AUTO_ACCEPT_KEY)
    private boolean autoAccept = true;

    public boolean autoAccept() {
        return this.autoAccept;
    }

    public void setAutoAccept(final boolean autoAccept) {
        this.autoAccept = autoAccept;
    }
}

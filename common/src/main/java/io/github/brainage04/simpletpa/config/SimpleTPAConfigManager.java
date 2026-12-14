package io.github.brainage04.simpletpa.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import io.github.brainage04.brainagelib.storage.ConfigFile;
import io.github.brainage04.simpletpa.SimpleTPA;
import java.nio.file.Path;

/**
 * The {@code simpletpa.json} settings. A file that fails to load keeps the values in effect and is
 * not overwritten until a later reload succeeds; changes made meanwhile apply for the session only.
 */
public final class SimpleTPAConfigManager {
    public static final String FILE_NAME = "simpletpa.json";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static ConfigFile<SimpleTPAConfig> file;

    private SimpleTPAConfigManager() {}

    public static synchronized void initialize(final Path configDirectory) {
        file =
                ConfigFile.builder(
                                configDirectory.resolve(FILE_NAME),
                                GSON,
                                SimpleTPAConfig.class,
                                new SimpleTPAConfig())
                        .decoder(SimpleTPAConfigManager::decode)
                        .description("SimpleTPA configuration")
                        .logger(SimpleTPA.LOGGER)
                        .build();
        file.loadOrCreate();
    }

    public static SimpleTPAConfig config() {
        return file.value();
    }

    public static boolean autoAccept() {
        return config().autoAccept();
    }

    /** Applies the value at once and returns whether it was saved. */
    public static boolean setAutoAccept(final boolean autoAccept) {
        config().setAutoAccept(autoAccept);
        return file.save();
    }

    /** Returns whether the file loaded; when it did not, the values in effect are unchanged. */
    public static boolean reload() {
        return file.reload();
    }

    private static SimpleTPAConfig decode(final JsonElement document) {
        if (!(document instanceof JsonObject object)) {
            throw new JsonParseException("Expected a JSON object");
        }
        final JsonElement autoAccept = object.get(SimpleTPAConfig.AUTO_ACCEPT_KEY);
        if (autoAccept != null
                && !(autoAccept.isJsonPrimitive() && autoAccept.getAsJsonPrimitive().isBoolean())) {
            throw new JsonParseException(
                    SimpleTPAConfig.AUTO_ACCEPT_KEY + " must be true or false");
        }
        return GSON.fromJson(object, SimpleTPAConfig.class);
    }
}

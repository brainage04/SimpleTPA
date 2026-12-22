package io.github.brainage04.simpletpa.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import io.github.brainage04.brainagelib.storage.ConfigFile;
import io.github.brainage04.brainagelib.storage.JsonFile;
import io.github.brainage04.simpletpa.SimpleTPA;
import java.nio.file.Path;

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

    /** A file that fails to load keeps the values in effect; a missing one is recreated. */
    public static EnumReloadResult reload() {
        return switch (file.loadOrCreate()) {
            case JsonFile.ILoadResult.Loaded<SimpleTPAConfig> loaded -> EnumReloadResult.LOADED;
            case JsonFile.ILoadResult.Missing<SimpleTPAConfig> missing ->
                    EnumReloadResult.RECREATED;
            default -> EnumReloadResult.FAILED;
        };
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

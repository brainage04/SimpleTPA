package io.github.brainage04.simpletpa.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import io.github.brainage04.brainagelib.storage.JsonFile;
import io.github.brainage04.simpletpa.SimpleTPA;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;

/**
 * Whether each player's TP requests wait while the drop below the player they teleport to would
 * hurt them. On for everyone until they turn it off; a file that fails to load is never
 * overwritten, and nothing is saved unless {@link #load} ran in this server run, as for {@link
 * InstantTpaWhitelist}.
 */
public final class SafetyPreference {
    public static final String FILE_NAME = "simpletpa-safety.json";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final TypeToken<Map<String, Boolean>> FILE_TYPE = new TypeToken<>() {};
    private static final Map<UUID, Boolean> REFUSES_DANGEROUS_DROP = new HashMap<>();
    private static JsonFile<Map<String, Boolean>> file;
    private static boolean reloadFailed;

    private SafetyPreference() {}

    public static synchronized boolean load(final Path path) {
        file = safetyFile(path);
        reloadFailed = false;
        return reload();
    }

    /**
     * Re-reads the file, and returns whether it loaded. A file that fails to load keeps the
     * choices and blocks {@link #save} until a later reload succeeds; a missing file keeps them.
     */
    public static synchronized boolean reload() {
        if (file == null) {
            return false;
        }

        final JsonFile.LoadResult<Map<String, Boolean>> result = file.load();
        if (result instanceof JsonFile.LoadResult.Missing<Map<String, Boolean>>) {
            reloadFailed = false;
            return true;
        }
        if (!(result
                        instanceof
                        JsonFile.LoadResult.Loaded<Map<String, Boolean>>(
                                Map<String, Boolean> saved))
                || saved == null) {
            reloadFailed = true;
            return false;
        }
        reloadFailed = false;
        REFUSES_DANGEROUS_DROP.clear();

        for (Map.Entry<String, Boolean> entry : saved.entrySet()) {
            final UUID player = parseUuid(entry.getKey());
            if (player != null && entry.getValue() != null) {
                REFUSES_DANGEROUS_DROP.put(player, entry.getValue());
            }
        }
        return true;
    }

    public static synchronized boolean save() {
        if (file == null || reloadFailed) {
            return false;
        }

        final Map<String, Boolean> saved = new TreeMap<>();
        REFUSES_DANGEROUS_DROP.forEach((player, refuses) -> saved.put(player.toString(), refuses));
        return file.save(saved).saved();
    }

    /** Forgets the loaded file and choices, so nothing is saved until the next {@link #load}. */
    public static synchronized void unload() {
        file = null;
        reloadFailed = false;
        REFUSES_DANGEROUS_DROP.clear();
    }

    private static JsonFile<Map<String, Boolean>> safetyFile(final Path path) {
        return JsonFile.builder(path, GSON, FILE_TYPE)
                .description("SimpleTPA safety preferences")
                .logger(SimpleTPA.LOGGER)
                .build();
    }

    /** Whether {@code player}'s requests are refused while the drop below the target would hurt. */
    public static synchronized boolean refusesDangerousDrop(final ServerPlayer player) {
        return REFUSES_DANGEROUS_DROP.getOrDefault(player.getUUID(), true);
    }

    public static synchronized boolean setRefusesDangerousDrop(
            final ServerPlayer player, final boolean refuses) {
        final Boolean previous = REFUSES_DANGEROUS_DROP.put(player.getUUID(), refuses);
        return (previous == null || previous) != refuses;
    }

    private static UUID parseUuid(final String value) {
        if (value == null) {
            return null;
        }

        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }
}

package io.github.brainage04.simpletpa.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import io.github.brainage04.brainagelib.storage.JsonFile;
import io.github.brainage04.simpletpa.SimpleTPA;
import io.github.brainage04.simpletpa.config.EnumReloadResult;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.stream.Collectors;
import net.minecraft.server.level.ServerPlayer;

/**
 * Accept-all is an entry whose uuid is {@value #ACCEPT_ALL_MARKER}. Files written before accept-all
 * existed load unchanged, and older versions skip the marker entry because it is not a valid UUID.
 * A file that fails to load is never overwritten; changes then apply until the server stops.
 *
 * <p>Nothing is saved unless {@link #load} ran in this server run. Fabric fires SERVER_STOPPING at
 * the head of {@code stopServer}, which vanilla also calls when the start failed
 * (MinecraftServer.java:700-703,772-775), so a save there would write empty lists over the file.
 */
public final class InstantTpaWhitelist {
    public static final String FILE_NAME = "simpletpa-instant-accept-whitelist.json";
    public static final String ACCEPT_ALL_MARKER = "*";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final TypeToken<Map<String, List<Entry>>> FILE_TYPE = new TypeToken<>() {};
    private static final Map<UUID, Map<UUID, String>> WHITELISTS = new HashMap<>();
    private static final Set<UUID> ACCEPT_ALL = new HashSet<>();
    private static JsonFile<Map<String, List<Entry>>> file;

    private InstantTpaWhitelist() {}

    public static synchronized EnumReloadResult load(final Path path) {
        file = whitelistFile(path);
        return reload();
    }

    /**
     * Re-reads the file. A file that fails to load keeps the lists and is not saved over until a
     * later reload succeeds; a missing file is recreated empty.
     */
    public static synchronized EnumReloadResult reload() {
        if (file == null) {
            return EnumReloadResult.FAILED;
        }

        final JsonFile.ILoadResult<Map<String, List<Entry>>> result = file.load();
        if (result instanceof JsonFile.ILoadResult.Missing<Map<String, List<Entry>>>) {
            if (!file.save(new TreeMap<>()).saved()) {
                return EnumReloadResult.FAILED;
            }
            WHITELISTS.clear();
            ACCEPT_ALL.clear();
            return EnumReloadResult.RECREATED;
        }
        if (!(result
                instanceof
                JsonFile.ILoadResult.Loaded<Map<String, List<Entry>>>(
                        Map<String, List<Entry>> saved))) {
            return EnumReloadResult.FAILED;
        }
        WHITELISTS.clear();
        ACCEPT_ALL.clear();

        for (Map.Entry<String, List<Entry>> ownerEntry : saved.entrySet()) {
            final UUID ownerId = parseUuid(ownerEntry.getKey());

            if (ownerId == null || ownerEntry.getValue() == null) {
                continue;
            }

            final Map<UUID, String> allowedPlayers = new HashMap<>();

            for (Entry allowedEntry : ownerEntry.getValue()) {
                if (allowedEntry == null) {
                    continue;
                }
                if (ACCEPT_ALL_MARKER.equals(allowedEntry.uuid)) {
                    ACCEPT_ALL.add(ownerId);
                    continue;
                }
                final UUID allowedId = parseUuid(allowedEntry.uuid);

                if (allowedId != null) {
                    allowedPlayers.put(
                            allowedId,
                            allowedEntry.name == null ? allowedId.toString() : allowedEntry.name);
                }
            }

            if (!allowedPlayers.isEmpty()) {
                WHITELISTS.put(ownerId, allowedPlayers);
            }
        }
        return EnumReloadResult.LOADED;
    }

    public static synchronized boolean save() {
        if (file == null) {
            return false;
        }

        final Map<String, List<Entry>> saved = new TreeMap<>();

        for (UUID ownerId : ACCEPT_ALL) {
            final List<Entry> entries = new ArrayList<>();
            entries.add(new Entry(ACCEPT_ALL_MARKER, "everyone"));
            saved.put(ownerId.toString(), entries);
        }

        for (Map.Entry<UUID, Map<UUID, String>> ownerEntry : WHITELISTS.entrySet()) {
            final List<Entry> entries =
                    saved.computeIfAbsent(
                            ownerEntry.getKey().toString(), ignored -> new ArrayList<>());

            ownerEntry.getValue().entrySet().stream()
                    .sorted(Comparator.comparing(entry -> entry.getValue().toLowerCase()))
                    .forEach(
                            entry ->
                                    entries.add(
                                            new Entry(
                                                    entry.getKey().toString(), entry.getValue())));
        }

        return file.save(saved).saved();
    }

    /** Forgets the loaded file and lists, so nothing is saved until the next {@link #load}. */
    public static synchronized void unload() {
        file = null;
        WHITELISTS.clear();
        ACCEPT_ALL.clear();
    }

    private static JsonFile<Map<String, List<Entry>>> whitelistFile(final Path path) {
        return JsonFile.builder(path, GSON, FILE_TYPE)
                .description("SimpleTPA instant accept whitelist")
                .logger(SimpleTPA.LOGGER)
                .build();
    }

    public static synchronized boolean allows(
            final ServerPlayer owner, final ServerPlayer requester) {
        return ACCEPT_ALL.contains(owner.getUUID())
                || WHITELISTS
                        .getOrDefault(owner.getUUID(), Map.of())
                        .containsKey(requester.getUUID());
    }

    public static synchronized boolean acceptsAll(final ServerPlayer owner) {
        return ACCEPT_ALL.contains(owner.getUUID());
    }

    public static synchronized void setAcceptAll(
            final ServerPlayer owner, final boolean acceptAll) {
        if (acceptAll) {
            ACCEPT_ALL.add(owner.getUUID());
        } else {
            ACCEPT_ALL.remove(owner.getUUID());
        }
    }

    public static synchronized boolean add(final ServerPlayer owner, final ServerPlayer requester) {
        return WHITELISTS
                        .computeIfAbsent(owner.getUUID(), ignored -> new HashMap<>())
                        .put(requester.getUUID(), requester.getScoreboardName())
                == null;
    }

    /** Updates {@code player}'s stored name in every whitelist that has them, and saves. */
    public static synchronized void refreshName(final ServerPlayer player) {
        final String name = player.getScoreboardName();
        boolean changed = false;
        for (Map<UUID, String> allowedPlayers : WHITELISTS.values()) {
            final String stored = allowedPlayers.get(player.getUUID());
            if (stored != null && !stored.equals(name)) {
                allowedPlayers.put(player.getUUID(), name);
                changed = true;
            }
        }
        if (changed) {
            save();
        }
    }

    /**
     * The UUIDs on {@code owner}'s whitelist whose stored name or UUID is {@code player}, ignoring
     * case, in UUID order.
     */
    public static synchronized List<UUID> find(final ServerPlayer owner, final String player) {
        return WHITELISTS.getOrDefault(owner.getUUID(), Map.of()).entrySet().stream()
                .filter(
                        entry ->
                                entry.getValue().equalsIgnoreCase(player)
                                        || entry.getKey().toString().equalsIgnoreCase(player))
                .map(Map.Entry::getKey)
                .sorted(Comparator.comparing(UUID::toString))
                .toList();
    }

    /**
     * Removes {@code player} from {@code owner}'s whitelist and returns their stored name, or empty
     * when they were not on it.
     */
    public static synchronized Optional<String> remove(
            final ServerPlayer owner, final UUID player) {
        final Map<UUID, String> allowedPlayers = WHITELISTS.get(owner.getUUID());
        if (allowedPlayers == null) {
            return Optional.empty();
        }

        final String removed = allowedPlayers.remove(player);
        if (allowedPlayers.isEmpty()) {
            WHITELISTS.remove(owner.getUUID());
        }
        return Optional.ofNullable(removed);
    }

    public static synchronized boolean clear(final ServerPlayer owner) {
        return WHITELISTS.remove(owner.getUUID()) != null;
    }

    /** The stored names, sorted; a name stored more than once is followed by the UUID. */
    public static synchronized List<String> list(final ServerPlayer owner) {
        return entries(owner, (id, name) -> name + " (" + id + ")");
    }

    /** For each entry, what {@code remove} takes: the stored name, or the UUID if it repeats. */
    public static synchronized List<String> removalArguments(final ServerPlayer owner) {
        return entries(owner, (id, name) -> id.toString());
    }

    private static List<String> entries(
            final ServerPlayer owner, final BiFunction<UUID, String, String> repeatedName) {
        final Map<UUID, String> allowedPlayers = WHITELISTS.getOrDefault(owner.getUUID(), Map.of());
        final Map<String, Long> uses =
                allowedPlayers.values().stream()
                        .collect(
                                Collectors.groupingBy(
                                        name -> name.toLowerCase(Locale.ROOT),
                                        Collectors.counting()));
        return allowedPlayers.entrySet().stream()
                .map(
                        entry ->
                                uses.get(entry.getValue().toLowerCase(Locale.ROOT)) > 1
                                        ? repeatedName.apply(entry.getKey(), entry.getValue())
                                        : entry.getValue())
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList();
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

    private record Entry(String uuid, String name) {}
}

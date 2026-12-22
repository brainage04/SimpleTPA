package io.github.brainage04.simpletpa;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.datafixers.util.Pair;
import io.github.brainage04.brainagelib.gametest.GameTestPlayer;
import io.github.brainage04.minecraftmodconventions.ClientGameTestCommands;
import io.github.brainage04.minecraftmodconventions.ClientGameTestServers;
import io.github.brainage04.minecraftmodconventions.ClientGameTestWaits;
import io.github.brainage04.minecraftmodconventions.MinecraftModConventions;
import io.github.brainage04.simpletpa.command.TPRequestCommand;
import io.github.brainage04.simpletpa.data.InstantTpaWhitelist;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Properties;
import java.util.Queue;
import java.util.ServiceLoader;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.game.ServerboundChatCommandPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.server.players.UserWhiteListEntry;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.ChatVisiblity;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.food.FoodConstants;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.Vec3;

/**
 * Captures natural-world, third-person 1920x1080 gallery screenshots for SimpleTPA across four
 * distinct Overworld biomes with verified Mojang player skins and varied survival loadouts.
 */
@SuppressWarnings("UnstableApiUsage") // Fabric's client GameTest API is experimental
public final class SimpleTPAGallery implements FabricClientGameTest {
    private static final String OUTPUT_DIR_PROPERTY = "simpletpa.gallery.outputDir";
    private static final String DEFAULT_OUTPUT_DIR = "build/gallery";
    private static final String GALLERY_SEED = System.getProperty("gallery.seed");

    // ClientGameTestRecordingHud.HUD_ID (ClientGameTestRecordingHud.java:20) is private with no
    // public hide API; removing the HUD element keeps toast suppression active while hiding the
    // top-right recording/performance panels.
    private static final Identifier RECORDING_HUD_ID =
            Identifier.fromNamespaceAndPath(
                    MinecraftModConventions.MOD_ID, "gametest_recording_feedback");

    private static final int SCREENSHOT_WIDTH = 1920;
    private static final int SCREENSHOT_HEIGHT = 1080;
    private static final int GALLERY_GUI_SCALE = 3;
    private static final int GALLERY_VIEW_DISTANCE = 32;
    private static final int GALLERY_SIMULATION_DISTANCE = 8;
    // The window is the 9-chunk radius the gallery waited for at distance 10. A window of
    // GALLERY_VIEW_DISTANCE - 1 would wait for 63 x 63 chunks before every shot.
    private static final int CHUNK_WINDOW_RADIUS = 9;
    private static final int TELEPORT_SYNC_TIMEOUT_TICKS = 100;
    private static final int CHUNK_WAIT_TIMEOUT_TICKS = 600;
    private static final int RENDER_STABLE_TICKS = 8;
    private static final int RENDER_WAIT_TIMEOUT_TICKS = 400;
    private static final int SKIN_WAIT_TIMEOUT_TICKS = 240;
    private static final int HELD_ITEM_TOOLTIP_FADE_TICKS = 45;
    private static final int MAX_PLAYERS = 4;

    private static final int DAYTIME_TICKS = 6000;
    private static final float PLAYER_PITCH = 7.0F;
    private static final float MIN_LAVA_PITCH = 6.0F;
    private static final float MAX_LAVA_PITCH = 16.0F;
    private static final float FRIEND_PITCH = 0.0F;
    private static final float CAMERA_SUBJECT_OFFSET_DEGREES = 16.0F;
    private static final double FRIEND_DISTANCE = 6.5D;
    private static final double LAVA_MIN_VIEWER_DISTANCE = 5.0D;
    private static final double LAVA_MAX_VIEWER_DISTANCE = 11.5D;
    private static final double HALF_BLOCK = 0.5D;
    private static final double POSITION_EPSILON = 1.0E-4D;
    private static final double CLIENT_ARRIVAL_EPSILON = 0.05D;
    private static final float ROTATION_EPSILON = 1.0E-2F;
    private static final int EFFECT_DURATION_TICKS = 6000;
    private static final float BURN_DURATION_SECONDS = 60.0F;
    private static final int FIRE_SYNC_TIMEOUT_TICKS = 40;

    private static final int MAX_ELEVATION_ABOVE_SEA = 100;
    private static final int MAX_ELEVATION_DELTA = 1;
    private static final int MAX_LAVA_OVERLOOK_DELTA = 4;
    private static final int LAVA_MIN_SURFACE_OFFSET = 4;
    private static final int CAMERA_CLEARANCE_BLOCKS = 5;
    private static final int CAMERA_CLEARANCE_HEIGHT = 3;
    private static final int CAMERA_LATERAL_CLEARANCE = 1;
    private static final int BIOME_SEARCH_RADIUS = 12000;
    private static final int BIOME_HORIZONTAL_STEP = 64;
    private static final int BIOME_VERTICAL_STEP = 64;
    private static final int SIGHTLINE_CLEARANCE_HEIGHT = 2;
    private static final int HEAD_CLEARANCE_BLOCKS = 2;
    private static final int SCENIC_MIN_DISTANCE = 14;
    private static final int SCENIC_MAX_DISTANCE = 36;
    private static final int SCENIC_STEP = 4;
    private static final int SCENIC_LATERAL_HALF_SPAN = 12;
    private static final int CLOSE_CANOPY_RADIUS = 10;
    private static final int CLOSE_CANOPY_STEP = 2;
    private static final int CLOSE_CANOPY_PENALTY = 4;
    private static final int OPEN_SKY_WEIGHT = 2;
    private static final int SCENIC_HILL_MIN_DELTA = 2;
    private static final int SCENIC_HILL_MAX_DELTA = 18;
    private static final int SCENIC_FEATURE_CAP = 12;
    private static final int SCENIC_FEATURE_WEIGHT = 3;
    private static final int SCENIC_HILL_CAP = 10;
    private static final int SCENIC_HILL_WEIGHT = 2;
    private static final int SCAN_STEP = 4;
    private static final int BIOME_SCAN_RADIUS = 48;
    private static final int LAVA_CHUNK_SEARCH_RADIUS =
            SectionPos.blockToSectionCoord(BIOME_SEARCH_RADIUS);
    private static final int CHUNK_SIZE = 16;
    private static final int CHUNK_CENTER_QUART = 2;
    private static final int LAVA_POOL_MAX_EXTENT = 16;
    private static final int MIN_LAVA_SEARCH_RINGS = 16;
    private static final int MIN_LAVA_LAKE_BLOCKS = 24;
    private static final int PREFERRED_LAVA_LAKE_BLOCKS = 40;
    private static final int MIN_LAVA_NEIGHBORS = 2;
    private static final int LAVA_POOL_SIZE_WEIGHT = 25;
    private static final int LAVA_NEIGHBOR_WEIGHT = 15;
    private static final int LAVA_BANK_SCAN_RADIUS = 13;
    private static final int LAVA_VISIBLE_SCAN_MARGIN = 4;
    private static final int LAVA_VISIBLE_SCAN_SIDE = 7;
    private static final int LAVA_VISIBLE_WEIGHT = 10;
    private static final int LAVA_OVERLOOK_BONUS = 18;
    private static final int BIOME_SURFACE_WEIGHT = 2;

    private static final int HOTBAR_SWORD = 0;
    private static final int HOTBAR_AXE_OR_ROD = 1;
    private static final int HOTBAR_SHOVEL_OR_BOW = 2;
    private static final int HOTBAR_PICKAXE_OR_PEARL = 3;
    private static final int HOTBAR_FOOD = 4;
    private static final int HOTBAR_HEALING = 5;
    private static final int HOTBAR_LAVA = 6;
    private static final int HOTBAR_BLOCKS = 7;
    private static final int HOTBAR_WATER = 8;
    private static final int FIRST_INVENTORY_SLOT = 9;

    private static final int PLAINS_BREAD_COUNT = 21;
    private static final int PLAINS_GAPPLE_COUNT = 2;
    private static final int PLAINS_COBBLE_COUNT = 47;
    private static final int PLAINS_ARROW_COUNT = 24;
    private static final int PLAINS_TORCH_COUNT = 19;
    private static final int PLAINS_XP_LEVEL = 7;
    private static final float PLAINS_XP_PROGRESS = 0.35F;
    private static final float PLAINS_HEALTH = 20.0F;
    private static final int PLAINS_FOOD = 18;

    private static final int TAIGA_STEAK_COUNT = 18;
    private static final int TAIGA_GAPPLE_COUNT = 4;
    private static final int TAIGA_PLANKS_COUNT = 53;
    private static final int TAIGA_ARROW_COUNT = 41;
    private static final int TAIGA_XP_LEVEL = 19;
    private static final float TAIGA_XP_PROGRESS = 0.72F;
    private static final float TAIGA_HEALTH = 17.0F;
    private static final int TAIGA_FOOD = 16;

    private static final int BADLANDS_PEARL_COUNT = 12;
    private static final int BADLANDS_CARROT_COUNT = 34;
    private static final int BADLANDS_GAPPLE_COUNT = 7;
    private static final int BADLANDS_COBBLE_COUNT = 61;
    private static final int BADLANDS_ARROW_COUNT = 32;
    private static final int BADLANDS_XP_LEVEL = 34;
    private static final float BADLANDS_XP_PROGRESS = 0.18F;
    private static final float BADLANDS_HEALTH = 20.0F;
    private static final int BADLANDS_FOOD = 20;

    private static final int DESERT_STEAK_COUNT = 27;
    private static final int DESERT_GAPPLE_COUNT = 5;
    private static final int DESERT_SANDSTONE_COUNT = 39;
    private static final int DESERT_ARROW_COUNT = 52;
    private static final int DESERT_XP_LEVEL = 26;
    private static final float DESERT_XP_PROGRESS = 0.58F;
    private static final float DESERT_HEALTH = 15.0F;
    private static final int DESERT_FOOD = 17;

    private static final int CHAT_OPEN_TICKS = 4;
    private static final int HOVER_SETTLE_TICKS = 2;
    private static final int CLOSE_SETTLE_TICKS = 2;
    private static final int CLIENT_ARRIVAL_TIMEOUT_TICKS = 40;
    private static final float FULL_TURN_DEGREES = 360.0F;
    private static final float HALF_TURN_DEGREES = 180.0F;
    private static final float QUARTER_TURN_DEGREES = 90.0F;
    private static final float[] CANDIDATE_YAWS = {
        0.0F, 45.0F, 90.0F, 135.0F, 180.0F, -135.0F, -90.0F, -45.0F
    };

    private static final String SHOT_TPA_REQUEST = "01-tpa-request";
    private static final String SHOT_CLICK_ACCEPT = "02-click-accept-arrival";
    private static final String SHOT_TPDENY_DECLINED = "03-tpdeny-declined";
    private static final String SHOT_AUTO_ACCEPT = "04-auto-accept-whitelist";
    private static final String SHOT_SAFETY_BLOCKED = "05-landing-safety-blocked";

    private static final ViewerLoadout PLAINS_VIEWER =
            new ViewerLoadout(
                    Items.IRON_HELMET,
                    Items.IRON_CHESTPLATE,
                    Items.IRON_LEGGINGS,
                    Items.IRON_BOOTS,
                    true,
                    Items.IRON_SWORD,
                    Items.IRON_AXE,
                    Items.IRON_SHOVEL,
                    new StackSpec(Items.IRON_PICKAXE, 1),
                    new StackSpec(Items.BREAD, PLAINS_BREAD_COUNT),
                    new StackSpec(Items.GOLDEN_APPLE, PLAINS_GAPPLE_COUNT),
                    new StackSpec(Items.COBBLESTONE, PLAINS_COBBLE_COUNT),
                    List.of(
                            new StackSpec(Items.ARROW, PLAINS_ARROW_COUNT),
                            new StackSpec(Items.TORCH, PLAINS_TORCH_COUNT)),
                    PLAINS_XP_LEVEL,
                    PLAINS_XP_PROGRESS,
                    PLAINS_HEALTH,
                    PLAINS_FOOD,
                    false);

    private static final FriendLoadout PLAINS_FRIEND =
            new FriendLoadout(
                    Items.IRON_HELMET,
                    Items.DIAMOND_CHESTPLATE,
                    Items.IRON_LEGGINGS,
                    Items.DIAMOND_BOOTS,
                    Items.DIAMOND_PICKAXE,
                    false,
                    false);

    private static final ViewerLoadout TAIGA_VIEWER =
            new ViewerLoadout(
                    Items.DIAMOND_HELMET,
                    Items.IRON_CHESTPLATE,
                    Items.IRON_LEGGINGS,
                    Items.DIAMOND_BOOTS,
                    false,
                    Items.DIAMOND_SWORD,
                    Items.IRON_AXE,
                    Items.BOW,
                    new StackSpec(Items.DIAMOND_PICKAXE, 1),
                    new StackSpec(Items.COOKED_BEEF, TAIGA_STEAK_COUNT),
                    new StackSpec(Items.GOLDEN_APPLE, TAIGA_GAPPLE_COUNT),
                    new StackSpec(Items.SPRUCE_PLANKS, TAIGA_PLANKS_COUNT),
                    List.of(
                            new StackSpec(Items.IRON_SHOVEL, 1),
                            new StackSpec(Items.ARROW, TAIGA_ARROW_COUNT)),
                    TAIGA_XP_LEVEL,
                    TAIGA_XP_PROGRESS,
                    TAIGA_HEALTH,
                    TAIGA_FOOD,
                    false);

    private static final FriendLoadout TAIGA_FRIEND =
            new FriendLoadout(
                    Items.IRON_HELMET,
                    Items.IRON_CHESTPLATE,
                    Items.IRON_LEGGINGS,
                    Items.IRON_BOOTS,
                    Items.IRON_SWORD,
                    true,
                    false);

    private static final ViewerLoadout BADLANDS_VIEWER =
            new ViewerLoadout(
                    Items.DIAMOND_HELMET,
                    Items.DIAMOND_CHESTPLATE,
                    Items.DIAMOND_LEGGINGS,
                    Items.DIAMOND_BOOTS,
                    true,
                    Items.DIAMOND_SWORD,
                    Items.FISHING_ROD,
                    Items.DIAMOND_SHOVEL,
                    new StackSpec(Items.ENDER_PEARL, BADLANDS_PEARL_COUNT),
                    new StackSpec(Items.GOLDEN_CARROT, BADLANDS_CARROT_COUNT),
                    new StackSpec(Items.GOLDEN_APPLE, BADLANDS_GAPPLE_COUNT),
                    new StackSpec(Items.COBBLESTONE, BADLANDS_COBBLE_COUNT),
                    List.of(
                            new StackSpec(Items.DIAMOND_AXE, 1),
                            new StackSpec(Items.DIAMOND_PICKAXE, 1),
                            new StackSpec(Items.ARROW, BADLANDS_ARROW_COUNT)),
                    BADLANDS_XP_LEVEL,
                    BADLANDS_XP_PROGRESS,
                    BADLANDS_HEALTH,
                    BADLANDS_FOOD,
                    true);

    private static final FriendLoadout BADLANDS_FRIEND =
            new FriendLoadout(
                    Items.DIAMOND_HELMET,
                    Items.DIAMOND_CHESTPLATE,
                    Items.IRON_LEGGINGS,
                    Items.IRON_BOOTS,
                    Items.DIAMOND_AXE,
                    false,
                    false);

    private static final ViewerLoadout DESERT_VIEWER =
            new ViewerLoadout(
                    Items.IRON_HELMET,
                    Items.DIAMOND_CHESTPLATE,
                    Items.DIAMOND_LEGGINGS,
                    Items.IRON_BOOTS,
                    false,
                    Items.DIAMOND_SWORD,
                    Items.DIAMOND_AXE,
                    Items.BOW,
                    new StackSpec(Items.DIAMOND_PICKAXE, 1),
                    new StackSpec(Items.COOKED_BEEF, DESERT_STEAK_COUNT),
                    new StackSpec(Items.GOLDEN_APPLE, DESERT_GAPPLE_COUNT),
                    new StackSpec(Items.SANDSTONE, DESERT_SANDSTONE_COUNT),
                    List.of(
                            new StackSpec(Items.DIAMOND_SHOVEL, 1),
                            new StackSpec(Items.ARROW, DESERT_ARROW_COUNT)),
                    DESERT_XP_LEVEL,
                    DESERT_XP_PROGRESS,
                    DESERT_HEALTH,
                    DESERT_FOOD,
                    false);

    private static final FriendLoadout DESERT_FRIEND =
            new FriendLoadout(
                    Items.DIAMOND_HELMET,
                    Items.DIAMOND_CHESTPLATE,
                    Items.DIAMOND_LEGGINGS,
                    Items.DIAMOND_BOOTS,
                    Items.DIAMOND_SWORD,
                    true,
                    true);

    @Override
    public void runTest(final ClientGameTestContext context) {
        if (GALLERY_SEED == null || GALLERY_SEED.isBlank()) {
            throw new IllegalStateException(
                    "Missing gallery.seed: run with MMC gallery.init.gradle");
        }
        final Path outputDir = Path.of(System.getProperty(OUTPUT_DIR_PROPERTY, DEFAULT_OUTPUT_DIR));
        final String playerName = context.computeOnClient(client -> client.getUser().getName());
        if (!GalleryRoster.BRAINAGE.name().equalsIgnoreCase(playerName)) {
            throw new AssertionError(
                    "Expected gallery client username "
                            + GalleryRoster.BRAINAGE.name()
                            + ", got "
                            + playerName);
        }

        context.runOnClient(
                client -> {
                    HudElementRegistry.removeElement(RECORDING_HUD_ID);
                    // film-setting: suggestions would cover the chat
                    client.options.autoSuggestions().set(false);
                    // film-setting: the picture has its own interface size
                    client.options.guiScale().set(GALLERY_GUI_SCALE);
                    // film-setting: the picture shows the landscape this far
                    client.options.renderDistance().set(GALLERY_VIEW_DISTANCE);
                    // film-setting: the picture is framed from this view
                    client.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                });

        final Properties serverProperties = naturalServerProperties();

        try (TestDedicatedServerContext server =
                context.worldBuilder()
                        .setUseConsistentSettings(false)
                        .adjustSettings(SimpleTPAGallery::configureNormalWorld)
                        .createServer(serverProperties)) {
            final GallerySpots spots = prepareWorld(server);
            try {
                ClientGameTestServers.connectToDedicatedServer(
                        context, server, "SimpleTPA Gallery");
                ClientGameTestServers.assertClientWorldAndPlayerAvailable(context);
                final long actualSeed = server.computeOnServer(s -> s.overworld().getSeed());
                if (actualSeed != Long.parseLong(GALLERY_SEED)) {
                    throw new IllegalStateException("Wrong gallery world seed: " + actualSeed);
                }
                ServiceLoader.load(FabricClientGameTest.class).stream()
                        .filter(
                                provider ->
                                        provider.type()
                                                .getName()
                                                .equals(
                                                        "io.github.brainage04.gallery.GalleryTerrain"))
                        .findFirst()
                        .orElseThrow(
                                () ->
                                        new IllegalStateException(
                                                "Missing GalleryTerrain: run with MMC gallery.init.gradle"))
                        .get()
                        .runTest(context);
                configureClientView(context);

                captureRequestAndAccept(context, server, playerName, spots.plains(), outputDir);
                captureDeniedRequest(context, server, playerName, spots.snowyTaiga(), outputDir);
                captureAutoAccept(context, server, playerName, spots.badlands(), outputDir);
                captureSafetyBlocked(
                        context, server, playerName, spots.desertLavaLake(), outputDir);
            } finally {
                ClientGameTestServers.disconnectFromDedicatedServer(context);
            }
        }
    }

    private static void configureNormalWorld(final WorldCreationUiState uiState) {
        final Holder<WorldPreset> normalPreset =
                uiState.getSettings()
                        .worldgenLoadContext()
                        .lookupOrThrow(Registries.WORLD_PRESET)
                        .getOrThrow(WorldPresets.NORMAL);
        uiState.setWorldType(new WorldCreationUiState.WorldTypeEntry(normalPreset));
        uiState.setSeed(GALLERY_SEED);
        uiState.setGenerateStructures(true);
        uiState.setDifficulty(Difficulty.NORMAL);
    }

    private static Properties naturalServerProperties() {
        final Properties properties = new Properties();
        properties.setProperty(
                "server-port", Integer.toString(ClientGameTestServers.findAvailablePort()));
        properties.setProperty("level-type", WorldPresets.NORMAL.identifier().toString());
        properties.setProperty("level-seed", GALLERY_SEED);
        properties.setProperty("generate-structures", "true");
        properties.setProperty("view-distance", Integer.toString(GALLERY_VIEW_DISTANCE));
        properties.setProperty(
                "simulation-distance", Integer.toString(GALLERY_SIMULATION_DISTANCE));
        properties.setProperty("spawn-protection", "0");
        properties.setProperty("difficulty", "normal");
        properties.setProperty("max-players", Integer.toString(MAX_PLAYERS));
        properties.setProperty("max-tick-time", "-1");
        return properties;
    }

    private static GallerySpots prepareWorld(final TestDedicatedServerContext server) {
        return server.computeOnServer(
                minecraftServer -> {
                    final ServerLevel level = minecraftServer.overworld();
                    if (level.isFlat()) {
                        throw new AssertionError(
                                "Gallery world must be a normal Overworld, not superflat.");
                    }
                    // ServerLoginPacketListenerImpl.handleHello
                    // (ServerLoginPacketListenerImpl.java:121-123) authenticates a matching offline
                    // login with singleplayerProfile, preserving Mojang-signed textures for the
                    // viewer's skin.
                    final GameProfile viewerProfile = GalleryRoster.BRAINAGE.toGameProfile();
                    minecraftServer.setSingleplayerProfile(viewerProfile);
                    minecraftServer
                            .getPlayerList()
                            .getWhiteList()
                            .add(new UserWhiteListEntry(new NameAndId(viewerProfile)));
                    configureDaylightAndRules(minecraftServer);

                    final BlockPos spawn = level.getRespawnData().pos();
                    final BiomeSpec plainsSpec =
                            new BiomeSpec(
                                    SimpleTPAGallery::isPlainsBiome,
                                    state -> state.is(Blocks.GRASS_BLOCK),
                                    EnumBiomeKind.PLAINS);
                    final BiomeSpec taigaSpec =
                            new BiomeSpec(
                                    holder -> holder.is(Biomes.SNOWY_TAIGA),
                                    SimpleTPAGallery::isSnowyTaigaGround,
                                    EnumBiomeKind.SNOWY_TAIGA);
                    final BiomeSpec badlandsSpec =
                            new BiomeSpec(
                                    holder -> holder.is(BiomeTags.IS_BADLANDS),
                                    SimpleTPAGallery::isBadlandsGround,
                                    EnumBiomeKind.BADLANDS);

                    final ScenicSpot plainsSpot =
                            findBiomeScenicSpot(
                                    level,
                                    findBiomeCenter(
                                            level, spawn, plainsSpec.biomeMatcher(), "plains"),
                                    plainsSpec);
                    final ScenicSpot taigaSpot =
                            findBiomeScenicSpot(
                                    level,
                                    findBiomeCenter(
                                            level, spawn, taigaSpec.biomeMatcher(), "snowy_taiga"),
                                    taigaSpec);
                    final ScenicSpot badlandsSpot =
                            findBiomeScenicSpot(
                                    level,
                                    findBiomeCenter(
                                            level, spawn, badlandsSpec.biomeMatcher(), "badlands"),
                                    badlandsSpec);
                    final ScenicSpot desertLavaSpot =
                            findDesertNaturalLavaLakeSpot(
                                    level, BlockPos.containing(badlandsSpot.viewerPos()));

                    SimpleTPA.LOGGER.info(
                            "Gallery spots: plains={} taiga={} badlands={} desertLava={}",
                            plainsSpot.viewerPos(),
                            taigaSpot.viewerPos(),
                            badlandsSpot.viewerPos(),
                            desertLavaSpot.viewerPos());

                    minecraftServer.setRespawnData(
                            LevelData.RespawnData.of(
                                    level.dimension(),
                                    BlockPos.containing(plainsSpot.viewerPos()),
                                    plainsSpot.viewerYaw(),
                                    plainsSpot.viewerPitch()));
                    return new GallerySpots(plainsSpot, taigaSpot, badlandsSpot, desertLavaSpot);
                });
    }

    private static void configureDaylightAndRules(final MinecraftServer server) {
        // film-setting: the pictures keep one time of day
        server.getCommands()
                .performPrefixedCommand(
                        server.createCommandSourceStack().withSuppressedOutput(),
                        "time set " + DAYTIME_TICKS);
        // film-setting: the pictures keep one weather
        server.getCommands()
                .performPrefixedCommand(
                        server.createCommandSourceStack().withSuppressedOutput(), "weather clear");
        // film-setting: the pictures keep one time of day
        server.getGameRules().set(GameRules.ADVANCE_TIME, false, server);
        // film-setting: the pictures keep one weather
        server.getGameRules().set(GameRules.ADVANCE_WEATHER, false, server);
        server.getGameRules().set(GameRules.SPAWN_MOBS, false, server);
        server.getGameRules().set(GameRules.NATURAL_HEALTH_REGENERATION, false, server);
        server.getGameRules().set(GameRules.LOCATOR_BAR, false, server);
        server.getGameRules().set(GameRules.SHOW_ADVANCEMENT_MESSAGES, false, server);
        server.getGameRules().set(GameRules.RESPAWN_RADIUS, 0, server);
    }

    private static void configureClientView(final ClientGameTestContext context) {
        context.runOnClient(
                client -> {
                    // film-setting: the picture shows the landscape this far
                    client.options.renderDistance().set(GALLERY_VIEW_DISTANCE);
                    client.options.broadcastOptions();
                    // film-setting: the picture is framed from this view
                    client.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                    client.gui.hud.getChat().clearMessages(false);
                });
    }

    private static void captureRequestAndAccept(
            final ClientGameTestContext context,
            final TestDedicatedServerContext server,
            final String playerName,
            final ScenicSpot spot,
            final Path outputDir) {
        final GalleryRoster.RosterProfile friendProfile = GalleryRoster.DELUXE_DAVE;
        final GameTestPlayer friend =
                prepareScenario(
                        context,
                        server,
                        playerName,
                        friendProfile,
                        PLAINS_VIEWER,
                        PLAINS_FRIEND,
                        spot);
        try {
            ClientGameTestCommands.clearChat(context);
            server.runOnServer(
                    minecraftServer ->
                            runPlayerCommand(
                                    player(minecraftServer, friendProfile.name()),
                                    "tpa " + playerName));
            ClientGameTestCommands.awaitChat(
                    context,
                    friendProfile.name() + " has sent you a TP request.",
                    "[ACCEPT]",
                    "[DENY]");
            captureShot(context, outputDir, SHOT_TPA_REQUEST);

            context.setScreen(() -> new ChatScreen("", false));
            context.waitTicks(CHAT_OPEN_TICKS);
            final String acceptCommand = "/tpaccept " + friend.player().getUUID();
            ClientGameTestCommands.clickChatCommand(context, acceptCommand, HOVER_SETTLE_TICKS);
            ClientGameTestCommands.awaitChat(
                    context, "You accepted " + friendProfile.name() + "'s TP request.");
            closeChatIfOpen(context);
            waitForClientArrival(context, friendProfile.name());
            server.runOnServer(
                    minecraftServer ->
                            assertExactArrival(
                                    player(minecraftServer, friendProfile.name()),
                                    player(minecraftServer, playerName)));
            captureShot(context, outputDir, SHOT_CLICK_ACCEPT);
        } finally {
            closeFriend(server, playerName, friend);
        }
    }

    private static void captureDeniedRequest(
            final ClientGameTestContext context,
            final TestDedicatedServerContext server,
            final String playerName,
            final ScenicSpot spot,
            final Path outputDir) {
        final GalleryRoster.RosterProfile friendProfile = GalleryRoster.HYEONI777;
        final GameTestPlayer friend =
                prepareScenario(
                        context,
                        server,
                        playerName,
                        friendProfile,
                        TAIGA_VIEWER,
                        TAIGA_FRIEND,
                        spot);
        try {
            ClientGameTestCommands.clearChat(context);
            server.runOnServer(
                    minecraftServer ->
                            runPlayerCommand(
                                    player(minecraftServer, friendProfile.name()),
                                    "tpa " + playerName));
            ClientGameTestCommands.awaitChat(
                    context,
                    friendProfile.name() + " has sent you a TP request.",
                    "[ACCEPT]",
                    "[DENY]");

            context.setScreen(() -> new ChatScreen("", false));
            context.waitTicks(CHAT_OPEN_TICKS);
            final String denyCommand = "/tpdeny " + friend.player().getUUID();
            ClientGameTestCommands.clickChatCommand(context, denyCommand, HOVER_SETTLE_TICKS);
            ClientGameTestCommands.awaitChat(
                    context, "You denied " + friendProfile.name() + "'s TP request.");
            closeChatIfOpen(context);
            context.waitTicks(CLOSE_SETTLE_TICKS);
            server.runOnServer(
                    minecraftServer -> {
                        final ServerPlayer deniedFriend =
                                player(minecraftServer, friendProfile.name());
                        final double moved = deniedFriend.position().distanceTo(spot.friendPos());
                        if (moved > POSITION_EPSILON) {
                            throw new AssertionError(
                                    "Expected /tpdeny to leave "
                                            + friendProfile.name()
                                            + " at their spot, but moved "
                                            + moved
                                            + " blocks.");
                        }
                    });
            captureShot(context, outputDir, SHOT_TPDENY_DECLINED);
        } finally {
            closeFriend(server, playerName, friend);
        }
    }

    private static void captureAutoAccept(
            final ClientGameTestContext context,
            final TestDedicatedServerContext server,
            final String playerName,
            final ScenicSpot spot,
            final Path outputDir) {
        final GalleryRoster.RosterProfile friendProfile = GalleryRoster.NINE_TAIL_DEMON_FOX;
        final GameTestPlayer friend =
                prepareScenario(
                        context,
                        server,
                        playerName,
                        friendProfile,
                        BADLANDS_VIEWER,
                        BADLANDS_FRIEND,
                        spot);
        try {
            ClientGameTestCommands.clearChat(context);
            server.runOnServer(
                    minecraftServer -> {
                        final ServerPlayer viewer = player(minecraftServer, playerName);
                        final ServerPlayer companion =
                                player(minecraftServer, friendProfile.name());
                        InstantTpaWhitelist.clear(viewer);
                        runPlayerCommand(viewer, "tpautoaccept add " + friendProfile.name());
                        runPlayerCommand(companion, "tpa " + playerName);
                    });
            ClientGameTestCommands.awaitChat(
                    context,
                    friendProfile.name() + " can now instantly teleport to you",
                    friendProfile.name() + " has teleported to you.");
            waitForClientArrival(context, friendProfile.name());
            server.runOnServer(
                    minecraftServer ->
                            assertExactArrival(
                                    player(minecraftServer, friendProfile.name()),
                                    player(minecraftServer, playerName)));
            captureShot(context, outputDir, SHOT_AUTO_ACCEPT);
        } finally {
            closeFriend(server, playerName, friend);
        }
    }

    private static void captureSafetyBlocked(
            final ClientGameTestContext context,
            final TestDedicatedServerContext server,
            final String playerName,
            final ScenicSpot spot,
            final Path outputDir) {
        final GalleryRoster.RosterProfile friendProfile = GalleryRoster.GODS_BOOMM;
        final GameTestPlayer friend =
                prepareScenario(
                        context,
                        server,
                        playerName,
                        friendProfile,
                        DESERT_VIEWER,
                        DESERT_FRIEND,
                        spot);
        try {
            ClientGameTestCommands.clearChat(context);
            server.runOnServer(
                    minecraftServer -> {
                        final ServerPlayer viewer = player(minecraftServer, playerName);
                        final ServerPlayer companion =
                                player(minecraftServer, friendProfile.name());
                        InstantTpaWhitelist.add(companion, viewer);
                        runPlayerCommand(viewer, "tpa " + friendProfile.name());
                    });
            ClientGameTestCommands.awaitChat(
                    context,
                    friendProfile.name() + " is somewhere unsafe",
                    "You have sent " + friendProfile.name() + " a TP request.");
            server.runOnServer(
                    minecraftServer -> {
                        final ServerPlayer viewer = player(minecraftServer, playerName);
                        final ServerPlayer companion =
                                player(minecraftServer, friendProfile.name());
                        companion.igniteForSeconds(BURN_DURATION_SECONDS);
                        companion.setSharedFlagOnFire(true);
                        final double moved = viewer.position().distanceTo(spot.viewerPos());
                        if (moved > POSITION_EPSILON) {
                            throw new AssertionError(
                                    "Expected safety check to block teleport into desert lava lake,"
                                            + " but viewer moved "
                                            + moved
                                            + " blocks.");
                        }
                    });
            waitForFriendOnFire(context, friendProfile.name());
            captureShot(context, outputDir, SHOT_SAFETY_BLOCKED);
        } finally {
            closeFriend(server, playerName, friend);
        }
    }

    private static GameTestPlayer prepareScenario(
            final ClientGameTestContext context,
            final TestDedicatedServerContext server,
            final String playerName,
            final GalleryRoster.RosterProfile friendProfile,
            final ViewerLoadout viewerLoadout,
            final FriendLoadout friendLoadout,
            final ScenicSpot spot) {
        final GameTestPlayer friend =
                server.computeOnServer(
                        minecraftServer -> {
                            final ServerPlayer viewer = player(minecraftServer, playerName);
                            InstantTpaWhitelist.clear(viewer);
                            InstantTpaWhitelist.setAcceptAll(viewer, false);
                            TPRequestCommand.TP_REQUESTS.clear();

                            final GameTestPlayer joined =
                                    GameTestPlayer.join(
                                                    minecraftServer.overworld(),
                                                    friendProfile.toGameProfile())
                                            .gameMode(GameType.SURVIVAL);
                            enableAllModelParts(joined.player());
                            equipViewer(viewer, viewerLoadout);
                            equipFriend(joined.player(), friendLoadout);
                            placeViewerAtSpot(viewer, spot);
                            placeFriendAtSpot(joined.player(), spot);
                            return joined;
                        });
        waitForSceneReady(context, spot.viewerPos());
        waitForSkinsLoaded(context, playerName, friendProfile.name());
        if (GalleryRoster.DELUXE_DAVE.name().equalsIgnoreCase(friendProfile.name())) {
            applySlimArmOverride(context, friendProfile.name());
        }
        return friend;
    }

    private static void closeFriend(
            final TestDedicatedServerContext server,
            final String playerName,
            final GameTestPlayer friend) {
        server.runOnServer(
                minecraftServer -> {
                    final ServerPlayer viewer = player(minecraftServer, playerName);
                    InstantTpaWhitelist.clear(viewer);
                    InstantTpaWhitelist.clear(friend.player());
                    TPRequestCommand.TP_REQUESTS.clear();
                    friend.close();
                });
    }

    private static void closeChatIfOpen(final ClientGameTestContext context) {
        if (context.computeOnClient(client -> client.gui.screen() instanceof ChatScreen)) {
            context.getInput().pressKey(InputConstants.KEY_ESCAPE);
        }
    }

    private static void enableAllModelParts(final ServerPlayer player) {
        int mask = 0;
        for (PlayerModelPart part : PlayerModelPart.values()) {
            mask |= part.getMask();
        }
        // ClientInformation.createDefault() sets modelCustomisation=0 (ClientInformation.java:49),
        // hiding jacket, sleeves, pants, hat, and cape layers on GameTestPlayer companions.
        player.updateOptions(
                new ClientInformation(
                        "en_us",
                        GALLERY_VIEW_DISTANCE,
                        ChatVisiblity.FULL,
                        true,
                        mask,
                        HumanoidArm.RIGHT,
                        false,
                        true,
                        ParticleStatus.ALL));
    }

    private static void waitForSkinsLoaded(
            final ClientGameTestContext context, final String viewerName, final String friendName) {
        context.waitFor(
                client -> {
                    if (client.level == null
                            || client.getConnection() == null
                            || client.player == null) {
                        return false;
                    }
                    boolean viewerReady = false;
                    boolean friendReady = false;
                    for (AbstractClientPlayer entity : client.level.players()) {
                        final String name = entity.getScoreboardName();
                        final boolean isViewer = name.equalsIgnoreCase(viewerName);
                        final boolean isFriend = name.equalsIgnoreCase(friendName);
                        if (!isViewer && !isFriend) {
                            continue;
                        }
                        final PlayerInfo info =
                                client.getConnection().getPlayerInfo(entity.getUUID());
                        if (info == null) {
                            return false;
                        }
                        final PlayerSkin skin = entity.getSkin();
                        final PlayerSkin fallback = DefaultPlayerSkin.get(entity.getUUID());
                        final boolean loaded =
                                skin.secure() && !skin.body().equals(fallback.body());
                        if (isViewer) {
                            viewerReady = loaded;
                        }
                        if (isFriend) {
                            friendReady = loaded;
                        }
                    }
                    return viewerReady && friendReady;
                },
                SKIN_WAIT_TIMEOUT_TICKS);
        context.waitTicks(CLOSE_SETTLE_TICKS);
    }

    /**
     * Overrides the client skin model to 3px slim arms for {@code targetName} (Deluxe_Dave's Mojang
     * texture is authored for slim arms, so rendering it on the default 4px wide model produces
     * black lines down the inner arm). PlayerInfo.skinLookup (PlayerInfo.java:17, 83-89) feeds both
     * AbstractClientPlayer.getSkin() (AbstractClientPlayer.java:59-62) and
     * EntityRenderDispatcher.getAvatarRenderer() (EntityRenderDispatcher.java:98-106).
     */
    private static void applySlimArmOverride(
            final ClientGameTestContext context, final String targetName) {
        context.runOnClient(
                client -> {
                    if (client.getConnection() == null || client.level == null) {
                        throw new AssertionError("Expected active client connection and level.");
                    }
                    boolean applied = false;
                    for (PlayerInfo info : client.getConnection().getOnlinePlayers()) {
                        if (!targetName.equalsIgnoreCase(info.getProfile().name())) {
                            continue;
                        }
                        // Force lazy skinLookup initialization before wrapping
                        // (PlayerInfo.java:83-88).
                        info.getSkin();
                        try {
                            final Field lookupField =
                                    PlayerInfo.class.getDeclaredField("skinLookup");
                            lookupField.setAccessible(true);
                            @SuppressWarnings("unchecked") // the field's declared type
                            final Supplier<PlayerSkin> original =
                                    (Supplier<PlayerSkin>) lookupField.get(info);
                            final Supplier<PlayerSkin> slimSupplier =
                                    () -> {
                                        final PlayerSkin base = original.get();
                                        return new PlayerSkin(
                                                base.body(),
                                                base.cape(),
                                                base.elytra(),
                                                PlayerModelType.SLIM,
                                                base.secure());
                                    };
                            lookupField.set(info, slimSupplier);
                        } catch (ReflectiveOperationException e) {
                            throw new IllegalStateException(
                                    "Failed to apply SLIM arm model override for " + targetName, e);
                        }
                        if (info.getSkin().model() != PlayerModelType.SLIM) {
                            throw new AssertionError(
                                    "Expected SLIM model for "
                                            + targetName
                                            + ", got "
                                            + info.getSkin().model());
                        }
                        applied = true;
                    }
                    if (!applied) {
                        throw new AssertionError("PlayerInfo not found for " + targetName);
                    }
                });
        context.waitTicks(CLOSE_SETTLE_TICKS);
    }

    private static void waitForFriendOnFire(
            final ClientGameTestContext context, final String friendName) {
        context.waitFor(
                client -> {
                    if (client.level == null) {
                        return false;
                    }
                    for (AbstractClientPlayer other : client.level.players()) {
                        if (friendName.equalsIgnoreCase(other.getScoreboardName())) {
                            return other.displayFireAnimation();
                        }
                    }
                    return false;
                },
                FIRE_SYNC_TIMEOUT_TICKS);
        context.waitTicks(CLOSE_SETTLE_TICKS);
    }

    private static void waitForClientArrival(
            final ClientGameTestContext context, final String friendName) {
        context.waitFor(
                client -> {
                    if (client.level == null || client.player == null) {
                        return false;
                    }
                    for (AbstractClientPlayer other : client.level.players()) {
                        if (other != client.player
                                && friendName.equals(other.getScoreboardName())) {
                            return other.position().distanceTo(client.player.position())
                                    <= CLIENT_ARRIVAL_EPSILON;
                        }
                    }
                    return false;
                },
                CLIENT_ARRIVAL_TIMEOUT_TICKS);
        context.waitTicks(CLOSE_SETTLE_TICKS);
    }

    private static void waitForSceneReady(
            final ClientGameTestContext context, final Vec3 expectedViewerPos) {
        context.waitFor(
                client ->
                        client.player != null
                                && client.player.position().distanceTo(expectedViewerPos)
                                        <= CLIENT_ARRIVAL_EPSILON,
                TELEPORT_SYNC_TIMEOUT_TICKS);
        ClientGameTestWaits.waitForChunkWindow(
                context, CHUNK_WINDOW_RADIUS, CHUNK_WAIT_TIMEOUT_TICKS);
        ClientGameTestWaits.waitForRenderSettled(
                context, RENDER_STABLE_TICKS, RENDER_WAIT_TIMEOUT_TICKS);
        context.waitFor(
                client -> client.levelRenderer.hasRenderedAllSections(), RENDER_WAIT_TIMEOUT_TICKS);
        context.waitTicks(HELD_ITEM_TOOLTIP_FADE_TICKS);
    }

    private static void captureShot(
            final ClientGameTestContext context, final Path outputDir, final String name) {
        context.takeScreenshot(
                TestScreenshotOptions.of(name)
                        .disableCounterPrefix()
                        .withSize(SCREENSHOT_WIDTH, SCREENSHOT_HEIGHT)
                        .withDestinationDir(outputDir));
    }

    private static void equipViewer(final ServerPlayer viewer, final ViewerLoadout loadout) {
        viewer.getInventory().clearContent();
        viewer.getInventory().setItem(HOTBAR_SWORD, new ItemStack(loadout.sword()));
        viewer.getInventory().setItem(HOTBAR_AXE_OR_ROD, new ItemStack(loadout.axeOrRod()));
        viewer.getInventory().setItem(HOTBAR_SHOVEL_OR_BOW, new ItemStack(loadout.shovelOrBow()));
        viewer.getInventory().setItem(HOTBAR_PICKAXE_OR_PEARL, loadout.pickaxeOrPearl().toStack());
        viewer.getInventory().setItem(HOTBAR_FOOD, loadout.food().toStack());
        viewer.getInventory().setItem(HOTBAR_HEALING, loadout.healing().toStack());
        viewer.getInventory().setItem(HOTBAR_LAVA, new ItemStack(Items.LAVA_BUCKET));
        viewer.getInventory().setItem(HOTBAR_BLOCKS, loadout.blocks().toStack());
        viewer.getInventory().setItem(HOTBAR_WATER, new ItemStack(Items.WATER_BUCKET));
        for (int i = 0; i < loadout.inventoryExtras().size(); i++) {
            viewer.getInventory()
                    .setItem(FIRST_INVENTORY_SLOT + i, loadout.inventoryExtras().get(i).toStack());
        }
        viewer.getInventory().setSelectedSlot(HOTBAR_SWORD);

        viewer.setItemSlot(EquipmentSlot.HEAD, new ItemStack(loadout.helmet()));
        viewer.setItemSlot(EquipmentSlot.CHEST, new ItemStack(loadout.chestplate()));
        viewer.setItemSlot(EquipmentSlot.LEGS, new ItemStack(loadout.leggings()));
        viewer.setItemSlot(EquipmentSlot.FEET, new ItemStack(loadout.boots()));
        viewer.setItemSlot(
                EquipmentSlot.OFFHAND,
                loadout.shield() ? new ItemStack(Items.SHIELD) : ItemStack.EMPTY);

        viewer.removeAllEffects();
        if (loadout.absorption()) {
            viewer.addEffect(
                    new MobEffectInstance(
                            MobEffects.ABSORPTION, EFFECT_DURATION_TICKS, 0, false, false, false));
        }
        viewer.setHealth(loadout.health());
        viewer.getFoodData().setFoodLevel(loadout.foodLevel());
        viewer.getFoodData().setSaturation(0.0F);
        viewer.setExperienceLevels(loadout.xpLevel());
        viewer.setExperiencePoints(
                Math.round(viewer.getXpNeededForNextLevel() * loadout.xpProgress()));
    }

    private static void equipFriend(final ServerPlayer friend, final FriendLoadout loadout) {
        friend.getInventory().clearContent();
        friend.setItemSlot(EquipmentSlot.HEAD, new ItemStack(loadout.helmet()));
        friend.setItemSlot(EquipmentSlot.CHEST, new ItemStack(loadout.chestplate()));
        friend.setItemSlot(EquipmentSlot.LEGS, new ItemStack(loadout.leggings()));
        friend.setItemSlot(EquipmentSlot.FEET, new ItemStack(loadout.boots()));
        friend.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(loadout.mainHand()));
        friend.setItemSlot(
                EquipmentSlot.OFFHAND,
                loadout.shield() ? new ItemStack(Items.SHIELD) : ItemStack.EMPTY);
        friend.removeAllEffects();
        if (loadout.fireResistance()) {
            friend.addEffect(
                    new MobEffectInstance(
                            MobEffects.FIRE_RESISTANCE,
                            EFFECT_DURATION_TICKS,
                            0,
                            false,
                            false,
                            false));
            // Keep fire visible on the companion in the lava lake even without client movement
            // ticks (Entity.java:574-576, 595-597).
            friend.igniteForSeconds(BURN_DURATION_SECONDS);
            friend.setSharedFlagOnFire(true);
        } else {
            friend.clearFire();
            friend.setSharedFlagOnFire(false);
        }
        friend.setHealth(friend.getMaxHealth());
        friend.getFoodData().setFoodLevel(FoodConstants.MAX_FOOD);
    }

    private static void placeViewerAtSpot(final ServerPlayer viewer, final ScenicSpot spot) {
        SimpleTPAFakePlayerScenario.place(
                viewer, spot.viewerPos(), spot.viewerYaw(), spot.viewerPitch());
    }

    private static void placeFriendAtSpot(final ServerPlayer friend, final ScenicSpot spot) {
        friend.setShiftKeyDown(false);
        SimpleTPAFakePlayerScenario.place(friend, spot.friendPos(), spot.friendYaw(), FRIEND_PITCH);
    }

    private static void runPlayerCommand(final ServerPlayer actor, final String command) {
        actor.connection.handleChatCommand(new ServerboundChatCommandPacket(command));
    }

    private static void assertExactArrival(final ServerPlayer arrived, final ServerPlayer target) {
        final double posDelta = arrived.position().distanceTo(target.position());
        final float yawDelta = Math.abs(wrapAngle(arrived.getYRot() - target.getYRot()));
        final float pitchDelta = Math.abs(arrived.getXRot() - target.getXRot());
        if (posDelta > POSITION_EPSILON
                || yawDelta > ROTATION_EPSILON
                || pitchDelta > ROTATION_EPSILON) {
            throw new AssertionError(
                    "Expected exact arrival at target position and rotation: arrived=%s (%.2f/%.2f), target=%s (%.2f/%.2f)"
                            .formatted(
                                    arrived.position(),
                                    arrived.getYRot(),
                                    arrived.getXRot(),
                                    target.position(),
                                    target.getYRot(),
                                    target.getXRot()));
        }
    }

    private static float wrapAngle(final float degrees) {
        float wrapped = degrees % FULL_TURN_DEGREES;
        if (wrapped >= HALF_TURN_DEGREES) {
            wrapped -= FULL_TURN_DEGREES;
        }
        if (wrapped < -HALF_TURN_DEGREES) {
            wrapped += FULL_TURN_DEGREES;
        }
        return wrapped;
    }

    private static BlockPos findBiomeCenter(
            final ServerLevel level,
            final BlockPos origin,
            final Predicate<Holder<Biome>> biomeMatcher,
            final String biomeLabel) {
        final Pair<BlockPos, Holder<Biome>> found =
                level.findClosestBiome3d(
                        biomeMatcher,
                        origin,
                        BIOME_SEARCH_RADIUS,
                        BIOME_HORIZONTAL_STEP,
                        BIOME_VERTICAL_STEP);
        if (found == null) {
            throw new AssertionError(
                    "Could not find natural " + biomeLabel + " biome near " + origin);
        }
        return found.getFirst();
    }

    private static ScenicSpot findBiomeScenicSpot(
            final ServerLevel level, final BlockPos origin, final BiomeSpec spec) {
        ScenicSpot best = null;
        int bestScore = Integer.MIN_VALUE;
        final int minSurfaceY = level.getSeaLevel();
        final int maxSurfaceY = minSurfaceY + MAX_ELEVATION_ABOVE_SEA;

        for (int dx = -BIOME_SCAN_RADIUS; dx <= BIOME_SCAN_RADIUS; dx += SCAN_STEP) {
            for (int dz = -BIOME_SCAN_RADIUS; dz <= BIOME_SCAN_RADIUS; dz += SCAN_STEP) {
                final int x = origin.getX() + dx;
                final int z = origin.getZ() + dz;
                final int y = surfaceY(level, x, z);
                if (y < minSurfaceY || y > maxSurfaceY) {
                    continue;
                }
                final BlockPos viewerFeet = new BlockPos(x, y, z);
                if (!spec.biomeMatcher().test(level.getBiome(viewerFeet))
                        || !spec.groundMatcher().test(level.getBlockState(viewerFeet.below()))
                        || !isHeadClear(level, viewerFeet)
                        || !isFlatFootprint(level, x, y, z)) {
                    continue;
                }
                for (float yaw : CANDIDATE_YAWS) {
                    final ScenicSpot candidate =
                            evaluateBiomeSpot(
                                    level, viewerFeet, yaw, spec, minSurfaceY, maxSurfaceY);
                    if (candidate != null && candidate.score() > bestScore) {
                        bestScore = candidate.score();
                        best = candidate;
                    }
                }
            }
        }
        if (best == null) {
            throw new AssertionError(
                    "Could not find a scenic " + spec.kind() + " spot near " + origin);
        }
        return best;
    }

    private static ScenicSpot evaluateBiomeSpot(
            final ServerLevel level,
            final BlockPos viewerFeet,
            final float yaw,
            final BiomeSpec spec,
            final int minSurfaceY,
            final int maxSurfaceY) {
        final int x = viewerFeet.getX();
        final int y = viewerFeet.getY();
        final int z = viewerFeet.getZ();
        final double rad = Math.toRadians(yaw);
        final double dirX = -Math.sin(rad);
        final double dirZ = Math.cos(rad);
        if (!hasCameraClearance(level, x + HALF_BLOCK, y, z + HALF_BLOCK, dirX, dirZ)) {
            return null;
        }

        final int friendX = (int) Math.floor(x + HALF_BLOCK + dirX * FRIEND_DISTANCE);
        final int friendZ = (int) Math.floor(z + HALF_BLOCK + dirZ * FRIEND_DISTANCE);
        final int friendY = surfaceY(level, friendX, friendZ);
        if (friendY < minSurfaceY
                || friendY > maxSurfaceY
                || friendY > y
                || y - friendY > MAX_ELEVATION_DELTA) {
            return null;
        }
        final BlockPos friendFeet = new BlockPos(friendX, friendY, friendZ);
        if (!spec.biomeMatcher().test(level.getBiome(friendFeet))
                || !spec.groundMatcher().test(level.getBlockState(friendFeet.below()))
                || !isHeadClear(level, friendFeet)
                || !isFlatFootprint(level, friendX, friendY, friendZ)) {
            return null;
        }
        if (!hasClearSightline(level, viewerFeet, dirX, dirZ, FRIEND_DISTANCE, friendY)) {
            return null;
        }

        final Vec3 viewerPos = new Vec3(x + HALF_BLOCK, y, z + HALF_BLOCK);
        final Vec3 friendPos = new Vec3(friendX + HALF_BLOCK, friendY, friendZ + HALF_BLOCK);
        final float toFriendYaw = yawTowards(viewerPos, friendPos);
        // Offset the camera slightly left of the friend so the friend stands clearly to the right
        // of the viewer in third-person back view instead of hidden behind the viewer's torso.
        final float exactViewerYaw = wrapAngle(toFriendYaw - CAMERA_SUBJECT_OFFSET_DEGREES);
        final double cameraRad = Math.toRadians(exactViewerYaw);
        if (!hasCameraClearance(
                level, viewerPos.x, y, viewerPos.z, -Math.sin(cameraRad), Math.cos(cameraRad))) {
            return null;
        }
        final float exactFriendYaw = wrapAngle(toFriendYaw + HALF_TURN_DEGREES);
        final int score =
                scenicScore(
                        level, viewerFeet, -Math.sin(cameraRad), Math.cos(cameraRad), spec.kind());
        return new ScenicSpot(
                viewerPos, friendPos, exactViewerYaw, PLAYER_PITCH, exactFriendYaw, score);
    }

    private static ScenicSpot findDesertNaturalLavaLakeSpot(
            final ServerLevel level, final BlockPos spawn) {
        final BlockPos desertOrigin =
                findBiomeCenter(level, spawn, holder -> holder.is(Biomes.DESERT), "desert");
        final int originChunkX = SectionPos.blockToSectionCoord(desertOrigin.getX());
        final int originChunkZ = SectionPos.blockToSectionCoord(desertOrigin.getZ());
        final int seaLevel = level.getSeaLevel();
        final int minLavaY = seaLevel - LAVA_MIN_SURFACE_OFFSET;
        final int seaQuartY = QuartPos.fromBlock(seaLevel);

        final Set<Long> visitedLavaCells = new HashSet<>();
        ScenicSpot bestOverall = null;
        int bestPoolSize = 0;

        for (int ring = 0; ring <= LAVA_CHUNK_SEARCH_RADIUS; ring++) {
            for (int dx = -ring; dx <= ring; dx++) {
                final int step = Math.abs(dx) == ring ? 1 : ring * 2;
                for (int dz = -ring; dz <= ring; dz += step) {
                    final int chunkX = originChunkX + dx;
                    final int chunkZ = originChunkZ + dz;
                    final Holder<Biome> chunkBiome =
                            level.getUncachedNoiseBiome(
                                    QuartPos.fromSection(chunkX) + CHUNK_CENTER_QUART,
                                    seaQuartY,
                                    QuartPos.fromSection(chunkZ) + CHUNK_CENTER_QUART);
                    if (!chunkBiome.is(Biomes.DESERT)) {
                        continue;
                    }
                    final LavaPoolCandidate candidate =
                            scanChunkForDesertLavaLake(
                                    level, chunkX, chunkZ, minLavaY, visitedLavaCells);
                    if (candidate != null
                            && (bestOverall == null
                                    || candidate.spot().score() > bestOverall.score())) {
                        bestOverall = candidate.spot();
                        bestPoolSize = candidate.poolSize();
                    }
                }
            }
            if (bestOverall != null
                    && bestPoolSize >= PREFERRED_LAVA_LAKE_BLOCKS
                    && ring >= MIN_LAVA_SEARCH_RINGS) {
                break;
            }
        }
        if (bestOverall == null) {
            throw new AssertionError(
                    "Could not find a large natural open-sky desert lava lake near "
                            + desertOrigin);
        }
        SimpleTPA.LOGGER.info(
                "Selected open-sky desert lava lake: poolBlocks={} viewer={} friend={} score={}",
                bestPoolSize,
                bestOverall.viewerPos(),
                bestOverall.friendPos(),
                bestOverall.score());
        return bestOverall;
    }

    private static LavaPoolCandidate scanChunkForDesertLavaLake(
            final ServerLevel level,
            final int chunkX,
            final int chunkZ,
            final int minLavaY,
            final Set<Long> visitedLavaCells) {
        final ChunkAccess chunk = level.getChunk(chunkX, chunkZ);
        final int baseX = SectionPos.sectionToBlockCoord(chunkX);
        final int baseZ = SectionPos.sectionToBlockCoord(chunkZ);
        LavaPoolCandidate bestInChunk = null;
        for (int lx = 0; lx < CHUNK_SIZE; lx += 2) {
            for (int lz = 0; lz < CHUNK_SIZE; lz += 2) {
                final int topY = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, lx, lz);
                if (topY < minLavaY) {
                    continue;
                }
                final BlockPos candidate = new BlockPos(baseX + lx, topY, baseZ + lz);
                if (visitedLavaCells.contains(candidate.asLong())
                        || !isSurfaceLavaSource(level, candidate)
                        || !level.getBiome(candidate).is(Biomes.DESERT)) {
                    continue;
                }
                final List<BlockPos> pool = collectSurfaceLavaPool(level, candidate);
                for (BlockPos cell : pool) {
                    visitedLavaCells.add(cell.asLong());
                }
                if (pool.size() < MIN_LAVA_LAKE_BLOCKS) {
                    continue;
                }
                final ScenicSpot spot = evaluateDesertLavaLake(level, pool);
                if (spot != null
                        && (bestInChunk == null || spot.score() > bestInChunk.spot().score())) {
                    bestInChunk = new LavaPoolCandidate(spot, pool.size());
                }
            }
        }
        return bestInChunk;
    }

    private static boolean isSurfaceLavaSource(final ServerLevel level, final BlockPos pos) {
        final BlockState state = level.getBlockState(pos);
        return state.getFluidState().is(FluidTags.LAVA)
                && state.getFluidState().isSource()
                && level.canSeeSky(pos.above())
                && isHeadClear(level, pos.above());
    }

    private static List<BlockPos> collectSurfaceLavaPool(
            final ServerLevel level, final BlockPos seed) {
        final List<BlockPos> pool = new ArrayList<>();
        final Set<Long> seen = new HashSet<>();
        final Queue<BlockPos> queue = new ArrayDeque<>();
        seen.add(seed.asLong());
        queue.add(seed);
        while (!queue.isEmpty()) {
            final BlockPos current = queue.poll();
            pool.add(current);
            for (Direction dir : Direction.Plane.HORIZONTAL) {
                final BlockPos next = current.relative(dir);
                if (Math.abs(next.getX() - seed.getX()) > LAVA_POOL_MAX_EXTENT
                        || Math.abs(next.getZ() - seed.getZ()) > LAVA_POOL_MAX_EXTENT) {
                    continue;
                }
                if (seen.contains(next.asLong())) {
                    continue;
                }
                if (isSurfaceLavaSource(level, next)) {
                    seen.add(next.asLong());
                    queue.add(next);
                }
            }
        }
        return pool;
    }

    private static ScenicSpot evaluateDesertLavaLake(
            final ServerLevel level, final List<BlockPos> pool) {
        ScenicSpot best = null;
        int bestScore = Integer.MIN_VALUE;
        final Set<Long> poolSet = new HashSet<>();
        for (BlockPos cell : pool) {
            poolSet.add(cell.asLong());
        }

        for (BlockPos friendLava : pool) {
            final int lavaNeighbors = countLavaNeighbors(poolSet, friendLava);
            if (lavaNeighbors < MIN_LAVA_NEIGHBORS) {
                continue;
            }
            // GameTestPlayer sends no client movement packets so ServerGamePacketListenerImpl
            // keeps it at the teleported surface lava Y without sinking
            // (ServerGamePacketListenerImpl.java:322-328; RemotePlayer.java:17,43-65).
            final ScenicSpot bankSpot =
                    findBestBankForLavaCell(level, friendLava, pool.size(), lavaNeighbors);
            if (bankSpot != null && bankSpot.score() > bestScore) {
                bestScore = bankSpot.score();
                best = bankSpot;
            }
        }
        return best;
    }

    private static int countLavaNeighbors(final Set<Long> poolSet, final BlockPos pos) {
        int count = 0;
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            if (poolSet.contains(pos.relative(dir).asLong())) {
                count++;
            }
        }
        return count;
    }

    private static ScenicSpot findBestBankForLavaCell(
            final ServerLevel level,
            final BlockPos friendLava,
            final int poolSize,
            final int lavaNeighbors) {
        ScenicSpot best = null;
        int bestScore = Integer.MIN_VALUE;
        final Vec3 friendPos =
                new Vec3(
                        friendLava.getX() + HALF_BLOCK,
                        friendLava.getY(),
                        friendLava.getZ() + HALF_BLOCK);

        for (int vx = -LAVA_BANK_SCAN_RADIUS; vx <= LAVA_BANK_SCAN_RADIUS; vx++) {
            for (int vz = -LAVA_BANK_SCAN_RADIUS; vz <= LAVA_BANK_SCAN_RADIUS; vz++) {
                final double dist = Math.hypot(vx, vz);
                if (dist < LAVA_MIN_VIEWER_DISTANCE || dist > LAVA_MAX_VIEWER_DISTANCE) {
                    continue;
                }
                final int x = friendLava.getX() + vx;
                final int z = friendLava.getZ() + vz;
                final int y = surfaceY(level, x, z);
                if (y < friendLava.getY() || y > friendLava.getY() + MAX_LAVA_OVERLOOK_DELTA) {
                    continue;
                }
                final BlockPos viewerFeet = new BlockPos(x, y, z);
                final BlockState ground = level.getBlockState(viewerFeet.below());
                if (!isDesertBankGround(ground)
                        || !level.getBiome(viewerFeet).is(Biomes.DESERT)
                        || !isHeadClear(level, viewerFeet)
                        || !isFlatFootprint(level, x, y, z)) {
                    continue;
                }
                final Vec3 viewerPos = new Vec3(x + HALF_BLOCK, y, z + HALF_BLOCK);
                final float toFriendYaw = yawTowards(viewerPos, friendPos);
                final double toFriendRad = Math.toRadians(toFriendYaw);
                if (!hasClearSightline(
                        level,
                        viewerFeet,
                        -Math.sin(toFriendRad),
                        Math.cos(toFriendRad),
                        dist,
                        friendLava.getY() + 1)) {
                    continue;
                }
                final float exactViewerYaw = wrapAngle(toFriendYaw - CAMERA_SUBJECT_OFFSET_DEGREES);
                final double cameraRad = Math.toRadians(exactViewerYaw);
                final double camDirX = -Math.sin(cameraRad);
                final double camDirZ = Math.cos(cameraRad);
                if (!hasCameraClearance(level, viewerPos.x, y, viewerPos.z, camDirX, camDirZ)) {
                    continue;
                }
                final float exactFriendYaw = wrapAngle(toFriendYaw + HALF_TURN_DEGREES);
                final float viewerPitch =
                        Math.clamp(
                                pitchTowards(viewerPos, friendPos), MIN_LAVA_PITCH, MAX_LAVA_PITCH);
                final int score =
                        desertLavaScore(
                                level,
                                viewerFeet,
                                friendLava.getY(),
                                camDirX,
                                camDirZ,
                                poolSize,
                                lavaNeighbors);
                if (score > bestScore) {
                    bestScore = score;
                    best =
                            new ScenicSpot(
                                    viewerPos,
                                    friendPos,
                                    exactViewerYaw,
                                    viewerPitch,
                                    exactFriendYaw,
                                    score);
                }
            }
        }
        return best;
    }

    private static int desertLavaScore(
            final ServerLevel level,
            final BlockPos viewerFeet,
            final int lavaY,
            final double dirX,
            final double dirZ,
            final int poolSize,
            final int lavaNeighbors) {
        int score = scenicScore(level, viewerFeet, dirX, dirZ, EnumBiomeKind.DESERT);
        score += poolSize * LAVA_POOL_SIZE_WEIGHT;
        score += lavaNeighbors * LAVA_NEIGHBOR_WEIGHT;
        if (viewerFeet.getY() > lavaY) {
            score += LAVA_OVERLOOK_BONUS;
        }
        final double perpX = -dirZ;
        final double perpZ = dirX;
        int visibleLava = 0;
        for (int dist = 2; dist <= LAVA_BANK_SCAN_RADIUS + LAVA_VISIBLE_SCAN_MARGIN; dist++) {
            for (int side = -LAVA_VISIBLE_SCAN_SIDE; side <= LAVA_VISIBLE_SCAN_SIDE; side++) {
                final int sx = (int) Math.floor(viewerFeet.getX() + dirX * dist + perpX * side);
                final int sz = (int) Math.floor(viewerFeet.getZ() + dirZ * dist + perpZ * side);
                if (isSurfaceLavaSource(level, new BlockPos(sx, lavaY, sz))) {
                    visibleLava++;
                }
            }
        }
        score += visibleLava * LAVA_VISIBLE_WEIGHT;
        return score;
    }

    private static boolean isPlainsBiome(final Holder<Biome> biome) {
        return biome.is(Biomes.PLAINS) || biome.is(Biomes.SUNFLOWER_PLAINS);
    }

    private static boolean isSnowyTaigaGround(final BlockState state) {
        return state.is(Blocks.GRASS_BLOCK)
                || state.is(BlockTags.SNOW)
                || state.is(Blocks.PODZOL)
                || state.is(Blocks.COARSE_DIRT);
    }

    private static boolean isBadlandsGround(final BlockState state) {
        return state.is(BlockTags.SAND)
                || state.is(BlockTags.TERRACOTTA)
                || state.is(Blocks.RED_SANDSTONE)
                || state.is(Blocks.COARSE_DIRT);
    }

    private static boolean isDesertBankGround(final BlockState state) {
        return state.is(BlockTags.SAND) || state.is(Blocks.SANDSTONE) || state.is(Blocks.STONE);
    }

    private static boolean isFlatFootprint(
            final ServerLevel level, final int cx, final int y, final int cz) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                final int sy = surfaceY(level, cx + dx, cz + dz);
                if (sy > y || y - sy > MAX_ELEVATION_DELTA) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean hasCameraClearance(
            final ServerLevel level,
            final double startX,
            final int startY,
            final double startZ,
            final double dirX,
            final double dirZ) {
        final double perpX = -dirZ;
        final double perpZ = dirX;
        for (int step = 1; step <= CAMERA_CLEARANCE_BLOCKS; step++) {
            for (int side = -CAMERA_LATERAL_CLEARANCE; side <= CAMERA_LATERAL_CLEARANCE; side++) {
                final int cx = (int) Math.floor(startX - dirX * step + perpX * side);
                final int cz = (int) Math.floor(startZ - dirZ * step + perpZ * side);
                if (side == 0 && surfaceY(level, cx, cz) > startY) {
                    return false;
                }
                for (int dy = 1; dy <= CAMERA_CLEARANCE_HEIGHT; dy++) {
                    final BlockState state = level.getBlockState(new BlockPos(cx, startY + dy, cz));
                    if (!isPassable(state)) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    private static boolean hasClearSightline(
            final ServerLevel level,
            final BlockPos viewerFeet,
            final double dirX,
            final double dirZ,
            final double distance,
            final int targetY) {
        final double startX = viewerFeet.getX() + HALF_BLOCK;
        final int startY = viewerFeet.getY();
        final double startZ = viewerFeet.getZ() + HALF_BLOCK;
        final int steps = (int) Math.ceil(distance);
        final int maxGroundY = Math.max(startY, targetY);
        final int minAirY = Math.min(startY, targetY);
        for (int step = 1; step < steps; step++) {
            final int cx = (int) Math.floor(startX + dirX * step);
            final int cz = (int) Math.floor(startZ + dirZ * step);
            if (surfaceY(level, cx, cz) > maxGroundY) {
                return false;
            }
            for (int dy = 1; dy <= SIGHTLINE_CLEARANCE_HEIGHT; dy++) {
                final BlockState state = level.getBlockState(new BlockPos(cx, minAirY + dy, cz));
                if (!isPassable(state)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static int scenicScore(
            final ServerLevel level,
            final BlockPos viewerFeet,
            final double dirX,
            final double dirZ,
            final EnumBiomeKind kind) {
        final int x = viewerFeet.getX();
        final int y = viewerFeet.getY();
        final int z = viewerFeet.getZ();
        int score = 0;
        final double perpX = -dirZ;
        final double perpZ = dirX;
        for (int dist = CLOSE_CANOPY_STEP; dist <= CLOSE_CANOPY_RADIUS; dist += CLOSE_CANOPY_STEP) {
            for (int side = -CLOSE_CANOPY_RADIUS / 2;
                    side <= CLOSE_CANOPY_RADIUS / 2;
                    side += CLOSE_CANOPY_STEP) {
                final int sx = (int) Math.floor(x + dirX * dist + perpX * side);
                final int sz = (int) Math.floor(z + dirZ * dist + perpZ * side);
                final int topMotion = heightAt(level, Heightmap.Types.MOTION_BLOCKING, sx, sz);
                final int topNoLeaves = surfaceY(level, sx, sz);
                if (topMotion > topNoLeaves) {
                    score -= CLOSE_CANOPY_PENALTY;
                } else if (topNoLeaves <= y + MAX_ELEVATION_DELTA) {
                    score += OPEN_SKY_WEIGHT;
                }
            }
        }
        int featureHits = 0;
        int hillsSeen = 0;
        for (int dist = SCENIC_MIN_DISTANCE; dist <= SCENIC_MAX_DISTANCE; dist += SCENIC_STEP) {
            for (int side = -SCENIC_LATERAL_HALF_SPAN;
                    side <= SCENIC_LATERAL_HALF_SPAN;
                    side += SCENIC_STEP) {
                final int sx = (int) Math.floor(x + dirX * dist + perpX * side);
                final int sz = (int) Math.floor(z + dirZ * dist + perpZ * side);
                final int topMotion = heightAt(level, Heightmap.Types.MOTION_BLOCKING, sx, sz);
                final int topNoLeaves = surfaceY(level, sx, sz);
                final BlockState ground =
                        level.getBlockState(new BlockPos(sx, topNoLeaves - 1, sz));
                final BlockState surface = level.getBlockState(new BlockPos(sx, topNoLeaves, sz));
                if (topMotion > topNoLeaves) {
                    final BlockState canopy =
                            level.getBlockState(new BlockPos(sx, topMotion - 1, sz));
                    if (canopy.is(BlockTags.LEAVES)
                            && (kind == EnumBiomeKind.PLAINS
                                    || kind == EnumBiomeKind.SNOWY_TAIGA)) {
                        featureHits++;
                    }
                } else {
                    score += OPEN_SKY_WEIGHT;
                }
                if (topNoLeaves >= y + SCENIC_HILL_MIN_DELTA
                        && topNoLeaves <= y + SCENIC_HILL_MAX_DELTA) {
                    hillsSeen++;
                }
                score += biomeSurfaceScore(kind, ground, surface);
                if (kind == EnumBiomeKind.BADLANDS && ground.is(BlockTags.TERRACOTTA)) {
                    featureHits++;
                } else if (kind == EnumBiomeKind.SNOWY_TAIGA
                        && (surface.is(BlockTags.SNOW) || ground.is(BlockTags.SNOW))) {
                    featureHits++;
                }
            }
        }
        score += Math.min(featureHits, SCENIC_FEATURE_CAP) * SCENIC_FEATURE_WEIGHT;
        score += Math.min(hillsSeen, SCENIC_HILL_CAP) * SCENIC_HILL_WEIGHT;
        return score;
    }

    private static int biomeSurfaceScore(
            final EnumBiomeKind kind, final BlockState ground, final BlockState surface) {
        return switch (kind) {
            case PLAINS -> ground.is(Blocks.GRASS_BLOCK) ? 1 : 0;
            case SNOWY_TAIGA ->
                    (surface.is(BlockTags.SNOW) || ground.is(BlockTags.SNOW))
                            ? BIOME_SURFACE_WEIGHT
                            : 0;
            case BADLANDS ->
                    (ground.is(BlockTags.TERRACOTTA) || ground.is(BlockTags.SAND))
                            ? BIOME_SURFACE_WEIGHT
                            : 0;
            case DESERT ->
                    (ground.is(BlockTags.SAND) || ground.is(Blocks.SANDSTONE))
                            ? BIOME_SURFACE_WEIGHT
                            : 0;
        };
    }

    private static int surfaceY(final ServerLevel level, final int x, final int z) {
        return heightAt(level, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
    }

    private static int heightAt(
            final ServerLevel level, final Heightmap.Types type, final int x, final int z) {
        return level.getChunk(SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z))
                        .getHeight(
                                type, SectionPos.sectionRelative(x), SectionPos.sectionRelative(z))
                + 1;
    }

    private static boolean isHeadClear(final ServerLevel level, final BlockPos feet) {
        return level.canSeeSky(feet.above())
                && isPassable(level.getBlockState(feet))
                && isPassable(level.getBlockState(feet.above()))
                && isPassable(level.getBlockState(feet.above(HEAD_CLEARANCE_BLOCKS)));
    }

    private static boolean isPassable(final BlockState state) {
        return state.isAir() || state.canBeReplaced();
    }

    private static float yawTowards(final Vec3 from, final Vec3 to) {
        final double eyeHeight = EntityTypes.PLAYER.getDimensions().eyeHeight();
        final Vec3 delta = to.subtract(from.add(0.0D, eyeHeight, 0.0D));
        return (float) Math.toDegrees(Math.atan2(delta.z, delta.x)) - QUARTER_TURN_DEGREES;
    }

    private static float pitchTowards(final Vec3 from, final Vec3 to) {
        final double eyeHeight = EntityTypes.PLAYER.getDimensions().eyeHeight();
        final Vec3 delta =
                to.add(0.0D, eyeHeight * HALF_BLOCK, 0.0D)
                        .subtract(from.add(0.0D, eyeHeight, 0.0D));
        final double horizontal = Math.hypot(delta.x, delta.z);
        return (float) -Math.toDegrees(Math.atan2(delta.y, horizontal));
    }

    private static ServerPlayer player(final MinecraftServer server, final String name) {
        final ServerPlayer player = server.getPlayerList().getPlayerByName(name);
        if (player == null) {
            throw new AssertionError("Expected " + name + " to remain connected.");
        }
        return player;
    }

    private enum EnumBiomeKind {
        PLAINS,
        SNOWY_TAIGA,
        BADLANDS,
        DESERT
    }

    private record BiomeSpec(
            Predicate<Holder<Biome>> biomeMatcher,
            Predicate<BlockState> groundMatcher,
            EnumBiomeKind kind) {}

    private record GallerySpots(
            ScenicSpot plains,
            ScenicSpot snowyTaiga,
            ScenicSpot badlands,
            ScenicSpot desertLavaLake) {}

    private record LavaPoolCandidate(ScenicSpot spot, int poolSize) {}

    private record ScenicSpot(
            Vec3 viewerPos,
            Vec3 friendPos,
            float viewerYaw,
            float viewerPitch,
            float friendYaw,
            int score) {}

    private record ViewerLoadout(
            Item helmet,
            Item chestplate,
            Item leggings,
            Item boots,
            boolean shield,
            Item sword,
            Item axeOrRod,
            Item shovelOrBow,
            StackSpec pickaxeOrPearl,
            StackSpec food,
            StackSpec healing,
            StackSpec blocks,
            List<StackSpec> inventoryExtras,
            int xpLevel,
            float xpProgress,
            float health,
            int foodLevel,
            boolean absorption) {}

    private record StackSpec(Item item, int count) {
        ItemStack toStack() {
            return new ItemStack(this.item, this.count);
        }
    }

    private record FriendLoadout(
            Item helmet,
            Item chestplate,
            Item leggings,
            Item boots,
            Item mainHand,
            boolean shield,
            boolean fireResistance) {}
}

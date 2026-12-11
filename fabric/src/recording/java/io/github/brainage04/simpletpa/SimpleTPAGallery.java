package io.github.brainage04.simpletpa;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import com.mojang.datafixers.util.Pair;
import io.github.brainage04.brainagelib.gametest.GameTestPlayer;
import io.github.brainage04.minecraftmodconventions.ClientGameTestServers;
import io.github.brainage04.minecraftmodconventions.ClientGameTestWaits;
import io.github.brainage04.simpletpa.command.TPRequestCommand;
import io.github.brainage04.simpletpa.data.InstantTpaWhitelist;
import java.nio.file.Path;
import java.util.Properties;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ActiveTextCollector;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.protocol.game.ServerboundChatCommandPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.food.FoodConstants;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.Vec3;

/**
 * Captures natural-world, third-person 1920x1080 gallery screenshots for SimpleTPA without any
 * recorder or test HUD overlays.
 */
@SuppressWarnings("UnstableApiUsage")
public final class SimpleTPAGallery implements FabricClientGameTest {
    private static final String OUTPUT_DIR_PROPERTY = "simpletpa.gallery.outputDir";
    private static final String DEFAULT_OUTPUT_DIR = "build/gallery";
    private static final String GALLERY_SEED = "8675309";
    private static final String FRIEND_NAME = "Sam";

    private static final Identifier RECORDING_HUD_ID =
            Identifier.fromNamespaceAndPath(
                    "minecraftmodconventions", "gametest_recording_feedback");

    private static final int SCREENSHOT_WIDTH = 1920;
    private static final int SCREENSHOT_HEIGHT = 1080;
    private static final int GALLERY_GUI_SCALE = 3;
    private static final int GALLERY_VIEW_DISTANCE = 10;
    private static final int GALLERY_SIMULATION_DISTANCE = 8;
    private static final int CHUNK_WINDOW_RADIUS = 5;
    private static final int CHUNK_WAIT_TIMEOUT_TICKS = 600;
    private static final int RENDER_STABLE_TICKS = 8;
    private static final int RENDER_WAIT_TIMEOUT_TICKS = 400;

    private static final int MORNING_TIME = 3000;
    private static final float PLAYER_PITCH = 7.0F;
    private static final float FRIEND_PITCH = 0.0F;
    private static final float CAMERA_SUBJECT_OFFSET_DEGREES = 16.0F;
    private static final double FRIEND_DISTANCE = 6.5D;
    private static final double MAGMA_DISTANCE = 5.5D;
    private static final double HALF_BLOCK = 0.5D;
    private static final double POSITION_EPSILON = 1.0E-4D;
    private static final double CLIENT_ARRIVAL_EPSILON = 0.05D;
    private static final float ROTATION_EPSILON = 1.0E-2F;

    private static final int MAX_ELEVATION_ABOVE_SEA = 100;
    private static final int MAX_ELEVATION_DELTA = 1;
    private static final int CAMERA_CLEARANCE_BLOCKS = 5;
    private static final int CAMERA_CLEARANCE_HEIGHT = 3;
    private static final int CAMERA_LATERAL_CLEARANCE = 1;
    private static final int BIOME_SEARCH_RADIUS = 1024;
    private static final int BIOME_HORIZONTAL_STEP = 32;
    private static final int BIOME_VERTICAL_STEP = 64;
    private static final int SIGHTLINE_CLEARANCE_HEIGHT = 2;
    private static final int HEAD_CLEARANCE_BLOCKS = 2;
    private static final int SCENIC_MIN_DISTANCE = 16;
    private static final int SCENIC_MAX_DISTANCE = 36;
    private static final int SCENIC_STEP = 4;
    private static final int SCENIC_LATERAL_HALF_SPAN = 12;
    private static final int CLOSE_CANOPY_RADIUS = 10;
    private static final int CLOSE_CANOPY_STEP = 2;
    private static final int CLOSE_CANOPY_PENALTY = 4;
    private static final int OPEN_SKY_WEIGHT = 2;
    private static final int PLAINS_BIOME_BONUS = 40;
    private static final int SCENIC_HILL_MIN_DELTA = 2;
    private static final int SCENIC_HILL_MAX_DELTA = 14;
    private static final int SCENIC_TREE_CAP = 10;
    private static final int SCENIC_TREE_WEIGHT = 2;
    private static final int SCENIC_HILL_CAP = 10;
    private static final int SCENIC_HILL_WEIGHT = 2;
    private static final int SCAN_STEP = 4;
    private static final int PRIMARY_SCAN_RADIUS = 32;
    private static final int SECONDARY_MIN_OFFSET = 16;
    private static final int SECONDARY_SCAN_RADIUS = 48;
    private static final int MAGMA_PATCH_RADIUS = 2;
    private static final int MAGMA_CORE_RADIUS = 1;
    private static final int SCENE_COUNT = 3;

    private static final int TORCH_COUNT = 32;
    private static final int BREAD_COUNT = 16;
    private static final int COBBLESTONE_COUNT = 48;
    private static final int PLANKS_COUNT = 32;
    private static final int BEEF_COUNT = 12;

    private static final int HOTBAR_SWORD = 0;
    private static final int HOTBAR_PICKAXE = 1;
    private static final int HOTBAR_AXE = 2;
    private static final int HOTBAR_TORCH = 3;
    private static final int HOTBAR_BREAD = 4;
    private static final int HOTBAR_COBBLE = 5;
    private static final int HOTBAR_PLANKS = 6;
    private static final int HOTBAR_WATER = 7;
    private static final int HOTBAR_BEEF = 8;

    private static final int CHAT_SYNC_TICKS = 4;
    private static final int CHAT_OPEN_TICKS = 4;
    private static final int HOVER_SETTLE_TICKS = 2;
    private static final int CLOSE_SETTLE_TICKS = 2;
    private static final int ARRIVAL_SYNC_TICKS = 6;
    private static final int CLIENT_ARRIVAL_TIMEOUT_TICKS = 40;
    private static final int SETTLE_TICKS = 6;
    private static final int BLOCK_UPDATE_FLAGS = 3;
    private static final float FULL_TURN_DEGREES = 360.0F;
    private static final float HALF_TURN_DEGREES = 180.0F;
    private static final float QUARTER_TURN_DEGREES = 90.0F;
    private static final float[] CANDIDATE_YAWS = {
        0.0F, 45.0F, 90.0F, 135.0F, 180.0F, -135.0F, -90.0F, -45.0F
    };

    private static final String SHOT_TPA_REQUEST = "01-tpa-request";
    private static final String SHOT_CLICK_ACCEPT = "02-click-accept-arrival";
    private static final String SHOT_AUTO_ACCEPT = "03-auto-accept-whitelist";
    private static final String SHOT_SAFETY_BLOCKED = "04-landing-safety-blocked";

    @Override
    public void runTest(final ClientGameTestContext context) {
        final Path outputDir = Path.of(System.getProperty(OUTPUT_DIR_PROPERTY, DEFAULT_OUTPUT_DIR));
        final String playerName = context.computeOnClient(client -> client.getUser().getName());

        context.runOnClient(
                client -> {
                    HudElementRegistry.removeElement(RECORDING_HUD_ID);
                    client.options.autoSuggestions().set(false);
                    client.options.guiScale().set(GALLERY_GUI_SCALE);
                    client.options.renderDistance().set(GALLERY_VIEW_DISTANCE);
                    client.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                });

        final Properties serverProperties = naturalServerProperties();
        final ScenicSpot[] spots = new ScenicSpot[SCENE_COUNT];

        try (TestDedicatedServerContext server =
                context.worldBuilder()
                        .setUseConsistentSettings(false)
                        .adjustSettings(SimpleTPAGallery::configureNormalWorld)
                        .createServer(serverProperties)) {
            final GameTestPlayer friend = prepareWorld(server, spots);
            try {
                ClientGameTestServers.connectToDedicatedServer(
                        context, server, "SimpleTPA Gallery");
                ClientGameTestServers.assertClientWorldAndPlayerAvailable(context);
                setupClientAndGear(context, server, playerName, spots[0]);
                captureRequestAndAccept(context, server, playerName, spots[0], outputDir);
                captureAutoAccept(context, server, playerName, spots[1], outputDir);
                captureSafetyBlocked(context, server, playerName, spots[2], outputDir);
            } finally {
                server.runOnServer(minecraftServer -> friend.close());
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
        uiState.setDifficulty(Difficulty.PEACEFUL);
    }

    private static Properties naturalServerProperties() {
        final Properties properties = new Properties();
        properties.setProperty(
                "server-port", Integer.toString(ClientGameTestServers.findAvailablePort()));
        properties.setProperty("level-type", "minecraft:normal");
        properties.setProperty("level-seed", GALLERY_SEED);
        properties.setProperty("generate-structures", "true");
        properties.setProperty("view-distance", Integer.toString(GALLERY_VIEW_DISTANCE));
        properties.setProperty(
                "simulation-distance", Integer.toString(GALLERY_SIMULATION_DISTANCE));
        properties.setProperty("spawn-protection", "0");
        properties.setProperty("difficulty", "peaceful");
        properties.setProperty("spawn-monsters", "false");
        properties.setProperty("max-players", "2");
        properties.setProperty("max-tick-time", "-1");
        return properties;
    }

    private static GameTestPlayer prepareWorld(
            final TestDedicatedServerContext server, final ScenicSpot[] spots) {
        return server.computeOnServer(
                minecraftServer -> {
                    final ServerLevel level = minecraftServer.overworld();
                    if (level.isFlat()) {
                        throw new AssertionError(
                                "Gallery world must be a normal Overworld, not superflat.");
                    }
                    configureDaylightAndRules(minecraftServer);
                    final BlockPos spawn = level.getRespawnData().pos();
                    final Pair<BlockPos, Holder<Biome>> plains =
                            level.findClosestBiome3d(
                                    holder ->
                                            holder.is(Biomes.PLAINS)
                                                    || holder.is(Biomes.SUNFLOWER_PLAINS),
                                    spawn,
                                    BIOME_SEARCH_RADIUS,
                                    BIOME_HORIZONTAL_STEP,
                                    BIOME_VERTICAL_STEP);
                    final BlockPos searchOrigin = plains != null ? plains.getFirst() : spawn;
                    spots[0] =
                            findScenicSpot(
                                    level, searchOrigin, 0, PRIMARY_SCAN_RADIUS, FRIEND_DISTANCE);
                    spots[1] =
                            findScenicSpot(
                                    level,
                                    BlockPos.containing(spots[0].viewerPos()),
                                    SECONDARY_MIN_OFFSET,
                                    SECONDARY_SCAN_RADIUS,
                                    FRIEND_DISTANCE);
                    spots[2] =
                            findScenicSpot(
                                    level,
                                    BlockPos.containing(spots[1].viewerPos()),
                                    SECONDARY_MIN_OFFSET,
                                    SECONDARY_SCAN_RADIUS,
                                    MAGMA_DISTANCE);
                    buildNaturalMagmaPatch(
                            level, BlockPos.containing(spots[2].friendPos()).below());

                    minecraftServer.setRespawnData(
                            LevelData.RespawnData.of(
                                    level.dimension(),
                                    BlockPos.containing(spots[0].viewerPos()),
                                    spots[0].viewerYaw(),
                                    PLAYER_PITCH));

                    final GameTestPlayer friend =
                            SimpleTPAFakePlayerScenario.join(level, FRIEND_NAME);
                    equipFriend(friend.player());
                    placeFriendAtSpot(friend.player(), spots[0]);
                    return friend;
                });
    }

    private static void configureDaylightAndRules(final MinecraftServer server) {
        server.getCommands()
                .performPrefixedCommand(
                        server.createCommandSourceStack().withSuppressedOutput(),
                        "time set " + MORNING_TIME);
        server.getCommands()
                .performPrefixedCommand(
                        server.createCommandSourceStack().withSuppressedOutput(), "weather clear");
        server.getGameRules().set(GameRules.ADVANCE_TIME, false, server);
        server.getGameRules().set(GameRules.ADVANCE_WEATHER, false, server);
        server.getGameRules().set(GameRules.SPAWN_MOBS, false, server);
        server.getGameRules().set(GameRules.SHOW_ADVANCEMENT_MESSAGES, false, server);
        server.getGameRules().set(GameRules.RESPAWN_RADIUS, 0, server);
    }

    private static void setupClientAndGear(
            final ClientGameTestContext context,
            final TestDedicatedServerContext server,
            final String playerName,
            final ScenicSpot startSpot) {
        server.runOnServer(
                minecraftServer -> {
                    final ServerPlayer viewer = player(minecraftServer, playerName);
                    equipViewer(viewer);
                    placeViewerAtSpot(viewer, startSpot);
                    placeFriendAtSpot(friend(minecraftServer), startSpot);
                });
        context.runOnClient(
                client -> {
                    client.options.renderDistance().set(GALLERY_VIEW_DISTANCE);
                    client.options.broadcastOptions();
                    client.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                    client.gui.hud.getChat().clearMessages(false);
                });
        waitForSceneReady(context);
    }

    private static void captureRequestAndAccept(
            final ClientGameTestContext context,
            final TestDedicatedServerContext server,
            final String playerName,
            final ScenicSpot spot,
            final Path outputDir) {
        clearChat(context);
        server.runOnServer(
                minecraftServer -> {
                    final ServerPlayer viewer = player(minecraftServer, playerName);
                    final ServerPlayer friend = friend(minecraftServer);
                    clearRequests(friend, viewer);
                    placeViewerAtSpot(viewer, spot);
                    placeFriendAtSpot(friend, spot);
                    runPlayerCommand(friend, "tpa " + playerName);
                });
        context.waitTicks(CHAT_SYNC_TICKS);
        captureShot(context, outputDir, SHOT_TPA_REQUEST);

        context.setScreen(() -> new ChatScreen("", false));
        context.waitTicks(CHAT_OPEN_TICKS);
        final String acceptCommand =
                "/tpaccept "
                        + server.computeOnServer(
                                minecraftServer -> friend(minecraftServer).getUUID());
        final double[] button =
                context.computeOnClient(client -> findRunCommand(client, acceptCommand));
        context.getInput().setCursorPos(button[0], button[1]);
        context.waitTicks(HOVER_SETTLE_TICKS);
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitTicks(ARRIVAL_SYNC_TICKS);
        if (context.computeOnClient(client -> client.gui.screen() instanceof ChatScreen)) {
            context.getInput().pressKey(InputConstants.KEY_ESCAPE);
        }
        context.waitTicks(CLOSE_SETTLE_TICKS);
        waitForClientArrival(context);
        server.runOnServer(
                minecraftServer ->
                        assertExactArrival(
                                friend(minecraftServer), player(minecraftServer, playerName)));
        captureShot(context, outputDir, SHOT_CLICK_ACCEPT);
    }

    private static void captureAutoAccept(
            final ClientGameTestContext context,
            final TestDedicatedServerContext server,
            final String playerName,
            final ScenicSpot spot,
            final Path outputDir) {
        server.runOnServer(
                minecraftServer -> {
                    final ServerPlayer viewer = player(minecraftServer, playerName);
                    final ServerPlayer friend = friend(minecraftServer);
                    clearRequests(friend, viewer);
                    placeViewerAtSpot(viewer, spot);
                    placeFriendAtSpot(friend, spot);
                });
        waitForSceneReady(context);
        clearChat(context);
        server.runOnServer(
                minecraftServer -> {
                    final ServerPlayer viewer = player(minecraftServer, playerName);
                    final ServerPlayer friend = friend(minecraftServer);
                    runPlayerCommand(viewer, "tpautoaccept add " + FRIEND_NAME);
                    runPlayerCommand(friend, "tpa " + playerName);
                });
        context.waitTicks(ARRIVAL_SYNC_TICKS);
        waitForClientArrival(context);
        server.runOnServer(
                minecraftServer ->
                        assertExactArrival(
                                friend(minecraftServer), player(minecraftServer, playerName)));
        captureShot(context, outputDir, SHOT_AUTO_ACCEPT);
    }

    private static void captureSafetyBlocked(
            final ClientGameTestContext context,
            final TestDedicatedServerContext server,
            final String playerName,
            final ScenicSpot spot,
            final Path outputDir) {
        server.runOnServer(
                minecraftServer -> {
                    final ServerPlayer viewer = player(minecraftServer, playerName);
                    final ServerPlayer friend = friend(minecraftServer);
                    clearRequests(friend, viewer);
                    InstantTpaWhitelist.add(friend, viewer);
                    placeViewerAtSpot(viewer, spot);
                    placeFriendAtSpot(friend, spot);
                    friend.setShiftKeyDown(true);
                });
        waitForSceneReady(context);
        clearChat(context);
        server.runOnServer(
                minecraftServer -> {
                    final ServerPlayer viewer = player(minecraftServer, playerName);
                    runPlayerCommand(viewer, "tpa " + FRIEND_NAME);
                });
        context.waitTicks(CHAT_SYNC_TICKS);
        server.runOnServer(
                minecraftServer -> {
                    final ServerPlayer viewer = player(minecraftServer, playerName);
                    final double moved = viewer.position().distanceTo(spot.viewerPos());
                    if (moved > POSITION_EPSILON) {
                        throw new AssertionError(
                                "Expected safety check to block teleport onto magma, but viewer moved "
                                        + moved
                                        + " blocks.");
                    }
                });
        captureShot(context, outputDir, SHOT_SAFETY_BLOCKED);
    }

    private static void waitForClientArrival(final ClientGameTestContext context) {
        context.waitFor(
                client -> {
                    if (client.level == null || client.player == null) {
                        return false;
                    }
                    for (AbstractClientPlayer other : client.level.players()) {
                        if (other != client.player
                                && FRIEND_NAME.equals(other.getScoreboardName())) {
                            return other.position().distanceTo(client.player.position())
                                    <= CLIENT_ARRIVAL_EPSILON;
                        }
                    }
                    return false;
                },
                CLIENT_ARRIVAL_TIMEOUT_TICKS);
        context.waitTicks(CLOSE_SETTLE_TICKS);
    }

    private static void waitForSceneReady(final ClientGameTestContext context) {
        ClientGameTestWaits.waitForChunkWindow(
                context, CHUNK_WINDOW_RADIUS, CHUNK_WAIT_TIMEOUT_TICKS);
        ClientGameTestWaits.waitForRenderSettled(
                context, RENDER_STABLE_TICKS, RENDER_WAIT_TIMEOUT_TICKS);
        context.waitTicks(SETTLE_TICKS);
    }

    private static void clearChat(final ClientGameTestContext context) {
        context.runOnClient(client -> client.gui.hud.getChat().clearMessages(false));
    }

    private static void captureShot(
            final ClientGameTestContext context, final Path outputDir, final String name) {
        context.takeScreenshot(
                TestScreenshotOptions.of(name)
                        .disableCounterPrefix()
                        .withSize(SCREENSHOT_WIDTH, SCREENSHOT_HEIGHT)
                        .withDestinationDir(outputDir));
    }

    private static void equipViewer(final ServerPlayer viewer) {
        viewer.getInventory().clearContent();
        viewer.getInventory().setItem(HOTBAR_SWORD, new ItemStack(Items.DIAMOND_SWORD));
        viewer.getInventory().setItem(HOTBAR_PICKAXE, new ItemStack(Items.DIAMOND_PICKAXE));
        viewer.getInventory().setItem(HOTBAR_AXE, new ItemStack(Items.IRON_AXE));
        viewer.getInventory().setItem(HOTBAR_TORCH, new ItemStack(Items.TORCH, TORCH_COUNT));
        viewer.getInventory().setItem(HOTBAR_BREAD, new ItemStack(Items.BREAD, BREAD_COUNT));
        viewer.getInventory()
                .setItem(HOTBAR_COBBLE, new ItemStack(Items.COBBLESTONE, COBBLESTONE_COUNT));
        viewer.getInventory().setItem(HOTBAR_PLANKS, new ItemStack(Items.OAK_PLANKS, PLANKS_COUNT));
        viewer.getInventory().setItem(HOTBAR_WATER, new ItemStack(Items.WATER_BUCKET));
        viewer.getInventory().setItem(HOTBAR_BEEF, new ItemStack(Items.COOKED_BEEF, BEEF_COUNT));
        viewer.getInventory().setSelectedSlot(HOTBAR_SWORD);
        viewer.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
        viewer.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
        viewer.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
        viewer.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
        viewer.setHealth(viewer.getMaxHealth());
        viewer.getFoodData().setFoodLevel(FoodConstants.MAX_FOOD);
    }

    private static void equipFriend(final ServerPlayer friend) {
        friend.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.GOLDEN_HELMET));
        friend.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
        friend.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
        friend.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.GOLDEN_BOOTS));
        friend.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND_PICKAXE));
        friend.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.TORCH));
        friend.setHealth(friend.getMaxHealth());
        friend.getFoodData().setFoodLevel(FoodConstants.MAX_FOOD);
    }

    private static void placeViewerAtSpot(final ServerPlayer viewer, final ScenicSpot spot) {
        SimpleTPAFakePlayerScenario.place(viewer, spot.viewerPos(), spot.viewerYaw(), PLAYER_PITCH);
    }

    private static void placeFriendAtSpot(final ServerPlayer friend, final ScenicSpot spot) {
        friend.setShiftKeyDown(false);
        SimpleTPAFakePlayerScenario.place(friend, spot.friendPos(), spot.friendYaw(), FRIEND_PITCH);
    }

    private static void runPlayerCommand(final ServerPlayer actor, final String command) {
        actor.connection.handleChatCommand(new ServerboundChatCommandPacket(command));
    }

    private static void clearRequests(final ServerPlayer friend, final ServerPlayer player) {
        TPRequestCommand.TP_REQUESTS.removeIf(
                request ->
                        request.matches(friend.getUUID(), player.getUUID())
                                || request.matches(player.getUUID(), friend.getUUID()));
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

    private static ScenicSpot findScenicSpot(
            final ServerLevel level,
            final BlockPos origin,
            final int minDistanceFromOrigin,
            final int maxRadius,
            final double friendDistance) {
        ScenicSpot best = null;
        int bestScore = Integer.MIN_VALUE;
        final int minSq = minDistanceFromOrigin * minDistanceFromOrigin;
        final int minSurfaceY = level.getSeaLevel();
        final int maxSurfaceY = minSurfaceY + MAX_ELEVATION_ABOVE_SEA;

        for (int dx = -maxRadius; dx <= maxRadius; dx += SCAN_STEP) {
            for (int dz = -maxRadius; dz <= maxRadius; dz += SCAN_STEP) {
                if (dx * dx + dz * dz < minSq) {
                    continue;
                }
                final int x = origin.getX() + dx;
                final int z = origin.getZ() + dz;
                final int y = surfaceY(level, x, z);
                if (y < minSurfaceY || y > maxSurfaceY) {
                    continue;
                }
                final BlockPos viewerGround = new BlockPos(x, y - 1, z);
                if (!level.getBlockState(viewerGround).is(Blocks.GRASS_BLOCK)
                        || !isHeadClear(level, new BlockPos(x, y, z))
                        || !isFlatFootprint(level, x, y, z)) {
                    continue;
                }
                for (float yaw : CANDIDATE_YAWS) {
                    final ScenicSpot candidate =
                            evaluateSpot(
                                    level, x, y, z, yaw, friendDistance, minSurfaceY, maxSurfaceY);
                    if (candidate != null && candidate.score() > bestScore) {
                        bestScore = candidate.score();
                        best = candidate;
                    }
                }
            }
        }
        if (best == null) {
            throw new AssertionError("Could not find a scenic Overworld spot near " + origin);
        }
        return best;
    }

    private static ScenicSpot evaluateSpot(
            final ServerLevel level,
            final int x,
            final int y,
            final int z,
            final float yaw,
            final double friendDistance,
            final int minSurfaceY,
            final int maxSurfaceY) {
        final double rad = Math.toRadians(yaw);
        final double dirX = -Math.sin(rad);
        final double dirZ = Math.cos(rad);

        if (!hasCameraClearance(level, x + HALF_BLOCK, y, z + HALF_BLOCK, dirX, dirZ)) {
            return null;
        }

        final int friendX = (int) Math.floor(x + HALF_BLOCK + dirX * friendDistance);
        final int friendZ = (int) Math.floor(z + HALF_BLOCK + dirZ * friendDistance);
        final int friendY = surfaceY(level, friendX, friendZ);
        if (friendY < minSurfaceY
                || friendY > maxSurfaceY
                || friendY > y
                || y - friendY > MAX_ELEVATION_DELTA) {
            return null;
        }
        final BlockPos friendGround = new BlockPos(friendX, friendY - 1, friendZ);
        if (!level.getBlockState(friendGround).is(Blocks.GRASS_BLOCK)
                || !isHeadClear(level, new BlockPos(friendX, friendY, friendZ))
                || !isFlatFootprint(level, friendX, friendY, friendZ)) {
            return null;
        }
        if (!hasClearSightline(
                level, x + HALF_BLOCK, y, z + HALF_BLOCK, dirX, dirZ, friendDistance, friendY)) {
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
        int score = scenicScore(level, x, y, z, -Math.sin(cameraRad), Math.cos(cameraRad));
        final var biome = level.getBiome(new BlockPos(x, y, z));
        if (biome.is(Biomes.PLAINS)
                || biome.is(Biomes.MEADOW)
                || biome.is(Biomes.SUNFLOWER_PLAINS)) {
            score += PLAINS_BIOME_BONUS;
        }
        return new ScenicSpot(viewerPos, friendPos, exactViewerYaw, exactFriendYaw, score);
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
            final double startX,
            final int startY,
            final double startZ,
            final double dirX,
            final double dirZ,
            final double distance,
            final int friendY) {
        final int steps = (int) Math.ceil(distance);
        final int maxGroundY = Math.max(startY, friendY);
        for (int step = 1; step < steps; step++) {
            final int cx = (int) Math.floor(startX + dirX * step);
            final int cz = (int) Math.floor(startZ + dirZ * step);
            if (surfaceY(level, cx, cz) > maxGroundY) {
                return false;
            }
            for (int dy = 1; dy <= SIGHTLINE_CLEARANCE_HEIGHT; dy++) {
                final BlockState state = level.getBlockState(new BlockPos(cx, startY + dy, cz));
                if (!isPassable(state)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static int scenicScore(
            final ServerLevel level,
            final int x,
            final int y,
            final int z,
            final double dirX,
            final double dirZ) {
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
        int treesSeen = 0;
        int hillsSeen = 0;
        for (int dist = SCENIC_MIN_DISTANCE; dist <= SCENIC_MAX_DISTANCE; dist += SCENIC_STEP) {
            for (int side = -SCENIC_LATERAL_HALF_SPAN;
                    side <= SCENIC_LATERAL_HALF_SPAN;
                    side += SCENIC_STEP) {
                final int sx = (int) Math.floor(x + dirX * dist + perpX * side);
                final int sz = (int) Math.floor(z + dirZ * dist + perpZ * side);
                final int topMotion = heightAt(level, Heightmap.Types.MOTION_BLOCKING, sx, sz);
                final int topNoLeaves = surfaceY(level, sx, sz);
                if (topMotion > topNoLeaves) {
                    final BlockState canopy =
                            level.getBlockState(new BlockPos(sx, topMotion - 1, sz));
                    if (canopy.is(BlockTags.LEAVES)) {
                        treesSeen++;
                    }
                } else {
                    score += OPEN_SKY_WEIGHT;
                }
                if (topNoLeaves >= y + SCENIC_HILL_MIN_DELTA
                        && topNoLeaves <= y + SCENIC_HILL_MAX_DELTA) {
                    hillsSeen++;
                }
                if (level.getBlockState(new BlockPos(sx, topNoLeaves - 1, sz))
                        .is(Blocks.GRASS_BLOCK)) {
                    score++;
                }
            }
        }
        score += Math.min(treesSeen, SCENIC_TREE_CAP) * SCENIC_TREE_WEIGHT;
        score += Math.min(hillsSeen, SCENIC_HILL_CAP) * SCENIC_HILL_WEIGHT;
        return score;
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

    private static void buildNaturalMagmaPatch(final ServerLevel level, final BlockPos center) {
        for (int dx = -MAGMA_PATCH_RADIUS; dx <= MAGMA_PATCH_RADIUS; dx++) {
            for (int dz = -MAGMA_PATCH_RADIUS; dz <= MAGMA_PATCH_RADIUS; dz++) {
                if (Math.abs(dx) == MAGMA_PATCH_RADIUS && Math.abs(dz) == MAGMA_PATCH_RADIUS) {
                    continue;
                }
                final int bx = center.getX() + dx;
                final int bz = center.getZ() + dz;
                final int by = surfaceY(level, bx, bz) - 1;
                final BlockPos pos = new BlockPos(bx, by, bz);
                final boolean core =
                        Math.abs(dx) <= MAGMA_CORE_RADIUS && Math.abs(dz) <= MAGMA_CORE_RADIUS;
                final BlockState replacement =
                        core
                                ? Blocks.MAGMA_BLOCK.defaultBlockState()
                                : Blocks.COBBLESTONE.defaultBlockState();
                level.setBlock(pos, replacement, BLOCK_UPDATE_FLAGS);
                level.setBlock(pos.above(), Blocks.AIR.defaultBlockState(), BLOCK_UPDATE_FLAGS);
            }
        }
    }

    private static float yawTowards(final Vec3 from, final Vec3 to) {
        final double eyeHeight = EntityTypes.PLAYER.getDimensions().eyeHeight();
        final Vec3 delta = to.subtract(from.add(0.0D, eyeHeight, 0.0D));
        return (float) Math.toDegrees(Math.atan2(delta.z, delta.x)) - QUARTER_TURN_DEGREES;
    }

    private static double[] findRunCommand(final Minecraft client, final String command) {
        final Window window = client.getWindow();
        final ChatComponent chat = client.gui.hud.getChat();
        final int guiWidth = window.getGuiScaledWidth();
        final int guiHeight = window.getGuiScaledHeight();
        long sumX = 0;
        long sumY = 0;
        int hits = 0;
        for (int y = guiHeight / 2; y < guiHeight; y++) {
            for (int x = 0; x < guiWidth; x++) {
                final ActiveTextCollector.ClickableStyleFinder finder =
                        new ActiveTextCollector.ClickableStyleFinder(client.font, x, y);
                chat.captureClickableText(
                        finder,
                        guiHeight,
                        client.gui.hud.getGuiTicks(),
                        ChatComponent.DisplayMode.FOREGROUND);
                final Style style = finder.result();
                if (style != null
                        && style.getClickEvent() instanceof ClickEvent.RunCommand(String run)
                        && run.equals(command)) {
                    sumX += x;
                    sumY += y;
                    hits++;
                }
            }
        }
        if (hits == 0) {
            throw new AssertionError("No chat text runs " + command);
        }
        final double scaleX = (double) window.getScreenWidth() / guiWidth;
        final double scaleY = (double) window.getScreenHeight() / guiHeight;
        return new double[] {
            (sumX / (double) hits + HALF_BLOCK) * scaleX,
            (sumY / (double) hits + HALF_BLOCK) * scaleY
        };
    }

    private static ServerPlayer friend(final MinecraftServer server) {
        return player(server, FRIEND_NAME);
    }

    private static ServerPlayer player(final MinecraftServer server, final String name) {
        final ServerPlayer player = server.getPlayerList().getPlayerByName(name);
        if (player == null) {
            throw new AssertionError("Expected " + name + " to remain connected.");
        }
        return player;
    }

    private record ScenicSpot(
            Vec3 viewerPos, Vec3 friendPos, float viewerYaw, float friendYaw, int score) {}
}

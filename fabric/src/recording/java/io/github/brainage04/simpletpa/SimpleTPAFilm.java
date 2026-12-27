package io.github.brainage04.simpletpa;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.brainage04.brainagelib.gametest.ChatFit;
import io.github.brainage04.brainagelib.gametest.GameTestPlayer;
import io.github.brainage04.minecraftmodconventions.ClientGameTestCommands;
import io.github.brainage04.minecraftmodconventions.ClientGameTestPlayerActions;
import io.github.brainage04.minecraftmodconventions.ClientGameTestRecorder;
import io.github.brainage04.minecraftmodconventions.ClientGameTestServers;
import io.github.brainage04.minecraftmodconventions.ClientGameTestStages;
import io.github.brainage04.minecraftmodconventions.ClientGameTestWaits;
import io.github.brainage04.simpletpa.command.TPRequestCommand;
import io.github.brainage04.simpletpa.config.SimpleTPAConfigManager;
import io.github.brainage04.simpletpa.data.InstantTpaWhitelist;
import io.github.brainage04.simpletpa.data.SafetyPreference;
import java.util.List;
import java.util.Properties;
import java.util.function.BiConsumer;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.SharedConstants;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.happyghast.HappyGhast;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.entity.vehicle.boat.Boat;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.Vec3;

/**
 * The showcase film: one real client and a second, joined player ({@value #FRIEND_NAME}) on a
 * dedicated server, in third person. A teleport puts the two players at one position and rotation,
 * and the film moves neither of them until the next scene. A request that waits or is denied comes
 * right before the same request going through.
 */
@SuppressWarnings("UnstableApiUsage") // Fabric's client GameTest API is experimental
public final class SimpleTPAFilm {
    private static final String FRIEND_NAME = "tpaFriend";
    private static final String REQUEST = "tpa " + FRIEND_NAME;

    private static final int STAGE_Y = 64;
    private static final int DROP = 6;

    private static final float EAST = -90.0F;
    private static final float WEST = 90.0F;
    private static final float ACROSS_BOAT_YAW = 37.0F;

    /** The camera stands behind the player, who looks past the target so as not to hide it. */
    private static final float ASIDE_YAW = 22.0F;

    /** A target over a drop looks down, which puts the camera above the player who arrives. */
    private static final float DROP_PITCH = 25.0F;

    private static final Vec3 PLAYER_POSITION = new Vec3(9.5D, STAGE_Y, 0.5D);
    private static final Vec3 FRIEND_POSITION = new Vec3(14.5D, STAGE_Y, 0.5D);

    /** Far enough from the chunk's edges for its outer seats to be in the same chunk. */
    private static final Vec3 GHAST_POSITION = new Vec3(12.5D, STAGE_Y + 6, 4.5D);

    private static final Vec3 SHORT_DROP_POSITION = new Vec3(14.5D, STAGE_Y + 2, 0.5D);
    private static final Vec3 MAGMA_POSITION = new Vec3(14.5D, STAGE_Y, 4.5D);

    /** The lanes of the drop scenes: one ends on the stage floor, the other in a pool. */
    private static final double FLOOR_LANE_Z = 0.5D;

    private static final double POOL_LANE_Z = 11.5D;
    private static final double POOL_X = 11.5D;

    /** On the pool's near side, for the scenes that look over it. */
    private static final Vec3 POOL_SIDE = new Vec3(6.5D, STAGE_Y, POOL_LANE_Z);

    /**
     * Where a boat floats, at the far side of the pool, with ground to arrive on beside it. A boat
     * that a player steers is moved by their client only, and the friend has none.
     */
    private static final Vec3 BOAT_POSITION = new Vec3(14.1D, STAGE_Y - 0.55D, POOL_LANE_Z);

    /** Under the stage floor, where no camera sees it. */
    private static final Vec3 GHAST_PARKED = new Vec3(-8.0D, 20.0D, 0.5D);

    private static final int POOL_RADIUS = 3;

    // The vignette starts fully dark on joining and fades by 1% a tick (Hud.java:1057).
    private static final int VIGNETTE_FADE_TICKS = 300;
    private static final int LOAD_TIMEOUT_TICKS = 2400;
    private static final int RENDER_IDLE_TICKS = 5;

    /** The TPS on screen covers the last second, and setting up a scene can take one long tick. */
    private static final int SCENE_SETTLE_TICKS = SharedConstants.TICKS_PER_SECOND;

    private static final int COMMAND_VISIBLE_TICKS = 8;
    private static final int STEP_GAP_TICKS = 8;
    private static final int POINTER_REST_TICKS = 4;

    /** The server's answer or a teleport reaches the client within these ticks. */
    private static final int RESULT_TICKS = 3;

    private static final int LOOK_ACROSS_TICKS = 12;
    private static final int FALL_TICKS = 12;
    private static final int STAY_ON_GHAST_TICKS = 25;
    private static final int SHORT_FALL_TICKS = 6;
    private static final int SLOW_FALL_TICKS = 38;
    private static final int DRINK_TIMEOUT_TICKS = 100;
    private static final double TOGETHER_TOLERANCE = 0.01D;

    private final ClientGameTestContext context;
    private final TestDedicatedServerContext server;
    private final String playerName;

    private SimpleTPAFilm(
            final ClientGameTestContext context,
            final TestDedicatedServerContext server,
            final String playerName) {
        this.context = context;
        this.server = server;
        this.playerName = playerName;
    }

    /**
     * {@code afterClickedAccept} runs on the server once the client has clicked [ACCEPT] in chat,
     * with the friend and the client's player.
     */
    public static void run(
            final ClientGameTestContext context,
            final BiConsumer<ServerPlayer, ServerPlayer> afterClickedAccept) {
        final String playerName = context.computeOnClient(client -> client.getUser().getName());
        final Properties serverProperties = ClientGameTestServers.flatServerProperties();
        // The friend joins first and takes a slot, so the client needs a second one.
        serverProperties.setProperty("max-players", "2");
        final GameTestPlayer[] friend = new GameTestPlayer[1];
        ClientGameTestServers.withDedicatedServer(
                context,
                serverProperties,
                "SimpleTPA recording GameTest",
                server -> friend[0] = prepareWorld(server, playerName),
                server -> {
                    try {
                        final List<String> help =
                                server.computeOnServer(
                                        minecraftServer ->
                                                ChatFit.answer(minecraftServer, "simpletpa help"));
                        context.runOnClient(_ -> ChatFit.check(help));
                        new SimpleTPAFilm(context, server, playerName).film(afterClickedAccept);
                    } finally {
                        server.runOnServer(minecraftServer -> friend[0].close());
                    }
                });
    }

    private void film(final BiConsumer<ServerPlayer, ServerPlayer> afterClickedAccept) {
        ClientGameTestStages.allowSettingForTake(
                this.context, "cameraType", "Every scene shows both players, in third person");
        this.context.runOnClient(
                client -> client.options.setCameraType(CameraType.THIRD_PERSON_BACK));
        this.onPlayers(
                (player, friend) -> {
                    InstantTpaWhitelist.clear(player);
                    InstantTpaWhitelist.clear(friend);
                    SafetyPreference.setRefusesDangerousDrop(player, true);
                    SimpleTPAConfigManager.setAutoAccept(true);
                    // Nothing ticks the friend's connection, so its chat limit never recovers and
                    // would disconnect it (ServerGamePacketListenerImpl.detectRateSpam). Operators
                    // have no limit.
                    for (ServerPlayer operator : List.of(player, friend)) {
                        player.level()
                                .getServer()
                                .getPlayerList()
                                .op(
                                        new NameAndId(
                                                operator.getUUID(), operator.getScoreboardName()));
                    }
                });
        this.context.waitTicks(VIGNETTE_FADE_TICKS);
        // The client draws a section when it first comes into view, which no scene may wait for.
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            this.context.runOnClient(client -> client.player.setYRot(direction.toYRot()));
            ClientGameTestWaits.waitForWholeView(
                    this.context, RENDER_IDLE_TICKS, LOAD_TIMEOUT_TICKS);
        }

        this.filmRequests(afterClickedAccept);
        this.filmAutoAccept();
        this.filmDrops();
        this.filmLandingSpots();
        this.context.runOnClient(client -> client.options.setCameraType(CameraType.FIRST_PERSON));
    }

    private void filmRequests(final BiConsumer<ServerPlayer, ServerPlayer> afterClickedAccept) {
        this.scene(
                "deny",
                "Request denied",
                FRIEND_NAME + " denies, so you stay where you are",
                (player, friend) -> {},
                () -> {
                    this.type(REQUEST);
                    this.rest(STEP_GAP_TICKS);
                    this.friendRuns("tpdeny");
                    this.assertStayed("denied your TP request");
                });
        this.scene(
                "accept",
                "Request accepted",
                FRIEND_NAME + " accepts and you teleport to them",
                (player, friend) -> {},
                () -> {
                    this.type(REQUEST);
                    this.rest(STEP_GAP_TICKS);
                    this.friendRuns("tpaccept");
                    this.assertTogether();
                });
        this.scene(
                "clickdeny",
                "Deny in chat",
                FRIEND_NAME + " asks to teleport to you and you click [DENY]",
                (player, friend) -> {},
                () -> {
                    this.friendRuns("tpa " + this.playerName);
                    this.click("tpdeny");
                    this.assertStayed("You denied");
                });
        this.scene(
                "clickaccept",
                "Accept in chat",
                FRIEND_NAME + " asks to teleport to you and you click [ACCEPT]",
                (player, friend) -> {},
                () -> {
                    this.friendRuns("tpa " + this.playerName);
                    this.click("tpaccept");
                    this.onPlayers((player, friend) -> afterClickedAccept.accept(friend, player));
                });
    }

    private void filmAutoAccept() {
        this.scene(
                "waiting",
                "Request waits",
                FRIEND_NAME + " is not on your list, so their request waits for you",
                (player, friend) -> {},
                () -> {
                    this.friendRuns("tpa " + this.playerName);
                    this.assertStayed("has sent you a TP request");
                });
        this.scene(
                "autoaccept",
                "Auto-accept",
                "You list " + FRIEND_NAME + ", so their request goes through",
                (player, friend) -> {},
                () -> {
                    this.type("tpautoaccept add " + FRIEND_NAME);
                    this.rest(STEP_GAP_TICKS);
                    this.friendRuns("tpa " + this.playerName);
                    this.assertTogether();
                });
        this.scene(
                "acceptall",
                "Accept everyone",
                "Repeat /tpautoaccept * to confirm it",
                (player, friend) -> {},
                () -> {
                    this.type("tpautoaccept remove " + FRIEND_NAME);
                    this.type("tpautoaccept *");
                    this.type("tpautoaccept *");
                    this.rest(STEP_GAP_TICKS);
                    this.friendRuns("tpa " + this.playerName);
                    this.assertTogether();
                });
        this.scene(
                "serveroff",
                "Auto Accept Off for the server",
                "You accept everyone, but the request waits",
                (player, friend) -> {},
                () -> {
                    this.type("simpletpa config auto_accept disable");
                    this.rest(STEP_GAP_TICKS);
                    this.friendRuns("tpa " + this.playerName);
                    this.assertStayed("has sent you a TP request");
                });
        this.scene(
                "serveron",
                "Auto Accept On for the server",
                "Now the same request goes through at once",
                (player, friend) -> {},
                () -> {
                    this.type("simpletpa config auto_accept enable");
                    this.rest(STEP_GAP_TICKS);
                    this.friendRuns("tpa " + this.playerName);
                    this.assertTogether();
                });
    }

    /** The friend lists the player first, so from then on only the landing spot decides. */
    private void filmDrops() {
        this.scene(
                "longdrop",
                "Long drop",
                FRIEND_NAME + " is high in the air, so your request waits",
                (player, friend) -> placeOverDrop(player, friend, FLOOR_LANE_Z),
                () -> {
                    ClientGameTestStages.allowNewStart(
                            this.context, "Show the full drop below the target.");
                    this.friendRuns("tpautoaccept add " + this.playerName);
                    this.rest(STEP_GAP_TICKS);
                    this.type(REQUEST);
                    this.assertStayed("above a long drop");
                     this.context.takeScreenshot(net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions.of("drop").disableCounterPrefix().withDestinationDir(java.nio.file.Path.of(System.getenv("SHOT_DIR"))));
                });
        this.scene(
                "safetyoff",
                "Drop check off",
                "With /tpasafety off you arrive and fall",
                (player, friend) -> placeOverDrop(player, friend, FLOOR_LANE_Z),
                () -> {
                     this.type("tpasafety off");
                     this.delayReply = true;
                     try {
                         this.type(REQUEST);
                     } catch (AssertionError error) {
                         System.err.println("Late reply: " + error);
                     }
                    this.context.waitTicks(FALL_TICKS);
                    this.assertHurt(true);
                });
        this.scene(
                "water",
                "Drop into water",
                "With the check on, water below is safe",
                (player, friend) -> placeOverDrop(player, friend, POOL_LANE_Z),
                () -> {
                    ClientGameTestStages.allowNewStart(
                            this.context, "Show the pool below the target instead of the floor.");
                    this.type("tpasafety on");
                    this.type(REQUEST);
                    this.context.waitTicks(FALL_TICKS);
                    this.assertHurt(false);
                });
        this.scene(
                "slowfalling",
                "Slow Falling",
                "Drink the potion and you float down unhurt",
                (player, friend) -> {
                    placeOverDrop(player, friend, FLOOR_LANE_Z);
                    player.getInventory()
                            .setItem(
                                    player.getInventory().getSelectedSlot(),
                                    PotionContents.createItemStack(
                                            Items.POTION, Potions.SLOW_FALLING));
                },
                () -> {
                    ClientGameTestStages.allowNewStart(
                            this.context,
                            "Return to solid ground so the potion prevents the damage.");
                    this.drink();
                    this.type(REQUEST);
                    this.context.waitTicks(SLOW_FALL_TICKS);
                    this.assertHurt(false);
                });
        this.scene(
                "shortdrop",
                "Short drop",
                "A drop too short to hurt does not stop you",
                (player, friend) -> {
                    friend.setNoGravity(true);
                    SimpleTPAFakePlayerScenario.place(friend, SHORT_DROP_POSITION, WEST, 20.0F);
                    look(player, PLAYER_POSITION, SHORT_DROP_POSITION);
                },
                () -> {
                    ClientGameTestStages.allowNewStart(
                            this.context, "Frame the lower landing spot and the ground together.");
                    this.type(REQUEST);
                    this.context.waitTicks(SHORT_FALL_TICKS);
                    this.assertHurt(false);
                });
    }

    private void filmLandingSpots() {
        this.scene(
                "flyingtarget",
                "Flying target",
                FRIEND_NAME + " is flying, so your request waits",
                (player, friend) -> {
                    friend.getAbilities().flying = true;
                    friend.onUpdateAbilities();
                    placeInAir(player, friend, FLOOR_LANE_Z);
                },
                () -> {
                    ClientGameTestStages.allowNewStart(
                            this.context, "Look up to show the flying player above the floor.");
                    this.type(REQUEST);
                    this.assertStayed("is flying");
                });
        this.scene(
                "boatseat",
                "Boat with a free seat",
                "You get the seat behind " + FRIEND_NAME,
                (player, friend) -> placeInBoat(player, friend, 0),
                () -> {
                    ClientGameTestStages.allowNewStart(
                            this.context, "Show the seats from the bank of the pool.");
                    ClientGameTestStages.allowTurn(
                            this.context, "Turn sideways so both riders are visible.");
                    ClientGameTestStages.allowClosingTurn(
                            this.context,
                            "both players in the boat",
                            "From straight behind, the player hides the friend in front");
                    this.type(REQUEST);
                    this.assertRiding(true);
                    ClientGameTestPlayerActions.turnTowards(
                            this.context, BOAT_POSITION.add(-3.0D, 0.0D, 4.0D), LOOK_ACROSS_TICKS);
                });
        this.scene(
                "boatfull",
                "Full boat",
                "Both seats are taken, so you arrive beside the boat",
                (player, friend) -> placeInBoat(player, friend, 1),
                () -> {
                    this.type(REQUEST);
                    this.assertRiding(false);
                    this.assertFeetAt(STAGE_Y);
                });
        this.scene(
                "ghastseat",
                "Happy ghast with a free seat",
                "You get a seat on the happy ghast " + FRIEND_NAME + " rides",
                (player, friend) -> placeOnGhast(player, friend, 0),
                () -> {
                    ClientGameTestStages.allowNewStart(
                            this.context, "Frame the ghast and its riders above the ground.");
                    this.type(REQUEST);
                    this.assertRiding(true);
                });
        this.scene(
                "ghastfull",
                "Full happy ghast",
                "Every seat is taken, so you arrive on top",
                (player, friend) -> placeOnGhast(player, friend, 3),
                () -> {
                    this.type(REQUEST);
                    this.assertRiding(false);
                    this.assertFeetAt(this.ghastTop());
                });
        this.context.waitTicks(STAY_ON_GHAST_TICKS);
        this.assertFeetAt(this.ghastTop());
        this.scene(
                "lava",
                "Lava below",
                FRIEND_NAME + " is above a lava lake, so your request waits",
                (player, friend) -> placeOverPool(player, friend, Blocks.LAVA),
                () -> {
                    ClientGameTestStages.allowNewStart(
                            this.context, "Look down into the pool to show the lava.");
                    this.type(REQUEST);
                    this.assertStayed("somewhere unsafe");
                });
        this.scene(
                "powdersnow",
                "Powder snow below",
                "You would sink in, so your request waits",
                (player, friend) -> placeOverPool(player, friend, Blocks.POWDER_SNOW),
                () -> {
                    this.type(REQUEST);
                    this.assertStayed("somewhere unsafe");
                });
        this.scene(
                "magma",
                "Dangerous block",
                FRIEND_NAME + " stands on magma, so a survival request waits",
                SimpleTPAFilm::placeOnMagma,
                () -> {
                    ClientGameTestStages.allowNewStart(
                            this.context, "Show the magma block under the player on land.");
                    this.type(REQUEST);
                    this.assertStayed("somewhere unsafe");
                });
        this.scene(
                "creative",
                "Creative mode",
                "In creative mode the same request goes through",
                SimpleTPAFilm::placeOnMagma,
                () -> {
                    this.type("gamemode creative");
                    this.type(REQUEST);
                    this.assertTogether();
                });
    }

    /** One scene: puts everything in place off camera, then films {@code play} as one stage. */
    private void scene(
            final String name,
            final String title,
            final String subtitle,
            final BiConsumer<ServerPlayer, ServerPlayer> setup,
            final Runnable play) {
        this.onPlayers(
                (player, friend) -> {
                    reset(player, friend);
                    setup.accept(player, friend);
                });
        this.context.waitTicks(SCENE_SETTLE_TICKS);
        ClientGameTestWaits.waitForWholeView(this.context, RENDER_IDLE_TICKS, LOAD_TIMEOUT_TICKS);
        ClientGameTestCommands.clearChat(this.context);
        // The hint on how to dismount outlasts the scene with the ride (Hud.java:1226).
        this.context.runOnClient(
                client -> client.gui.hud.setOverlayMessage(Component.empty(), false));

        final String id = "simpletpa." + name;
        ClientGameTestStages.markStage(id);
        ClientGameTestRecorder.showStep(this.context, id, title, subtitle);
        play.run();
        ClientGameTestStages.endStage(this.context, id);
    }

    private void rest(final int ticks) {
        ClientGameTestStages.hold(this.context, ticks);
    }

     private boolean delayReply;
     private int remaining;
    private void type(final String command) {
        final int before = ClientGameTestCommands.chatLines(this.context).size();
         if (this.delayReply) {
             this.delayReply = false;
             this.context.runOnClient(client -> {
                 final io.netty.channel.Channel channel = ((io.github.brainage04.simpletpa.mixin.DelayAccessor) client.getConnection().getConnection()).getChannel();
                 channel.config().setAutoRead(false);
                 this.remaining = 0;
                 net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(mc -> {
                     if (this.remaining > 0 && --this.remaining == 0) {
                         channel.config().setAutoRead(true);
                     }
                 });
             });
         }
        ClientGameTestStages.hold(() -> ClientGameTestCommands.typeCommand(this.context, command));
         if (command.equals(REQUEST)) {
             this.context.runOnClient(client -> this.remaining = 7);
         }
         this.context.waitTicks(RESULT_TICKS);
         final List<String> lines = ClientGameTestCommands.chatLines(this.context);
        // The chat keeps its newest message first (ChatComponent.java:305).
        final List<String> answers = lines.subList(0, lines.size() - before);
        check(
                !answers.isEmpty()
                        && answers.stream().noneMatch(answer -> answer.contains("could not be")),
                "/" + command + " must succeed, but answered " + answers);
    }

    private void drink() {
        this.context.getInput().holdKey(options -> options.keyUse);
        try {
            // Seen from behind, a player who drinks stands still.
            ClientGameTestStages.hold(
                    () ->
                            this.context.waitFor(
                                    client -> client.player.hasEffect(MobEffects.SLOW_FALLING),
                                    DRINK_TIMEOUT_TICKS));
        } finally {
            this.context.getInput().releaseKey(options -> options.keyUse);
        }
    }

    private void friendRuns(final String command) {
        this.onPlayers(
                (player, friend) -> SimpleTPAFakePlayerScenario.announceCommand(friend, command));
        this.rest(COMMAND_VISIBLE_TICKS);
        this.onPlayers(
                (player, friend) -> SimpleTPAFakePlayerScenario.executeCommand(friend, command));
        this.context.waitTicks(RESULT_TICKS);
    }

    /** Opens the chat and clicks the button that runs {@code command} for the friend. */
    private void click(final String command) {
        final String button =
                command
                        + " "
                        + this.server.computeOnServer(
                                minecraftServer -> player(minecraftServer, FRIEND_NAME).getUUID());
        this.rest(STEP_GAP_TICKS);
        this.context.getInput().pressKey(options -> options.keyChat);
        this.context.waitForScreen(ChatScreen.class);
        ClientGameTestCommands.clickChatCommand(this.context, button, POINTER_REST_TICKS);
        this.rest(RESULT_TICKS);
        // The clicked command opens the chat again (ClientPacketListener.java:2686-2690).
        if (this.context.computeOnClient(client -> client.gui.screen() instanceof ChatScreen)) {
            this.context.getInput().pressKey(InputConstants.KEY_ESCAPE);
        }
    }

    private void onPlayers(final BiConsumer<ServerPlayer, ServerPlayer> action) {
        this.server.runOnServer(
                minecraftServer ->
                        action.accept(
                                player(minecraftServer, this.playerName),
                                player(minecraftServer, FRIEND_NAME)));
    }

    private void assertStayed(final String answer) {
        final List<String> lines = ClientGameTestCommands.chatLines(this.context);
        check(
                lines.stream().anyMatch(line -> line.contains(answer)),
                "Expected the answer '" + answer + "', got " + lines);
        this.onPlayers(
                (player, friend) ->
                        check(
                                player.position().distanceTo(friend.position()) > 1.0D,
                                "A request that waits must teleport nobody"));
    }

    /** The teleport puts both players at one position, facing one way, and nothing moves them. */
    private void assertTogether() {
        this.onPlayers(
                (player, friend) ->
                        check(
                                player.position().distanceTo(friend.position())
                                                <= TOGETHER_TOLERANCE
                                        && Math.abs(
                                                        Mth.wrapDegrees(
                                                                player.getYRot()
                                                                        - friend.getYRot()))
                                                <= TOGETHER_TOLERANCE,
                                "The players must stand together: "
                                        + player.position()
                                        + " and "
                                        + friend.position()));
    }

    private void assertHurt(final boolean hurt) {
        this.onPlayers(
                (player, friend) -> {
                    check(
                            player.getX() > PLAYER_POSITION.x + 1.0D,
                            "The player must have teleported, is at " + player.position());
                    check(
                            player.getHealth() < player.getMaxHealth() == hurt,
                            "Expected the fall to hurt: "
                                    + hurt
                                    + ", health "
                                    + player.getHealth());
                });
    }

    /** Whether the player shares the friend's vehicle, on the player's own screen too. */
    private void assertRiding(final boolean riding) {
        final int vehicle =
                this.server.computeOnServer(
                        minecraftServer ->
                                player(minecraftServer, FRIEND_NAME).getVehicle().getId());
        final boolean seated =
                this.context.computeOnClient(
                        client ->
                                client.player.getVehicle() != null
                                        && client.player.getVehicle().getId() == vehicle);
        check(seated == riding, "Expected a seat for the player: " + riding);
        this.onPlayers(
                (player, friend) ->
                        check(
                                player.distanceTo(friend) < 4.0F,
                                "The player must be with the friend, is at " + player.position()));
    }

    private double ghastTop() {
        return this.server.computeOnServer(
                minecraftServer ->
                        filmGhast(player(minecraftServer, FRIEND_NAME)).getBoundingBox().maxY);
    }

    /** Where the client keeps the player, because it decides the player's own fall. */
    private void assertFeetAt(final double height) {
        this.context.runOnClient(
                client -> {
                    check(
                            Math.abs(client.player.getY() - height) <= 0.25D,
                            "The player did not stay at "
                                    + height
                                    + ", but at "
                                    + client.player.getY());
                    check(
                            client.player.fallDistance <= 0.25D,
                            "The player is falling, by " + client.player.fallDistance);
                });
    }

    /** Puts the players and the place back. The settings stay as the commands left them. */
    private static void reset(final ServerPlayer player, final ServerPlayer friend) {
        TPRequestCommand.TP_REQUESTS.clear();
        player.stopRiding();
        friend.stopRiding();
        for (Entity prop :
                friend.level()
                        .getEntities(
                                friend,
                                friend.getBoundingBox().inflate(64.0D),
                                entity ->
                                        entity instanceof AbstractBoat
                                                || entity instanceof Villager)) {
            prop.discard();
        }
        friend.setNoGravity(false);
        friend.getAbilities().flying = false;
        friend.onUpdateAbilities();
        filmGhast(friend).setPos(GHAST_PARKED);
        setFloor(player.level(), MAGMA_POSITION, Blocks.POLISHED_DEEPSLATE);
        fillPool(player.level(), Blocks.WATER);
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().clearContent();
        player.removeAllEffects();
        player.setHealth(player.getMaxHealth());
        player.resetFallDistance();
        look(player, PLAYER_POSITION, FRIEND_POSITION);
        SimpleTPAFakePlayerScenario.place(friend, FRIEND_POSITION, WEST, 0.0F);
    }

    /** The target hovers over the drop, and the player stands far enough back to see all of it. */
    private static void placeOverDrop(
            final ServerPlayer player, final ServerPlayer friend, final double lane) {
        friend.setNoGravity(true);
        placeInAir(player, friend, lane);
    }

    private static void placeInAir(
            final ServerPlayer player, final ServerPlayer friend, final double lane) {
        SimpleTPAFakePlayerScenario.place(
                friend, new Vec3(laneX(lane), STAGE_Y + DROP, lane), WEST, DROP_PITCH);
        lookIntoAir(player, lane);
    }

    /** Looks between the floor and a target in the air, so both are in the picture. */
    private static void lookIntoAir(final ServerPlayer player, final double lane) {
        look(player, new Vec3(0.5D, STAGE_Y, lane), new Vec3(laneX(lane), STAGE_Y + 3.8D, lane));
    }

    private static double laneX(final double lane) {
        return lane == POOL_LANE_Z ? POOL_X : FRIEND_POSITION.x;
    }

    private static void placeInBoat(
            final ServerPlayer player, final ServerPlayer friend, final int others) {
        final Boat boat = EntityTypes.OAK_BOAT.create(friend.level(), EntitySpawnReason.COMMAND);
        boat.snapTo(BOAT_POSITION, WEST, 0.0F);
        friend.level().addFreshEntity(boat);
        board(friend, boat, others);
        // The player arrives looking the friend's way, so neither hides the other.
        friend.setYRot(ACROSS_BOAT_YAW);
        friend.setYHeadRot(ACROSS_BOAT_YAW);
        look(player, POOL_SIDE, BOAT_POSITION);
    }

    private static void placeOnGhast(
            final ServerPlayer player, final ServerPlayer friend, final int others) {
        final HappyGhast ghast = filmGhast(friend);
        ghast.setPos(GHAST_POSITION);
        ghast.setYRot(WEST);
        ghast.setYHeadRot(WEST);
        board(friend, ghast, others);
        friend.setXRot(30.0F);
        look(
                player,
                new Vec3(0.5D, STAGE_Y, GHAST_POSITION.z),
                GHAST_POSITION.subtract(0.0D, 2.2D, 0.0D));
    }

    /** Seats the friend first, then as many villagers as {@code others}. */
    private static void board(final ServerPlayer friend, final Entity vehicle, final int others) {
        friend.startRiding(vehicle, true, false);
        friend.setYRot(WEST);
        friend.setYHeadRot(WEST);
        for (int i = 0; i < others; i++) {
            final Villager villager =
                    EntityTypes.VILLAGER.create(friend.level(), EntitySpawnReason.COMMAND);
            villager.setNoAi(true);
            villager.snapTo(vehicle.position(), WEST, 0.0F);
            friend.level().addFreshEntity(villager);
            villager.startRiding(vehicle, true, false);
        }
    }

    private static void placeOverPool(
            final ServerPlayer player, final ServerPlayer friend, final Block filling) {
        fillPool(player.level(), filling);
        friend.setNoGravity(true);
        final Vec3 above = new Vec3(POOL_X, STAGE_Y + 2, POOL_LANE_Z);
        SimpleTPAFakePlayerScenario.place(friend, above, WEST, DROP_PITCH);
        look(player, POOL_SIDE, above);
    }

    private static void placeOnMagma(final ServerPlayer player, final ServerPlayer friend) {
        setFloor(player.level(), MAGMA_POSITION, Blocks.MAGMA_BLOCK);
        SimpleTPAFakePlayerScenario.place(friend, MAGMA_POSITION, WEST, 0.0F);
        look(player, PLAYER_POSITION, MAGMA_POSITION);
    }

    /** Places {@code player} at {@code position} looking just past {@code target}. */
    private static void look(final ServerPlayer player, final Vec3 position, final Vec3 target) {
        final Vec3 towards = target.subtract(position.add(0.0D, player.getEyeHeight(), 0.0D));
        final float yaw = (float) Math.toDegrees(Math.atan2(towards.z, towards.x)) - 90.0F;
        final float pitch =
                (float) -Math.toDegrees(Math.atan2(towards.y, towards.horizontalDistance()));
        SimpleTPAFakePlayerScenario.place(player, position, yaw + ASIDE_YAW, pitch);
    }

    private static HappyGhast filmGhast(final ServerPlayer friend) {
        return friend
                .level()
                .getEntities(
                        EntityTypes.HAPPY_GHAST,
                        friend.getBoundingBox().inflate(64.0D),
                        entity -> true)
                .stream()
                .findFirst()
                .orElseThrow(() -> new AssertionError("Expected the film's happy ghast."));
    }

    private static GameTestPlayer prepareWorld(
            final TestDedicatedServerContext server, final String playerName) {
        return server.computeOnServer(
                minecraftServer -> {
                    final ServerLevel level = minecraftServer.overworld();
                    buildStage(level);
                    // film-setting: the whole film is at one time of day
                    minecraftServer
                            .getCommands()
                            .performPrefixedCommand(
                                    minecraftServer
                                            .createCommandSourceStack()
                                            .withSuppressedOutput(),
                                    "time set noon");
                    // film-setting: the whole film is at one time of day
                    minecraftServer
                            .getGameRules()
                            .set(GameRules.ADVANCE_TIME, false, minecraftServer);
                    minecraftServer
                            .getGameRules()
                            .set(GameRules.RESPAWN_RADIUS, 0, minecraftServer);
                    minecraftServer.setRespawnData(
                            LevelData.RespawnData.of(
                                    Level.OVERWORLD,
                                    BlockPos.containing(PLAYER_POSITION),
                                    EAST,
                                    0.0F));
                    spawnGhast(level);
                    final GameTestPlayer friend =
                            SimpleTPAFakePlayerScenario.join(level, FRIEND_NAME);
                    SimpleTPAFakePlayerScenario.place(friend.player(), FRIEND_POSITION, WEST, 0.0F);
                    SimpleTPAFakePlayerScenario.colorName(level, playerName, "aqua");
                    SimpleTPAFakePlayerScenario.colorName(level, FRIEND_NAME, "gold");
                    return friend;
                });
    }

    private static void buildStage(final ServerLevel level) {
        for (BlockPos position :
                BlockPos.betweenClosed(-30, STAGE_Y - 1, -24, 30, STAGE_Y + 4, 24)) {
            level.setBlockAndUpdate(
                    position,
                    (position.getY() == STAGE_Y - 1 ? Blocks.POLISHED_DEEPSLATE : Blocks.AIR)
                            .defaultBlockState());
        }
        setFloor(level, PLAYER_POSITION, Blocks.DIAMOND_BLOCK);
        setFloor(level, FRIEND_POSITION, Blocks.GOLD_BLOCK);
        fillPool(level, Blocks.WATER);
    }

    private static void fillPool(final ServerLevel level, final Block filling) {
        // Lava beside water left from the last scene would turn to stone.
        setPool(level, Blocks.POLISHED_DEEPSLATE);
        setPool(level, filling);
    }

    private static void setPool(final ServerLevel level, final Block filling) {
        for (int x = -POOL_RADIUS; x <= POOL_RADIUS; x++) {
            for (int z = -POOL_RADIUS; z <= POOL_RADIUS; z++) {
                final Vec3 pool = new Vec3(POOL_X + x, STAGE_Y, POOL_LANE_Z + z);
                setFloor(level, pool.subtract(0.0D, 1.0D, 0.0D), Blocks.POLISHED_DEEPSLATE);
                setFloor(level, pool, filling);
            }
        }
    }

    private static void setFloor(final ServerLevel level, final Vec3 position, final Block block) {
        level.setBlockAndUpdate(BlockPos.containing(position).below(), block.defaultBlockState());
    }

    private static void spawnGhast(final ServerLevel level) {
        final HappyGhast ghast = EntityTypes.HAPPY_GHAST.create(level, EntitySpawnReason.COMMAND);
        check(ghast != null, "Could not create the film's happy ghast.");
        ghast.setPos(GHAST_PARKED);
        ghast.setNoAi(true);
        ghast.setPersistenceRequired();
        ghast.setItemSlot(EquipmentSlot.BODY, new ItemStack(Items.HARNESS.pick(DyeColor.WHITE)));
        level.addFreshEntity(ghast);
    }

    private static ServerPlayer player(final MinecraftServer server, final String name) {
        final ServerPlayer player = server.getPlayerList().getPlayerByName(name);
        check(player != null, "Expected " + name + " to remain connected.");
        return player;
    }

    private static void check(final boolean condition, final String failure) {
        if (!condition) {
            throw new AssertionError(failure);
        }
    }
}

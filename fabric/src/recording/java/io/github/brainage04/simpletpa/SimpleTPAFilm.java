package io.github.brainage04.simpletpa;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import io.github.brainage04.brainagelib.gametest.GameTestPlayer;
import io.github.brainage04.minecraftmodconventions.ClientGameTestCommands;
import io.github.brainage04.minecraftmodconventions.ClientGameTestRecorder;
import io.github.brainage04.minecraftmodconventions.ClientGameTestServers;
import io.github.brainage04.minecraftmodconventions.ClientGameTestStages;
import io.github.brainage04.minecraftmodconventions.ClientGameTestWaits;
import io.github.brainage04.minecraftmodconventions.InputOverlay;
import io.github.brainage04.minecraftmodconventions.PerformanceOverlayPlacement;
import io.github.brainage04.minecraftmodconventions.StepPacing;
import io.github.brainage04.simpletpa.command.TPRequestCommand;
import io.github.brainage04.simpletpa.data.InstantTpaWhitelist;
import io.github.brainage04.simpletpa.data.SafetyPreference;
import java.util.Properties;
import java.util.function.BiConsumer;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ActiveTextCollector;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.TextAlignment;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.renderer.state.gui.GuiTextRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.server.players.NameAndId;
import net.minecraft.util.ARGB;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.happyghast.HappyGhast;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3x2f;
import org.joml.Vector2f;

/**
 * The showcase film: one real client and a second, joined player ({@value #FRIEND_NAME}) on a
 * dedicated server, filmed in the game's own third-person camera. A teleport puts the two players
 * at one position and rotation (TPRequestCommand.teleport, Landing.arrival), and the film moves
 * neither of them afterwards. The server GameTests in {@code SimpleTPAGameTests} check what it
 * shows; the client GameTest checks the [ACCEPT] click, the one step only a real client takes.
 */
@SuppressWarnings("UnstableApiUsage")
public final class SimpleTPAFilm {
    private static final String FRIEND_NAME = "tpaFriend";

    private static final Caption DENY =
            new Caption(
                    "simpletpa.deny",
                    "Request denied",
                    FRIEND_NAME + " denies, so you stay where you are");
    private static final Caption ACCEPT =
            new Caption(
                    "simpletpa.accept",
                    "Request accepted",
                    FRIEND_NAME + " accepts and you arrive at their side");
    private static final Caption CLICK_DENY =
            new Caption(
                    "simpletpa.clickdeny",
                    "Deny in chat",
                    FRIEND_NAME + " asks to teleport to you and you click [DENY]");
    private static final Caption CLICK_ACCEPT =
            new Caption(
                    "simpletpa.clickaccept",
                    "Accept in chat",
                    FRIEND_NAME + " asks to teleport to you and you click [ACCEPT]");
    private static final Caption WAITING =
            new Caption(
                    "simpletpa.waiting",
                    "Request waits",
                    FRIEND_NAME + " is not on your list, so their request waits for you");
    private static final Caption AUTO_ACCEPT =
            new Caption(
                    "simpletpa.autoaccept",
                    "Auto-accept",
                    "You add " + FRIEND_NAME + " to your list, so their request goes through");

    private static final Caption NOTHING_TO_LAND_ON =
            new Caption(
                    "simpletpa.nolanding",
                    "No landing spot",
                    "Nothing under " + FRIEND_NAME + ", so your request waits");
    private static final Caption LANDING_CHECK_OFF =
            new Caption(
                    "simpletpa.landingoff",
                    "Landing check off",
                    "With /tpasafety off you arrive above the drop and fall");
    private static final Caption FLYING_TARGET =
            new Caption(
                    "simpletpa.flyingtarget",
                    "Flying target",
                    FRIEND_NAME + " is flying, so your request waits");
    private static final Caption HAPPY_GHAST =
            new Caption(
                    "simpletpa.happyghast",
                    "Flying happy ghast",
                    "You arrive on top of the happy ghast " + FRIEND_NAME + " rides");
    private static final Caption LONG_DROP =
            new Caption(
                    "simpletpa.longdrop",
                    "Long drop",
                    FRIEND_NAME + " is above a six-block drop, so run it again to go");
    private static final Caption SHORT_DROP =
            new Caption(
                    "simpletpa.shortdrop",
                    "Short drop",
                    "A two-block drop below " + FRIEND_NAME + " does not stop you");
    private static final Caption ON_MAGMA =
            new Caption(
                    "simpletpa.magma",
                    "Dangerous block",
                    FRIEND_NAME + " stands on magma, so a survival request waits");
    private static final Caption LANDING_CHECKS_OFF =
            new Caption(
                    "simpletpa.landingchecksoff",
                    "Landing checks off",
                    "With landing_checks off, the same request goes through");
    private static final Caption CREATIVE =
            new Caption(
                    "simpletpa.creative",
                    "Creative mode",
                    "In creative mode the same request goes through");
    private static final Caption ON_POWDER_SNOW =
            new Caption(
                    "simpletpa.powdersnow",
                    "Powder snow",
                    FRIEND_NAME + " stands in powder snow, so a survival request waits");
    private static final Caption RESET_FALL_OFF =
            new Caption(
                    "simpletpa.resetfalloff",
                    "Fall kept",
                    "With reset_fall off, the fall you carry makes the drop hurt");
    private static final Caption RESET_FALL_ON =
            new Caption(
                    "simpletpa.resetfallon",
                    "Fall reset",
                    "With reset_fall on you arrive with no fall and take no damage");

    private static final int STAGE_Y = 64;
    private static final Vec3 PLAYER_POSITION = new Vec3(-2.5D, STAGE_Y, 0.5D);
    private static final Vec3 FRIEND_POSITION = new Vec3(2.5D, STAGE_Y, 0.5D);
    private static final float EAST = -90.0F;
    private static final float WEST = 90.0F;
    private static final float PLAYER_PITCH = 6.0F;

    /** Chunks around the player that must be loaded before the first stage opens. */
    private static final int WORLD_READY_RADIUS_CHUNKS = 2;

    /** Ticks the renderer must have no chunk mesh left to build before the first stage opens. */
    private static final int RENDER_IDLE_TICKS = 3;

    /** Ticks the world is given to be ready before the film fails. */
    private static final int WORLD_READY_TIMEOUT_TICKS = 200;

    /**
     * Ticks the server's answer or a teleport has to reach the client before the stage's end hold
     * counts the text on screen: the command runs in the tick it is sent and its chat line or
     * position update arrives with the next.
     */
    private static final int RESULT_ARRIVAL_TICKS = 3;

    /** Ticks the landing-check-off stage runs after the request: the fall and what follows it. */
    private static final int LANDING_OFF_FALL_TICKS = 42;

    /** Ticks the player is given to settle on the happy ghast before the film checks they stand. */
    private static final int GHAST_SETTLE_TICKS = 16;

    /** Lines in the long drop's warning, which the pacing rule counts as one block each. */
    private static final int LONG_DROP_WARNING_LINES = 3;

    /**
     * The long drop target's pitch, which the arrival hands to the player: looking up, so the
     * camera behind the player keeps the target hovering above in view as the player falls away.
     */
    private static final float LONG_DROP_PITCH = -40.0F;

    /** How far apart two players may be, in blocks or degrees, and still count as together. */
    private static final double TOGETHER_TOLERANCE = 0.01D;

    /** Ticks the typed command stays up before Enter: the pacing rule's half second. */
    private static final int COMMAND_VISIBLE_TICKS = StepPacing.STEP_BASE_HOLD;

    /** Ticks a stage's scene is given to settle before its caption, so no cut opens mid-move. */
    private static final int SCENE_SETTLE_TICKS = 8;

    /**
     * Ticks the caption is up before its stage marker. The cut keeps 0.10 s before the marker, so
     * the caption has to be on screen by then, and the scene behind it is already the stage's.
     */
    private static final int CAPTION_LEAD_TICKS = 4;

    /**
     * The stage on screen, for {@link #endStage}. Volatile because the frame check reads it on the
     * render thread while the test thread writes it.
     */
    private static volatile String stage;

    private static final Vec3 LOOKOUT_POSITION = new Vec3(-11.5D, STAGE_Y, 0.5D);
    private static final Vec3 HIGH_POSITION = new Vec3(2.5D, 78.0D, -5.5D);
    private static final Vec3 GHAST_POSITION = new Vec3(2.5D, 70.0D, 0.5D);

    /**
     * Where the ghast waits between its stage and the rest: under the stage floor, which no camera
     * can see through. West of the cameras was not enough: the stages that look up at a target in
     * the air put it in the top of the frame. It stays within the 64 blocks {@link #filmGhast}
     * searches, which is why it is not parked at the bottom of the world.
     */
    private static final Vec3 GHAST_PARKED = new Vec3(-20.0D, 20.0D, 0.5D);

    /**
     * Where the short drop's target hovers: two blocks above the gold mark, over open air, so the
     * arrival spot has a real two-block drop under it and the mark shows the floor it drops to. The
     * target is held without gravity, so the drop stays under the arrival for the whole stage.
     */
    private static final Vec3 SHORT_DROP_POSITION = new Vec3(2.5D, STAGE_Y + 2, 0.5D);

    private static final Vec3 MAGMA_POSITION = new Vec3(2.5D, STAGE_Y, 4.5D);

    /**
     * Ticks the long drop runs after the repeat: about 13 for the fall, the rest on the landing.
     */
    private static final int LONG_DROP_TAIL_TICKS = 28;

    /** A target in the air six blocks up: a drop that hurts, but a short one. */
    private static final Vec3 LOW_AIR_POSITION = new Vec3(2.5D, STAGE_Y + 6, 0.5D);

    /**
     * Where the player stands before the arrival: 18 blocks west of the target, far enough back for
     * the floor under the target to be in shot, so the six-block drop reads. The water pool, at x
     * -10 to -7, is below the frame.
     */
    private static final Vec3 LONG_DROP_VIEW = new Vec3(-15.5D, STAGE_Y, 0.5D);

    /**
     * Where the setup view aims: halfway, in angle, between the floor under the target and the top
     * of their head, so both are in the frame with room at the edges.
     */
    private static final Vec3 LONG_DROP_AIM = new Vec3(2.5D, STAGE_Y + 3.8D, 0.5D);

    /**
     * A target in the air over a shaft cut through the stage floor to the bottom of the world, so
     * the arrival spot has nothing under it at all: the one refusal that is not a drop.
     */
    private static final Vec3 VOID_POSITION = new Vec3(2.5D, 78.0D, -16.5D);

    /** A powder snow block the target stands in: a dangerous block that hurts nobody at once. */
    private static final Vec3 SNOW_POSITION = new Vec3(2.5D, STAGE_Y, -12.5D);

    /**
     * Where the requester is when the request is sent: sixteen blocks up over a pool, already
     * falling, so the fall they carry is past the safe distance and the pool catches them.
     */
    private static final Vec3 FALLING_POSITION = new Vec3(-8.5D, STAGE_Y + 16, 0.5D);

    private SimpleTPAFilm() {}

    /**
     * {@code afterClickedAccept} runs on the server once the client has clicked [ACCEPT] in chat,
     * with the friend and the client's player.
     */
    public static void run(
            ClientGameTestContext context,
            BiConsumer<ServerPlayer, ServerPlayer> afterClickedAccept) {
        String playerName = context.computeOnClient(client -> client.getUser().getName());
        // The camera is the game's third-person one, so the player is in every shot. Every other
        // client setting comes from the film profile.
        Properties serverProperties = ClientGameTestServers.flatServerProperties();
        // The friend joins first and takes a slot, so the client needs a second one.
        serverProperties.setProperty("max-players", "2");
        GameTestPlayer[] friend = new GameTestPlayer[1];
        ClientGameTestServers.withDedicatedServer(
                context,
                serverProperties,
                "SimpleTPA recording GameTest",
                server -> friend[0] = prepareWorld(server, playerName),
                server -> {
                    try {
                        ClientGameTestStages.allowSettingForTake(
                                context,
                                "cameraType",
                                "Thomas 2 Dec 10:44: film every SimpleTPA scenario in third person (A-3498)");
                        context.runOnClient(
                                client ->
                                        client.options.setCameraType(CameraType.THIRD_PERSON_BACK));
                        context.runOnClient(
                                client -> {
                                    client.gui.hud.getChat().clearMessages(false);
                                    FriendFrameCheck.start(FRIEND_NAME, () -> stage);
                                });
                        // The recorder's fps/TPS/heap panel is not part of the film; the keys
                        // display stays, because it is how a viewer sees what was pressed.
                        ClientGameTestRecorder.placePerformanceOverlay(
                                context, PerformanceOverlayPlacement.HIDDEN);
                        // The first frames before the world draws have no terrain yet.
                        ClientGameTestWaits.waitForChunkWindow(
                                context, WORLD_READY_RADIUS_CHUNKS, WORLD_READY_TIMEOUT_TICKS);
                        ClientGameTestWaits.waitForRenderSettled(
                                context, RENDER_IDLE_TICKS, WORLD_READY_TIMEOUT_TICKS);
                        // The client's player runs each stage's own setup commands, so they need
                        // the permissions a gamerule command asks for.
                        server.runOnServer(
                                minecraftServer -> {
                                    ServerPlayer player = player(minecraftServer, playerName);
                                    minecraftServer
                                            .getPlayerList()
                                            .op(
                                                    new NameAndId(
                                                            player.getUUID(),
                                                            player.getScoreboardName()));
                                });
                        // The join message arrives after the first clear, so the first stage
                        // opens on an empty chat.
                        context.runOnClient(
                                client -> {
                                    client.gui.hud.getChat().clearMessages(false);
                                    InputOverlay.clear();
                                });
                        showDeniedRequest(context, server, playerName);
                        showAcceptedRequest(context, server, playerName);
                        showClickedDeny(context, server, playerName);
                        showClickedAccept(context, server, playerName, afterClickedAccept);
                        showWaitingRequest(context, server, playerName);
                        showAutoAcceptedRequest(context, server, playerName);
                        showLandingChecks(context, server, playerName, friend[0]);
                    } finally {
                        if (stage != null) {
                            ClientGameTestStages.endStage(context, stage);
                            stage = null;
                        }
                        FriendFrameCheck[] stopped = new FriendFrameCheck[1];
                        context.runOnClient(client -> stopped[0] = FriendFrameCheck.stop());
                        FriendFrameCheck check = stopped[0];
                        server.runOnServer(minecraftServer -> friend[0].close());
                        check.report();
                        check.assertWithinLimit();
                    }
                });
    }

    private static void showDeniedRequest(
            ClientGameTestContext context, TestDedicatedServerContext server, String playerName) {
        startStage(context, DENY);
        typeCommand(context, "tpa " + FRIEND_NAME);
        stepPause(context);
        server.runOnServer(
                minecraftServer ->
                        SimpleTPAFakePlayerScenario.executeCommand(
                                friend(minecraftServer), "tpdeny"));
        context.waitTicks(RESULT_ARRIVAL_TICKS);
    }

    private static void showAcceptedRequest(
            ClientGameTestContext context, TestDedicatedServerContext server, String playerName) {
        endStage(context);
        reset(context, server, playerName);
        startStage(context, ACCEPT);
        typeCommand(context, "tpa " + FRIEND_NAME);
        stepPause(context);
        server.runOnServer(
                minecraftServer ->
                        SimpleTPAFakePlayerScenario.executeCommand(
                                friend(minecraftServer), "tpaccept"));
        holdTogether(context, server, playerName, RESULT_ARRIVAL_TICKS);
    }

    private static void showClickedDeny(
            ClientGameTestContext context, TestDedicatedServerContext server, String playerName) {
        endStage(context);
        reset(context, server, playerName);
        startStage(context, CLICK_DENY);
        server.runOnServer(
                minecraftServer ->
                        SimpleTPAFakePlayerScenario.executeCommand(
                                friend(minecraftServer), "tpa " + playerName));
        context.waitTicks(RESULT_ARRIVAL_TICKS);
        readChat(context);
        clickChatButton(context, server, "tpdeny");
        closeChat(context);
        context.waitTicks(RESULT_ARRIVAL_TICKS);
    }

    private static void showClickedAccept(
            ClientGameTestContext context,
            TestDedicatedServerContext server,
            String playerName,
            BiConsumer<ServerPlayer, ServerPlayer> afterClickedAccept) {
        endStage(context);
        reset(context, server, playerName);
        startStage(context, CLICK_ACCEPT);
        server.runOnServer(
                minecraftServer ->
                        SimpleTPAFakePlayerScenario.executeCommand(
                                friend(minecraftServer), "tpa " + playerName));
        context.waitTicks(RESULT_ARRIVAL_TICKS);
        readChat(context);
        clickChatButton(context, server, "tpaccept");
        server.runOnServer(
                minecraftServer ->
                        afterClickedAccept.accept(
                                friend(minecraftServer), player(minecraftServer, playerName)));
        // The click's command opens the chat screen again, so it is closed to leave the world in
        // view.
        context.waitTicks(RESULT_ARRIVAL_TICKS);
        closeChat(context);
        holdTogether(context, server, playerName, RESULT_ARRIVAL_TICKS);
    }

    /**
     * Waits until the server has the client's player falling far enough to hurt, so the request is
     * sent with a real fall behind it. The server learns a client player's fall from their movement
     * packets, so the fall is read there rather than assumed from the tick count.
     */
    private static void waitForFall(
            ClientGameTestContext context, TestDedicatedServerContext server, String playerName) {
        for (int tick = 0; tick < 40; tick++) {
            double fallen =
                    server.computeOnServer(
                            minecraftServer ->
                                    (double) player(minecraftServer, playerName).fallDistance);
            if (fallen > 6.0D) {
                return;
            }
            context.waitTicks(1);
        }
        throw new AssertionError("The player never fell far enough to carry a hurtful fall.");
    }

    /** Closes the chat screen, so the next stage starts on the world. */
    private static void closeChat(ClientGameTestContext context) {
        if (context.computeOnClient(client -> client.gui.screen() instanceof ChatScreen)) {
            context.getInput().pressKey(InputConstants.KEY_ESCAPE);
        }
    }

    /**
     * The keystrokes overlay cap for the left mouse button, which {@code InputOverlay.litFrames}
     * counts.
     */
    private static final String LEFT_CLICK_CAP = "attack";

    /**
     * Opens the chat and clicks the button that runs {@code command}, the way a player does. The
     * button's place is found once, before the cursor moves, so no frame is spent searching.
     */
    private static void clickChatButton(
            ClientGameTestContext context, TestDedicatedServerContext server, String command) {
        String full =
                "/"
                        + command
                        + " "
                        + server.computeOnServer(
                                minecraftServer -> friend(minecraftServer).getUUID());
        context.setScreen(() -> new ChatScreen("", false));
        stepPause(context);
        double[] button = context.computeOnClient(client -> findRunCommand(client, full));
        context.getInput().setCursorPos(button[0], button[1]);
        stepPause(context);
        int litBefore = context.computeOnClient(client -> InputOverlay.litFrames(LEFT_CLICK_CAP));
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitTicks(5);
        assertClickShown(context, litBefore);
    }

    /**
     * Fails unless the keystrokes overlay drew LMB lit in a frame after the click just made. The
     * click runs the link's command inside the press, and the command opens the chat screen again
     * (ClientPacketListener.java:2686-2690), which releases every key; an overlay that gives no
     * afterglow to a key released that way shows the click on no frame at all. {@code pressMouse}
     * releases the button straight after the press, so the cap is lit only in the frames the
     * overlay draws from its record of the press, and {@link InputOverlay#litFrames} counts them.
     * The overlay is drawn only in a recording, so a plain run, which draws no overlay, has nothing
     * to check.
     */
    private static void assertClickShown(ClientGameTestContext context, int litBefore) {
        if (!InputOverlay.isEnabled()) {
            return;
        }
        int litAfter = context.computeOnClient(client -> InputOverlay.litFrames(LEFT_CLICK_CAP));
        if (litAfter <= litBefore) {
            throw new AssertionError(
                    "The keystrokes overlay did not light LMB in any frame after the chat click: it had drawn it lit "
                            + litBefore
                            + " frames before the click and "
                            + litAfter
                            + " after.");
        }
    }

    private static void showWaitingRequest(
            ClientGameTestContext context, TestDedicatedServerContext server, String playerName) {
        endStage(context);
        reset(context, server, playerName);
        startStage(context, WAITING);
        // The request lands a moment into the stage, so the caption is up before the chat line and
        // the stage is not one long still.
        stepPause(context);
        server.runOnServer(
                minecraftServer ->
                        SimpleTPAFakePlayerScenario.executeCommand(
                                friend(minecraftServer), "tpa " + playerName));
        context.waitTicks(RESULT_ARRIVAL_TICKS);
    }

    /**
     * The middle of the chat text that runs {@code command}, in screen pixels. One pass over the
     * chat's glyphs, not a hit test per pixel: the per-pixel scan this replaces called {@code
     * captureClickableText} 115,200 times and froze the client for 1.43 s on camera.
     */
    private static double[] findRunCommand(Minecraft client, String command) {
        Window window = client.getWindow();
        int guiHeight = window.getGuiScaledHeight();
        CommandGlyphFinder finder = new CommandGlyphFinder(client, command);
        client.gui
                .hud
                .getChat()
                .captureClickableText(
                        finder,
                        guiHeight,
                        client.gui.hud.getGuiTicks(),
                        ChatComponent.DisplayMode.FOREGROUND);
        if (finder.hits == 0) {
            throw new AssertionError("No chat text runs " + command);
        }
        double scaleX = (double) window.getScreenWidth() / window.getGuiScaledWidth();
        double scaleY = (double) window.getScreenHeight() / guiHeight;
        return new double[] {
            (finder.sumX / finder.hits + 0.5D) * scaleX, (finder.sumY / finder.hits + 0.5D) * scaleY
        };
    }

    /** Collects the glyphs of the chat text whose click event runs one command. */
    private static final class CommandGlyphFinder implements ActiveTextCollector {
        private final Minecraft client;
        private final String command;
        private Parameters parameters = new Parameters(new Matrix3x2f());
        private double sumX;
        private double sumY;
        private int hits;

        private CommandGlyphFinder(Minecraft client, String command) {
            this.client = client;
            this.command = command;
        }

        @Override
        public Parameters defaultParameters() {
            return parameters;
        }

        @Override
        public void defaultParameters(Parameters newParameters) {
            parameters = newParameters;
        }

        @Override
        public void accept(
                TextAlignment alignment,
                int anchorX,
                int y,
                Parameters textParameters,
                FormattedCharSequence text) {
            int leftX = alignment.calculateLeft(anchorX, client.font, text);
            GuiTextRenderState state =
                    new GuiTextRenderState(
                            client.font,
                            text,
                            textParameters.pose(),
                            leftX,
                            y,
                            ARGB.white(textParameters.opacity()),
                            0,
                            true,
                            true,
                            textParameters.scissor());
            state.ensurePrepared()
                    .visit(
                            new Font.GlyphVisitor() {
                                @Override
                                public void acceptGlyph(TextRenderable.Styled glyph) {
                                    Style style = glyph.style();
                                    if (style.getClickEvent()
                                                    instanceof ClickEvent.RunCommand(String run)
                                            && run.equals(command)) {
                                        Vector2f middle =
                                                textParameters
                                                        .pose()
                                                        .transformPosition(
                                                                new Vector2f(
                                                                        (glyph.activeLeft()
                                                                                        + glyph
                                                                                                .activeRight())
                                                                                / 2.0F,
                                                                        (glyph.activeTop()
                                                                                        + glyph
                                                                                                .activeBottom())
                                                                                / 2.0F));
                                        sumX += middle.x;
                                        sumY += middle.y;
                                        hits++;
                                    }
                                }
                            });
        }

        @Override
        public void acceptScrolling(
                Component message,
                int centerX,
                int left,
                int right,
                int top,
                int bottom,
                Parameters textParameters) {
            defaultScrollingHelper(
                    message,
                    centerX,
                    left,
                    right,
                    top,
                    bottom,
                    client.font.width(message),
                    9,
                    textParameters);
        }
    }

    private static void showAutoAcceptedRequest(
            ClientGameTestContext context, TestDedicatedServerContext server, String playerName) {
        endStage(context);
        reset(context, server, playerName);
        startStage(context, AUTO_ACCEPT);
        typeCommand(context, "tpautoaccept add " + FRIEND_NAME);
        stepPause(context);
        // The whitelist answers the request inside the command, so the friend has arrived on the
        // player by the end of it.
        server.runOnServer(
                minecraftServer ->
                        SimpleTPAFakePlayerScenario.executeCommand(
                                friend(minecraftServer), "tpa " + playerName));
        holdTogether(context, server, playerName, RESULT_ARRIVAL_TICKS);
    }

    /**
     * The landing checks, one scenario at a time, each a refusal and then the same request going
     * through. The friend's whitelist entry from the auto-accept scenario answers each request at
     * once, so the reason a request waits is the message the player sees.
     */
    private static void showLandingChecks(
            ClientGameTestContext context,
            TestDedicatedServerContext server,
            String playerName,
            GameTestPlayer friend) {
        endStage(context);
        reset(context, server, playerName);
        server.runOnServer(
                minecraftServer -> {
                    ServerPlayer player = player(minecraftServer, playerName);
                    // The friend approves the client's requests, so each one is answered at once.
                    InstantTpaWhitelist.add(friend(minecraftServer), player);
                    voidShaft(player.level(), true);
                    placeTarget(friend(minecraftServer), VOID_POSITION, WEST, 0.0F);
                    look(player, LOOKOUT_POSITION, VOID_POSITION);
                });
        startStage(context, NOTHING_TO_LAND_ON);
        typeCommand(context, "tpa " + FRIEND_NAME);
        context.waitTicks(RESULT_ARRIVAL_TICKS);

        endStage(context);
        reset(context, server, playerName);
        server.runOnServer(
                minecraftServer -> {
                    ServerPlayer player = player(minecraftServer, playerName);
                    ServerPlayer target = friend(minecraftServer);
                    // The target stays where it is, so the arrival is on their spot and the
                    // player falls from it.
                    target.setNoGravity(true);
                    placeTarget(target, HIGH_POSITION, WEST, 45.0F);
                    look(player, LOOKOUT_POSITION, HIGH_POSITION);
                    setupCommand(player, "tpasafety off");
                });
        startStage(context, LANDING_CHECK_OFF);
        typeCommand(context, "tpa " + FRIEND_NAME);
        context.waitTicks(LANDING_OFF_FALL_TICKS);

        endStage(context);
        reset(context, server, playerName);
        server.runOnServer(
                minecraftServer -> {
                    ServerPlayer player = player(minecraftServer, playerName);
                    ServerPlayer target = friend(minecraftServer);
                    // A target in the air with nothing to stand on: the same refusal as above, for
                    // a target who is flying rather than one above a drop.
                    target.getAbilities().flying = true;
                    target.onUpdateAbilities();
                    placeTarget(target, HIGH_POSITION, WEST, 0.0F);
                    look(player, LOOKOUT_POSITION, HIGH_POSITION);
                });
        startStage(context, FLYING_TARGET);
        typeCommand(context, "tpa " + FRIEND_NAME);
        context.waitTicks(RESULT_ARRIVAL_TICKS);

        endStage(context);
        reset(context, server, playerName);
        server.runOnServer(
                minecraftServer -> {
                    ServerPlayer player = player(minecraftServer, playerName);
                    ServerPlayer rider = friend(minecraftServer);
                    rider.getAbilities().flying = false;
                    rider.onUpdateAbilities();
                    HappyGhast ghast = filmGhast(minecraftServer, rider);
                    ghast.setPos(GHAST_POSITION.x, GHAST_POSITION.y, GHAST_POSITION.z);
                    ghast.setYRot(WEST);
                    ghast.setYHeadRot(WEST);
                    rider.startRiding(ghast, true, false);
                    rider.setYRot(WEST);
                    rider.setYHeadRot(WEST);
                    rider.setXRot(30.0F);
                    look(player, LOOKOUT_POSITION, rider.position());
                });
        startStage(context, HAPPY_GHAST);
        // The arrival lands at the middle of the ghast's top (Landing.java:47-57), 1.7 blocks from
        // the friend's seat, so the two players are not on one spot here, and the film leaves them
        // where the mod put them.
        typeCommand(context, "tpa " + FRIEND_NAME);
        context.waitTicks(GHAST_SETTLE_TICKS);
        assertOnGhast(context, server, friend);

        endStage(context);
        reset(context, server, playerName);
        server.runOnServer(
                minecraftServer -> {
                    ServerPlayer player = player(minecraftServer, playerName);
                    ServerPlayer target = friend(minecraftServer);
                    // Without gravity the target stays six blocks up while the warning is read, so
                    // the repeat is still answered over the drop rather than over the floor they
                    // would have fallen to. They look up, and the arrival takes that look, so the
                    // camera behind the falling player keeps them in view.
                    target.setNoGravity(true);
                    placeTarget(target, LOW_AIR_POSITION, WEST, LONG_DROP_PITCH);
                    look(player, LONG_DROP_VIEW, LONG_DROP_AIM);
                });
        startStage(context, LONG_DROP);
        typeCommand(context, "tpa " + FRIEND_NAME);
        // The warning and the run-again line stay up long enough to read before the repeat. The
        // repeat is typed whole, as everywhere else, at the moment the first command's typed line
        // expires: the overlay keeps a typed line for two seconds after its last character
        // (InputOverlayState.java:24). The clear and the retype are two client tasks, so two frames
        // are drawn between them with the panel empty; that is 67 ms, against the 0.93 s the stage
        // had before. The repeat is sent four ticks after it is typed rather than twenty, so its
        // line is still up when the stage ends: the arrival, the fall and the landing take 1.4 s,
        // and the line lasts two.
        ClientGameTestStages.hold(context, StepPacing.holdTicks(LONG_DROP_WARNING_LINES));
        context.runOnClient(client -> InputOverlay.clear());
        typeCommand(context, "tpa " + FRIEND_NAME, 4);
        // The arrival is six blocks up, so the player falls to the floor while the friend stays.
        context.waitTicks(LONG_DROP_TAIL_TICKS);

        endStage(context);
        reset(context, server, playerName);
        server.runOnServer(
                minecraftServer -> {
                    ServerPlayer player = player(minecraftServer, playerName);
                    ServerPlayer target = friend(minecraftServer);
                    // The target hovers two blocks up over open air, so the arrival spot has a
                    // real two-block drop under it. Without gravity the target stays there for
                    // the whole stage. It stays visible, and the gold mark stays under it: an
                    // invisible target, or one with no mark below, left the stage showing a
                    // player against empty sky with nothing to read the drop against.
                    target.setNoGravity(true);
                    placeTarget(target, SHORT_DROP_POSITION, WEST, 20.0F);
                    friendMark(player.level(), true);
                    look(player, PLAYER_POSITION, SHORT_DROP_POSITION);
                });
        startStage(context, SHORT_DROP);
        typeCommand(context, "tpa " + FRIEND_NAME);
        context.waitTicks(RESULT_ARRIVAL_TICKS);

        endStage(context);
        reset(context, server, playerName);
        server.runOnServer(
                minecraftServer -> {
                    ServerPlayer player = player(minecraftServer, playerName);
                    magmaBlock(player.level(), true);
                    placeTarget(friend(minecraftServer), MAGMA_POSITION, WEST, 0.0F);
                    look(player, PLAYER_POSITION, MAGMA_POSITION);
                });
        startStage(context, ON_MAGMA);
        typeCommand(context, "tpa " + FRIEND_NAME);
        context.waitTicks(RESULT_ARRIVAL_TICKS);

        endStage(context);
        reset(context, server, playerName);
        server.runOnServer(
                minecraftServer -> {
                    ServerPlayer player = player(minecraftServer, playerName);
                    // The same target on the same block as the stage before, in shot: only the
                    // requester's game mode differs, so the pair shows what the mode changes.
                    magmaBlock(player.level(), true);
                    placeTarget(friend(minecraftServer), MAGMA_POSITION, WEST, 0.0F);
                    player.setGameMode(GameType.CREATIVE);
                    look(player, PLAYER_POSITION, MAGMA_POSITION);
                });
        startStage(context, CREATIVE);
        typeCommand(context, "tpa " + FRIEND_NAME);
        holdTogether(context, server, playerName, RESULT_ARRIVAL_TICKS);

        endStage(context);
        reset(context, server, playerName);
        server.runOnServer(
                minecraftServer -> {
                    ServerPlayer player = player(minecraftServer, playerName);
                    placeTarget(friend(minecraftServer), SNOW_POSITION, WEST, 0.0F);
                    look(player, PLAYER_POSITION, SNOW_POSITION);
                });
        startStage(context, ON_POWDER_SNOW);
        typeCommand(context, "tpa " + FRIEND_NAME);
        context.waitTicks(RESULT_ARRIVAL_TICKS);

        endStage(context);
        reset(context, server, playerName);
        server.runOnServer(
                minecraftServer -> {
                    ServerPlayer player = player(minecraftServer, playerName);
                    ServerPlayer target = friend(minecraftServer);
                    placeTarget(target, SNOW_POSITION, WEST, 0.0F);
                    setupCommand(player, "gamerule simpletpa:landing_checks false");
                    look(player, PLAYER_POSITION, SNOW_POSITION);
                });
        startStage(context, LANDING_CHECKS_OFF);
        typeCommand(context, "tpa " + FRIEND_NAME);
        context.waitTicks(RESULT_ARRIVAL_TICKS);

        endStage(context);
        reset(context, server, playerName);
        server.runOnServer(
                minecraftServer -> {
                    ServerPlayer player = player(minecraftServer, playerName);
                    setupCommand(player, "gamerule simpletpa:reset_fall false");
                    // The carried fall counts as a long drop, so with safety on the request would
                    // warn instead of arriving. Safety is turned off so the stage shows what
                    // reset_fall changes: the fall the requester carries into the arrival.
                    setupCommand(player, "tpasafety off");
                    // The stage's shot is the fall, so the camera starts up there rather than
                    // teleporting into it after the caption: a teleport inside a stage turned the
                    // camera 189 degrees in one frame, which reads as a cut. The player is held
                    // there until the stage starts, so the fall is the stage's own.
                    player.setNoGravity(true);
                    look(player, FALLING_POSITION, FRIEND_POSITION);
                });
        startStage(context, RESET_FALL_OFF);
        server.runOnServer(
                minecraftServer -> player(minecraftServer, playerName).setNoGravity(false));
        typeCommandWithoutEnter(context, "tpa " + FRIEND_NAME, 0);
        waitForFall(context, server, playerName);
        context.getInput().pressKey(InputConstants.KEY_RETURN);
        // The arrival keeps the fall, so the landing hurts: the stage ends on the hearts it took.
        holdTogether(context, server, playerName, RESULT_ARRIVAL_TICKS);

        endStage(context);
        reset(context, server, playerName);
        server.runOnServer(
                minecraftServer -> {
                    ServerPlayer player = player(minecraftServer, playerName);
                    setupCommand(player, "gamerule simpletpa:reset_fall true");
                    player.setNoGravity(true);
                    look(player, FALLING_POSITION, FRIEND_POSITION);
                });
        startStage(context, RESET_FALL_ON);
        server.runOnServer(
                minecraftServer -> player(minecraftServer, playerName).setNoGravity(false));
        typeCommandWithoutEnter(context, "tpa " + FRIEND_NAME, 0);
        waitForFall(context, server, playerName);
        context.getInput().pressKey(InputConstants.KEY_RETURN);
        holdTogether(context, server, playerName, RESULT_ARRIVAL_TICKS);
    }

    /**
     * Puts the scene back the way every stage starts: both players on the floor, full health, the
     * landing checks and the fall reset on, the friend's request list clear and the ghast parked
     * out of shot. Runs between stages, so the reset is never on camera.
     */
    private static void reset(
            ClientGameTestContext context, TestDedicatedServerContext server, String playerName) {
        server.runOnServer(
                minecraftServer -> {
                    ServerPlayer player = player(minecraftServer, playerName);
                    ServerPlayer target = friend(minecraftServer);
                    clearRequests(target, player);
                    target.stopRiding();
                    target.setShiftKeyDown(false);
                    target.setInvisible(false);
                    target.setNoGravity(false);
                    magmaBlock(target.level(), false);
                    voidShaft(target.level(), false);
                    target.getAbilities().flying = false;
                    target.onUpdateAbilities();
                    filmGhast(minecraftServer, target)
                            .setPos(GHAST_PARKED.x, GHAST_PARKED.y, GHAST_PARKED.z);
                    player.setGameMode(GameType.SURVIVAL);
                    player.setNoGravity(false);
                    player.setHealth(20.0F);
                    player.getFoodData().setFoodLevel(20);
                    player.resetFallDistance();
                    // A reset to the default, not a stage's own setup, so it stays out of the
                    // chat: the command answers the player directly, and its line would open
                    // every stage. reset_fall is left to the two fall stages, which set it
                    // visibly: a silent reset to true would make the second one print "already
                    // set to true" instead of showing the change it demonstrates.
                    SafetyPreference.setRefusesDangerousDrop(player, true);
                    gamerule(player, "gamerule simpletpa:landing_checks true");
                    placeActors(player, target);
                });
        // The chat is cleared between stages: a button from an earlier stage would otherwise sit
        // beside this stage's, and a click would land between the two. The input overlay's typed
        // line is cleared with it, so a stage does not open with the last stage's command in it.
        context.runOnClient(
                client -> {
                    client.gui.hud.getChat().clearMessages(false);
                    InputOverlay.clear();
                });
        context.waitTicks(6);
    }

    /**
     * Runs {@code command} as the server, without printing its answer in the chat. A gamerule
     * command needs permissions a survival player does not have, so the source is the server's.
     */
    private static void gamerule(ServerPlayer player, String command) {
        MinecraftServer server = player.level().getServer();
        server.getCommands()
                .performPrefixedCommand(
                        server.createCommandSourceStack()
                                .withLevel(player.level())
                                .withPosition(player.position())
                                .withPermission(PermissionSet.ALL_PERMISSIONS)
                                .withSuppressedOutput(),
                        command);
    }

    /**
     * Runs {@code command} as {@code player} and shows its answer in the chat, the way a player
     * typing it would see it. A stage's own setup command goes through here, so the film shows what
     * the stage relies on.
     */
    private static void setupCommand(ServerPlayer player, String command) {
        player.level()
                .getServer()
                .getCommands()
                .performPrefixedCommand(player.createCommandSourceStack(), command);
    }

    /**
     * Fails unless the client's player stands on the happy ghast: the game only holds a player
     * whose feet are at or above its top (HappyGhast.java:576-585), so this is the client-side
     * check of the arrival spot.
     */
    private static void assertOnGhast(
            ClientGameTestContext context,
            TestDedicatedServerContext server,
            GameTestPlayer friend) {
        double top =
                server.computeOnServer(
                        minecraftServer ->
                                filmGhast(minecraftServer, friend(minecraftServer))
                                        .getBoundingBox()
                                        .maxY);
        double[] player =
                context.computeOnClient(
                        (Minecraft game) ->
                                game.player == null
                                        ? new double[] {Double.NaN, Double.NaN}
                                        : new double[] {
                                            game.player.getY(), game.player.fallDistance
                                        });
        if (Math.abs(player[0] - top) > 0.25 || player[1] > 0.25) {
            throw new AssertionError(
                    "The player did not stay on the happy ghast: feet at "
                            + player[0]
                            + ", its top "
                            + top
                            + ", fall distance "
                            + player[1]);
        }
    }

    /**
     * Waits {@code ticks}, then fails unless the friend and the client's player are at one
     * position, facing one way. The teleport puts them there (TPRequestCommand.java:268-279) and
     * nothing in the film moves either of them, so this is the end of the stage as the viewer saw
     * it.
     */
    private static void holdTogether(
            ClientGameTestContext context,
            TestDedicatedServerContext server,
            String playerName,
            int ticks) {
        context.waitTicks(ticks);
        server.runOnServer(
                minecraftServer -> {
                    ServerPlayer player = player(minecraftServer, playerName);
                    ServerPlayer target = friend(minecraftServer);
                    if (player.position().distanceTo(target.position()) > TOGETHER_TOLERANCE
                            || Math.abs(Mth.wrapDegrees(player.getYRot() - target.getYRot()))
                                    > TOGETHER_TOLERANCE
                            || Math.abs(player.getXRot() - target.getXRot()) > TOGETHER_TOLERANCE) {
                        throw new AssertionError(
                                "%s and %s did not stay together in %s: %s facing %.1f/%.1f, %s facing %.1f/%.1f."
                                        .formatted(
                                                playerName,
                                                FRIEND_NAME,
                                                stage,
                                                player.position(),
                                                player.getYRot(),
                                                player.getXRot(),
                                                target.position(),
                                                target.getYRot(),
                                                target.getXRot()));
                    }
                });
    }

    /** Places {@code player} at {@code position} looking at {@code target}. */
    private static void look(ServerPlayer player, Vec3 position, Vec3 target) {
        Vec3 towards = target.subtract(position.add(0.0D, player.getEyeHeight(), 0.0D));
        float yaw = (float) Math.toDegrees(Math.atan2(towards.z, towards.x)) - 90.0F;
        float reach = (float) Math.sqrt(towards.x * towards.x + towards.z * towards.z);
        float pitch = (float) -Math.toDegrees(Math.atan2(towards.y, reach));
        SimpleTPAFakePlayerScenario.place(player, position, yaw, pitch);
    }

    /** Forgets the client's pending request, so the next scenario starts from a clean slate. */
    private static void clearRequests(ServerPlayer friend, ServerPlayer player) {
        TPRequestCommand.TP_REQUESTS.removeIf(
                request ->
                        request.matches(friend.getUUID(), player.getUUID())
                                || request.matches(player.getUUID(), friend.getUUID()));
    }

    /** The happy ghast the film spawns before the client joins. */
    private static HappyGhast filmGhast(MinecraftServer server, ServerPlayer friend) {
        return friend
                .level()
                .getEntities(
                        EntityTypes.HAPPY_GHAST,
                        friend.getBoundingBox().inflate(64.0),
                        entity -> true)
                .stream()
                .findFirst()
                .orElseThrow(() -> new AssertionError("Expected the film's happy ghast."));
    }

    /**
     * Types the command into the chat box and sends it. Typed one character at a time, the partial
     * command shows a parse error above it, so the command is entered whole.
     */
    private static void typeCommand(ClientGameTestContext context, String command) {
        typeCommand(context, command, COMMAND_VISIBLE_TICKS);
    }

    /** Types the command, leaves it in the chat box for {@code visibleTicks}, then sends it. */
    private static void typeCommand(
            ClientGameTestContext context, String command, int visibleTicks) {
        typeCommandWithoutEnter(context, command, visibleTicks);
        context.getInput().pressKey(InputConstants.KEY_RETURN);
    }

    /**
     * Types the command and leaves it in the chat box for {@code visibleTicks} before returning.
     */
    private static void typeCommandWithoutEnter(
            ClientGameTestContext context, String command, int visibleTicks) {
        context.setScreen(() -> new ChatScreen("", false));
        context.getInput().typeChars("/" + command);
        if (visibleTicks > 0) {
            ClientGameTestStages.hold(context, visibleTicks);
        }
    }

    /** One film step with nothing to read yet: the pacing rule's base hold, declared as a hold. */
    private static void stepPause(ClientGameTestContext context) {
        ClientGameTestStages.hold(context, StepPacing.STEP_BASE_HOLD);
    }

    /** A step whose text is the chat: the pacing rule's hold for the lines drawn now. */
    private static void readChat(ClientGameTestContext context) {
        ClientGameTestStages.hold(
                context, StepPacing.holdTicks(ClientGameTestCommands.visibleChatLines(context)));
    }

    /**
     * Starts a filmed stage. The scene is already in place: every stage resets the actors and the
     * camera before this call, so the caption never appears over the stage before it. The caption
     * goes up a few ticks before the marker, because the cut keeps a little picture before it.
     *
     * <p>The scene is given {@value #SCENE_SETTLE_TICKS} ticks first: the client slides a moved
     * entity into place over three ticks, and the cut keeps the frames just before the marker, so
     * without the wait the first frames of a stage show the friend still on the way to their mark.
     */
    private static void startStage(ClientGameTestContext context, Caption caption) {
        context.waitTicks(SCENE_SETTLE_TICKS);
        ClientGameTestRecorder.showStep(
                context, caption.id(), caption.title(), caption.description());
        context.waitTicks(CAPTION_LEAD_TICKS);
        ClientGameTestStages.markStage(caption.id());
        stage = caption.id();
    }

    /**
     * Ends the stage on screen and holds its last frames, so a cut never lands on the next scene.
     */
    private static void endStage(ClientGameTestContext context) {
        if (stage != null) {
            ClientGameTestStages.endStage(context, stage);
            stage = null;
        }
    }

    private static GameTestPlayer prepareWorld(
            TestDedicatedServerContext server, String playerName) {
        return server.computeOnServer(
                minecraftServer -> {
                    ServerLevel level = minecraftServer.overworld();
                    buildStage(level);
                    minecraftServer
                            .getCommands()
                            .performPrefixedCommand(
                                    minecraftServer
                                            .createCommandSourceStack()
                                            .withSuppressedOutput(),
                                    "time set noon");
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
                                    PLAYER_PITCH));
                    spawnGhast(level);
                    GameTestPlayer friend = SimpleTPAFakePlayerScenario.join(level, FRIEND_NAME);
                    placeFriend(friend.player());
                    SimpleTPAFakePlayerScenario.colorName(level, playerName, "aqua");
                    SimpleTPAFakePlayerScenario.colorName(level, FRIEND_NAME, "gold");
                    return friend;
                });
    }

    private static void buildStage(ServerLevel level) {
        for (BlockPos position :
                BlockPos.betweenClosed(-30, STAGE_Y - 1, -24, 30, STAGE_Y + 4, 24)) {
            level.setBlock(
                    position,
                    position.getY() == STAGE_Y - 1
                            ? Blocks.POLISHED_DEEPSLATE.defaultBlockState()
                            : Blocks.AIR.defaultBlockState(),
                    3);
        }
        level.setBlock(
                BlockPos.containing(PLAYER_POSITION).below(),
                Blocks.DIAMOND_BLOCK.defaultBlockState(),
                3);
        // The powder snow a target stands in and the pool that catches a falling requester stay
        // for the whole film: neither is in shot in a stage it does not belong to. The stone step
        // and the magma block are placed by the stages that use them, so no other stage shows
        // them.
        level.setBlock(
                BlockPos.containing(SNOW_POSITION).below(),
                Blocks.POWDER_SNOW.defaultBlockState(),
                3);
        // The stage floor is one block thick over open air. Without a block under the snow a
        // player who arrives in it sinks through and falls out of the bottom of the world, taking
        // the third-person camera with them.
        level.setBlock(
                BlockPos.containing(SNOW_POSITION).below(2),
                Blocks.POLISHED_DEEPSLATE.defaultBlockState(),
                3);
        for (int x = -10; x <= -7; x++) {
            for (int z = -1; z <= 2; z++) {
                level.setBlock(
                        new BlockPos(x, STAGE_Y - 1, z), Blocks.WATER.defaultBlockState(), 3);
            }
        }
    }

    /**
     * Puts the magma block in place for the two stages that stand a target on it, and puts the
     * stage floor back after, so no later stage's shot shows a hole.
     */
    private static void magmaBlock(ServerLevel level, boolean present) {
        level.setBlock(
                BlockPos.containing(MAGMA_POSITION).below(),
                present
                        ? Blocks.MAGMA_BLOCK.defaultBlockState()
                        : Blocks.POLISHED_DEEPSLATE.defaultBlockState(),
                3);
    }

    /**
     * Cuts a one-block shaft from the stage floor to the bottom of the world under the void stage's
     * target, and fills it back in after, so no other stage's shot shows a hole.
     */
    private static void voidShaft(ServerLevel level, boolean open) {
        BlockPos column = BlockPos.containing(VOID_POSITION);
        for (int y = level.getMinY(); y < STAGE_Y; y++) {
            level.setBlock(
                    new BlockPos(column.getX(), y, column.getZ()),
                    open
                            ? Blocks.AIR.defaultBlockState()
                            : Blocks.POLISHED_DEEPSLATE.defaultBlockState(),
                    3);
        }
    }

    private static void spawnGhast(ServerLevel level) {
        HappyGhast ghast = EntityTypes.HAPPY_GHAST.create(level, EntitySpawnReason.COMMAND);
        if (ghast == null) {
            throw new AssertionError("Could not create the film's happy ghast.");
        }
        ghast.setPos(GHAST_POSITION.x, GHAST_POSITION.y, GHAST_POSITION.z);
        ghast.setNoAi(true);
        ghast.setPersistenceRequired();
        ghast.setItemSlot(EquipmentSlot.BODY, new ItemStack(Items.HARNESS.pick(DyeColor.WHITE)));
        level.addFreshEntity(ghast);
    }

    private static void placeActors(ServerPlayer player, ServerPlayer friend) {
        SimpleTPAFakePlayerScenario.place(player, PLAYER_POSITION, EAST, PLAYER_PITCH);
        placeFriend(friend);
    }

    private static void placeFriend(ServerPlayer friend) {
        friendMark(friend.level(), true);
        SimpleTPAFakePlayerScenario.place(friend, FRIEND_POSITION, WEST, 0.0F);
    }

    /**
     * Places the friend, and keeps the gold block only when they stand on their own mark: the block
     * marks where the friend is, so it does not belong under a stage that moves them.
     */
    private static void placeTarget(ServerPlayer target, Vec3 position, float yaw, float pitch) {
        friendMark(target.level(), position.equals(FRIEND_POSITION));
        SimpleTPAFakePlayerScenario.place(target, position, yaw, pitch);
    }

    /**
     * The gold block under the friend's mark, which shows where the friend stands. Without it the
     * floor block goes back, not air: the mark sits in the stage floor, so air leaves a hole that
     * every stage looking that way shows.
     */
    private static void friendMark(ServerLevel level, boolean present) {
        level.setBlock(
                BlockPos.containing(FRIEND_POSITION).below(),
                present
                        ? Blocks.GOLD_BLOCK.defaultBlockState()
                        : Blocks.POLISHED_DEEPSLATE.defaultBlockState(),
                3);
    }

    private static ServerPlayer friend(MinecraftServer server) {
        return player(server, FRIEND_NAME);
    }

    private static ServerPlayer player(MinecraftServer server, String name) {
        ServerPlayer player = server.getPlayerList().getPlayerByName(name);
        if (player == null) {
            throw new AssertionError("Expected " + name + " to remain connected.");
        }
        return player;
    }

    private record Caption(String id, String title, String description) {}
}

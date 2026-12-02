package io.github.brainage04.simpletpa;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;

/**
 * Proof tooling for one question: do the two players stay at one position and rotation after a
 * teleport? Off unless the environment variable {@value #ENABLE_ENV} is {@code true}.
 *
 * <p>Every server tick that a stage is open it reads both players from the dedicated server (their
 * {@code position()}, {@code getYRot()} and {@code getXRot()}, not the client's interpolated render
 * values), keeps the latest reading for the on-screen readout and appends one line to the CSV at
 * {@value #CSV_ENV}. The client's own player is driven by the client, so the server's value for it
 * is the position the client last sent.
 */
final class PoseProof implements HudElement {
    static final String ENABLE_ENV = "SIMPLETPA_SHOW_POSES";
    static final String CSV_ENV = "SIMPLETPA_POSES_CSV";

    /** Two positions closer than this, in blocks, count as the same. */
    static final double POSITION_TOLERANCE = 0.001D;

    /** Two rotations closer than this, in degrees, count as the same. */
    static final double ROTATION_TOLERANCE = 0.05D;

    private static final Identifier ID =
            Identifier.fromNamespaceAndPath(SimpleTPA.MOD_ID, "pose_proof");
    private static final int MARGIN = 5;
    private static final int LINE_HEIGHT = 10;
    private static final int BACKGROUND = 0xB0000000;
    private static final int LEGEND_COLOUR = 0xFFAAAAAA;
    private static final int TEXT_COLOUR = 0xFFFFFFFF;
    private static final int SAME_COLOUR = 0xFF55FF55;
    private static final int DIFFERENT_COLOUR = 0xFFFF5555;
    private static final String CSV_HEADER =
            "stage,server_tick,epoch_ms,player_x,player_y,player_z,player_yaw,player_pitch,"
                    + "friend_x,friend_y,friend_z,friend_yaw,friend_pitch,pos_diff,rot_diff,same";

    private static PoseProof active;

    private final String playerName;
    private final String friendName;
    private final Supplier<String> stage;
    private final BufferedWriter csv;
    private volatile Reading latest;

    private record Reading(
            int tick,
            double[] player,
            double[] friend,
            double positionDifference,
            double rotationDifference) {
        boolean same() {
            return positionDifference <= POSITION_TOLERANCE
                    && rotationDifference <= ROTATION_TOLERANCE;
        }
    }

    private PoseProof(
            String playerName, String friendName, Supplier<String> stage, BufferedWriter csv) {
        this.playerName = playerName;
        this.friendName = friendName;
        this.stage = stage;
        this.csv = csv;
    }

    static boolean enabled() {
        return "true".equals(System.getenv(ENABLE_ENV));
    }

    /** Starts reading both players each server tick and drawing the readout. */
    static void start(String playerName, String friendName, Supplier<String> stage) {
        if (active != null) {
            throw new IllegalStateException("The pose proof is already running.");
        }
        String path = System.getenv(CSV_ENV);
        if (path == null || path.isBlank()) {
            throw new IllegalStateException(CSV_ENV + " must name the poses.csv to write.");
        }
        BufferedWriter writer;
        try {
            Path file = Path.of(path);
            Files.createDirectories(file.toAbsolutePath().getParent());
            writer = Files.newBufferedWriter(file);
            writer.write(CSV_HEADER);
            writer.newLine();
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
        PoseProof proof = new PoseProof(playerName, friendName, stage, writer);
        active = proof;
        ServerTickEvents.END_SERVER_TICK.register(proof::readServer);
        HudElementRegistry.addLast(ID, proof);
    }

    /** Stops drawing and closes the CSV. */
    static void stop() {
        PoseProof proof = active;
        if (proof == null) {
            return;
        }
        active = null;
        HudElementRegistry.removeElement(ID);
        synchronized (proof) {
            try {
                proof.csv.close();
            } catch (IOException exception) {
                throw new UncheckedIOException(exception);
            }
        }
    }

    private synchronized void readServer(MinecraftServer server) {
        if (active != this) {
            return;
        }
        ServerPlayer player = server.getPlayerList().getPlayerByName(playerName);
        ServerPlayer friend = server.getPlayerList().getPlayerByName(friendName);
        String current = stage.get();
        if (player == null || friend == null || current == null) {
            return;
        }
        double[] playerPose = pose(player);
        double[] friendPose = pose(friend);
        double dx = playerPose[0] - friendPose[0];
        double dy = playerPose[1] - friendPose[1];
        double dz = playerPose[2] - friendPose[2];
        double positionDifference = Math.sqrt(dx * dx + dy * dy + dz * dz);
        double rotationDifference =
                Math.max(
                        Math.abs(Mth.wrapDegrees(playerPose[3] - friendPose[3])),
                        Math.abs(playerPose[4] - friendPose[4]));
        Reading reading =
                new Reading(
                        server.getTickCount(),
                        playerPose,
                        friendPose,
                        positionDifference,
                        rotationDifference);
        latest = reading;
        try {
            csv.write(
                    String.format(
                            Locale.ROOT,
                            "%s,%d,%d,%.6f,%.6f,%.6f,%.4f,%.4f,%.6f,%.6f,%.6f,%.4f,%.4f,%.6f,%.4f,%s",
                            current,
                            reading.tick(),
                            System.currentTimeMillis(),
                            playerPose[0],
                            playerPose[1],
                            playerPose[2],
                            playerPose[3],
                            playerPose[4],
                            friendPose[0],
                            friendPose[1],
                            friendPose[2],
                            friendPose[3],
                            friendPose[4],
                            positionDifference,
                            rotationDifference,
                            reading.same() ? "yes" : "no"));
            csv.newLine();
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static double[] pose(ServerPlayer player) {
        return new double[] {
            player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot()
        };
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        Reading reading = latest;
        if (reading == null || stage.get() == null) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        Font font = client.font;
        String[] lines = {
            "server values   x  y  z   yaw / pitch",
            "you     " + format(reading.player()),
            "friend  " + format(reading.friend()),
            String.format(
                    Locale.ROOT,
                    "same pos/rot: %s   (%.3f blocks, %.1f deg)   tick %d",
                    reading.same() ? "YES" : "NO",
                    reading.positionDifference(),
                    reading.rotationDifference(),
                    reading.tick())
        };
        int width = 0;
        for (String line : lines) {
            width = Math.max(width, font.width(line));
        }
        graphics.fill(
                MARGIN - 2,
                MARGIN - 2,
                MARGIN + width + 2,
                MARGIN + lines.length * LINE_HEIGHT,
                BACKGROUND);
        for (int index = 0; index < lines.length; index++) {
            int colour =
                    index == 0
                            ? LEGEND_COLOUR
                            : index == lines.length - 1
                                    ? (reading.same() ? SAME_COLOUR : DIFFERENT_COLOUR)
                                    : TEXT_COLOUR;
            graphics.text(font, lines[index], MARGIN, MARGIN + index * LINE_HEIGHT, colour, true);
        }
    }

    private static String format(double[] pose) {
        return String.format(
                Locale.ROOT,
                "%.3f %.3f %.3f   %.1f / %.1f",
                pose[0],
                pose[1],
                pose[2],
                pose[3],
                pose[4]);
    }
}

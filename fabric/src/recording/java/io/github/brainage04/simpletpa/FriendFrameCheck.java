package io.github.brainage04.simpletpa;

import java.util.function.Supplier;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/**
 * Fails the film when the friend fills more than {@link #MAX_FRACTION} of a frame, or when the
 * camera turns more than {@link #MAX_TURN_DEGREES} between two frames inside a stage.
 *
 * <p>The fraction is the friend's own box projected into the frame, not a count of skin-coloured
 * pixels: the box is the game's own answer for what the friend occupies, interpolated the way the
 * renderer draws them ({@code Entity.getInterpolatedBoundingBox}), and the matrix is the camera's
 * own view-projection matrix, so the fraction is what the frame shows. A frame the friend is hidden
 * in is not measured: an invisible friend fills nothing. A camera inside the friend's box counts as
 * the whole frame.
 *
 * <p>The limit is a quarter of the frame, so a frame filled by a friend a step from the camera
 * fails and the film's third-person shots, which keep the friend several blocks off, do not.
 *
 * <p>A frame-to-frame camera turn above {@link #MAX_TURN_DEGREES} reads as a cut. The film turns
 * the camera only by the player's own fall and the mod's teleports, so a frame that follows a
 * teleport is the only one allowed a jump, and it is not measured.
 */
final class FriendFrameCheck implements HudElement {
    /** The most of a frame the friend's box may cover. */
    static final double MAX_FRACTION = 0.25D;

    /** The most the camera may turn between two frames, in degrees. */
    static final double MAX_TURN_DEGREES = 6.0D;

    /**
     * How far the camera may move in one frame before the frame counts as a teleport rather than a
     * camera move. A fall reaches 0.85 blocks a tick; an arrival moves six or more.
     */
    private static final double TELEPORT_BLOCKS = 1.0D;

    private static final Identifier ID =
            Identifier.fromNamespaceAndPath(SimpleTPA.MOD_ID, "friend_frame_check");
    // A corner nearer than the near plane Camera.setupPerspective uses (0.05F, Camera.java:106),
    // which Camera.PROJECTION_Z_NEAR declares (Camera.java:40), has no screen position.
    private static final float NEAR = Camera.PROJECTION_Z_NEAR;

    private static FriendFrameCheck active;

    private final String friendName;
    private final Supplier<String> stage;
    private double worst;
    private String worstStage = "none";
    private String worstWhere = "none";
    private int measured;
    private double worstTurn;
    private String worstTurnStage = "none";
    private int worstTurnFrame = -1;
    private int frame;
    private String lastStage;
    private float lastYaw;
    private float lastPitch;
    private Vec3 lastEye;

    private FriendFrameCheck(String friendName, Supplier<String> stage) {
        this.friendName = friendName;
        this.stage = stage;
    }

    /** Starts measuring every frame drawn from now on. */
    static void start(String friendName, Supplier<String> stage) {
        if (active != null) {
            throw new IllegalStateException("The friend frame check is already running.");
        }
        active = new FriendFrameCheck(friendName, stage);
        HudElementRegistry.addLast(ID, active);
    }

    /** Stops measuring and returns the check, for its verdict. */
    static FriendFrameCheck stop() {
        FriendFrameCheck check = active;
        if (check == null) {
            throw new IllegalStateException("The friend frame check is not running.");
        }
        active = null;
        HudElementRegistry.removeElement(ID);
        return check;
    }

    /** Prints the worst frame and the count, so a passing take still shows what it measured. */
    void report() {
        System.out.println(
                "FRIEND_FRAME_CHECK worst=%.3f stage=%s (%s) measured=%d limit=%.2f"
                        .formatted(worst, worstStage, worstWhere, measured, MAX_FRACTION));
        System.out.println(
                "CAMERA_TURN_CHECK worst=%.2f stage=%s frame=%d limit=%.2f"
                        .formatted(worstTurn, worstTurnStage, worstTurnFrame, MAX_TURN_DEGREES));
    }

    /** Throws when any measured frame showed the friend over {@link #MAX_FRACTION}. */
    void assertWithinLimit() {
        if (measured == 0) {
            throw new AssertionError(
                    "The friend frame check measured no frame, so it checked nothing.");
        }
        if (worst > MAX_FRACTION) {
            throw new AssertionError(
                    "%s filled %.0f%% of a frame in %s, over the %.0f%% limit (%d frames measured)."
                            .formatted(
                                    friendName,
                                    worst * 100.0D,
                                    worstStage,
                                    MAX_FRACTION * 100.0D,
                                    measured));
        }
        if (worstTurn > MAX_TURN_DEGREES) {
            throw new AssertionError(
                    "The camera turned %.1f degrees in one frame in %s, over the %.1f limit."
                            .formatted(worstTurn, worstTurnStage, MAX_TURN_DEGREES));
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        Minecraft client = Minecraft.getInstance();
        // Only a filmed stage is measured: the frames between stages are not in the film.
        if (client.level == null || client.player == null || stage.get() == null) {
            return;
        }
        AbstractClientPlayer friend = null;
        for (AbstractClientPlayer candidate : client.level.players()) {
            if (candidate.getScoreboardName().equals(friendName)) {
                friend = candidate;
                break;
            }
        }
        String current = stage.get();
        Camera camera = client.gameRenderer.mainCamera();
        Vec3 eye = camera.position();
        // The turn is measured on every filmed frame, friend or not: a snap is a snap. Only the
        // frame the camera teleported in is skipped, because the mod's own arrival moves the
        // player and a teleport is not a camera move the film can smooth. The frame after it is
        // measured: a teleport's rotation is applied at once (handleMovePlayer,
        // ClientPacketListener.java:787-821), so a turn that follows one is a turn the film made.
        boolean teleported = lastEye != null && eye.distanceTo(lastEye) > TELEPORT_BLOCKS;
        if (current.equals(lastStage) && !teleported) {
            double dYaw = Math.abs(Mth.wrapDegrees(camera.yRot() - lastYaw));
            double dPitch = Math.abs(camera.xRot() - lastPitch);
            double turn = Math.hypot(dYaw, dPitch);
            if (turn > worstTurn) {
                worstTurn = turn;
                worstTurnStage = current;
                worstTurnFrame = frame;
                System.out.println(
                        "CAMERA_TURN_FRAME frame=%d yaw=%.2f pitch=%.2f at %.2f/%.2f"
                                .formatted(frame, dYaw, dPitch, camera.yRot(), camera.xRot()));
            }
        }
        frame++;
        lastStage = current;
        lastYaw = camera.yRot();
        lastPitch = camera.xRot();
        lastEye = eye;
        // A hidden friend fills nothing, so a frame they are hidden in is not measured.
        if (friend == null || friend.isInvisible()) {
            return;
        }
        measured++;
        double fraction = fraction(client, friend, deltaTracker.getGameTimeDeltaPartialTick(true));
        if (fraction > worst) {
            worst = fraction;
            worstStage = current;
            worstWhere =
                    "camera %s, friend %s, frame %d".formatted(eye, friend.position(), frame - 1);
        }
    }

    /** The fraction of the frame's area the friend's box covers. */
    private static double fraction(
            Minecraft client, AbstractClientPlayer friend, float partialTicks) {
        Camera camera = client.gameRenderer.mainCamera();
        Vec3 eye = camera.position();
        AABB box = friend.getInterpolatedBoundingBox(partialTicks);
        if (box.contains(eye)) {
            return 1.0D;
        }
        Matrix4f matrix = camera.getViewRotationProjectionMatrix(new Matrix4f());
        double minX = 1.0D;
        double maxX = -1.0D;
        double minY = 1.0D;
        double maxY = -1.0D;
        int inFront = 0;
        for (int corner = 0; corner < 8; corner++) {
            double x = (corner & 1) == 0 ? box.minX : box.maxX;
            double y = (corner & 2) == 0 ? box.minY : box.maxY;
            double z = (corner & 4) == 0 ? box.minZ : box.maxZ;
            Vector4f point =
                    new Vector4f(
                            (float) (x - eye.x), (float) (y - eye.y), (float) (z - eye.z), 1.0F);
            matrix.transform(point);
            if (point.w <= NEAR) {
                continue;
            }
            inFront++;
            double ndcX = point.x / point.w;
            double ndcY = point.y / point.w;
            minX = Math.min(minX, ndcX);
            maxX = Math.max(maxX, ndcX);
            minY = Math.min(minY, ndcY);
            maxY = Math.max(maxY, ndcY);
        }
        if (inFront == 0) {
            return 0.0D;
        }
        // A corner behind the camera has no screen position, so the box is measured by the corners
        // that do: the camera is inside or beside the friend, and the part in front of it is what
        // the frame shows.
        double width = Math.min(maxX, 1.0D) - Math.max(minX, -1.0D);
        double height = Math.min(maxY, 1.0D) - Math.max(minY, -1.0D);
        if (width <= 0.0D || height <= 0.0D) {
            return 0.0D;
        }
        return width * height / 4.0D;
    }
}

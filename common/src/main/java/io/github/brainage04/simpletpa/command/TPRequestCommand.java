package io.github.brainage04.simpletpa.command;

import io.github.brainage04.brainagelib.confirmation.ConfirmationWindow;
import io.github.brainage04.brainagelib.feedback.AnswerRows;
import io.github.brainage04.brainagelib.feedback.ModFeedback;
import io.github.brainage04.brainagelib.teleport.SafeTeleport;
import io.github.brainage04.simpletpa.SimpleTPA;
import io.github.brainage04.simpletpa.config.SimpleTPAConfigManager;
import io.github.brainage04.simpletpa.data.InstantTpaWhitelist;
import io.github.brainage04.simpletpa.data.SafetyPreference;
import io.github.brainage04.simpletpa.event.ModTickEvents;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.SharedConstants;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public class TPRequestCommand {
    public static final List<TPRequest> TP_REQUESTS = new ArrayList<>();
    public static final String UNSAFE = "somewhere unsafe";
    private static final String LONG_DROP = "in the air above a long drop";
    private static final int WARNING_SECONDS = 30;
    public static final ConfirmationWindow<DropPair> DROP_WARNINGS =
            new ConfirmationWindow<>(
                    WARNING_SECONDS * SharedConstants.TICKS_PER_SECOND,
                    ConfirmationWindow.EnumBoundary.INCLUSIVE);

    public static int execute(final CommandSourceStack source, final ServerPlayer to) {
        final ServerPlayer from = SimpleTPA.FEEDBACK.requirePlayer(source);
        if (from == null) {
            return -1;
        }

        if (from.equals(to)) {
            SimpleTPA.FEEDBACK.failure(source, "You cannot send a TP request to yourself!");
            return -1;
        }

        ModTickEvents.expire(source.getServer());
        final Optional<TPRequest> pending =
                TP_REQUESTS.stream()
                        .filter(request -> request.matches(to.getUUID(), from.getUUID()))
                        .findFirst();
        final TPRequest request =
                pending.orElseGet(
                        () ->
                                TPRequest.create(
                                        to, from, source.getServer().overworld().getGameTime()));
        final boolean automatic =
                SimpleTPAConfigManager.autoAccept() && InstantTpaWhitelist.allows(to, from);
        final Optional<String> blocked =
                automatic && canBeMoved(from) ? blockedReason(from, to) : Optional.empty();
        final boolean longDrop = blocked.filter(LONG_DROP::equals).isPresent();
        final DropPair pair = request.dropPair();
        final int tick = source.getServer().getTickCount();
        if (longDrop) {
            DROP_WARNINGS.expire(tick, _ -> {});
        } else {
            DROP_WARNINGS.cancel(pair);
        }
        String notAccepted = null;
        if (automatic) {
            if (blocked.isEmpty()
                    || longDrop
                            && DROP_WARNINGS.requestOrConfirm(pair, tick)
                                    == ConfirmationWindow.EnumOutcome.CONFIRMED) {
                if (teleport(from, to)) {
                    SimpleTPA.FEEDBACK.success(
                            from,
                            "%s has automatically accepted your TP request.",
                            to.getScoreboardName());
                    SimpleTPA.FEEDBACK.success(
                            to, "%s has teleported to you.", from.getScoreboardName());
                    SimpleTPA.FEEDBACK.notificationSound(to);
                    pending.ifPresent(TP_REQUESTS::remove);
                    return 1;
                }
                if (!canBeMoved(from)) {
                    SimpleTPA.FEEDBACK.failure(
                            source, "You could not be teleported to %s.", to.getScoreboardName());
                    return -1;
                }
            }
            if (longDrop) {
                SimpleTPA.FEEDBACK.error(from, "%s is %s.", to.getScoreboardName(), LONG_DROP);
                final AnswerRows warning =
                        AnswerRows.create()
                                .text(
                                        "Run /tpa %s again within %d seconds to teleport anyway."
                                                .formatted(
                                                        to.getScoreboardName(), WARNING_SECONDS));
                if (pending.isEmpty()) {
                    sendRequest(from, to, request);
                    warning.text(sentMessage(to));
                }
                return SimpleTPA.FEEDBACK
                        .withoutPrefix()
                        .rows(SimpleTPA.answering(source, from), warning);
            }
            notAccepted =
                    "%s is %s, so your TP request was not accepted automatically."
                            .formatted(to.getScoreboardName(), blocked.orElse(UNSAFE));
        }

        if (pending.isPresent()) {
            afterReason(source, notAccepted)
                    .failure(
                            source,
                            "You have already sent a TP request to %s!",
                            to.getScoreboardName());
            return -1;
        }

        sendRequest(from, to, request);
        final String sent = sentMessage(to);
        if (notAccepted == null) {
            SimpleTPA.FEEDBACK.neutral(from, sent);
            return 1;
        }
        return SimpleTPA.FEEDBACK.rows(
                SimpleTPA.answering(source, from),
                AnswerRows.create().text(notAccepted).text(sent));
    }

    private static void sendRequest(
            final ServerPlayer from, final ServerPlayer to, final TPRequest request) {
        TP_REQUESTS.add(request);
        SimpleTPA.FEEDBACK.neutral(to, incomingRequestMessage(from));
        SimpleTPA.FEEDBACK.notificationSound(to);
    }

    private static String sentMessage(final ServerPlayer to) {
        return "You have sent %s a TP request.".formatted(to.getScoreboardName());
    }

    private static ModFeedback afterReason(
            final CommandSourceStack source, final @Nullable String reason) {
        if (reason == null) {
            return SimpleTPA.FEEDBACK;
        }
        SimpleTPA.FEEDBACK.rows(source, AnswerRows.create().text(reason));
        return SimpleTPA.FEEDBACK.withoutPrefix();
    }

    /**
     * The buttons name the sender by UUID: an offline-mode name may be up to 16 printable
     * characters without spaces (StringUtil.java:66-68), such as {@code @r}.
     */
    public static MutableComponent incomingRequestMessage(final ServerPlayer from) {
        final String fromName = from.getScoreboardName();
        return Component.literal(
                        "%s has sent you a TP request. Use /tpaccept to accept, or /tpdeny to deny. "
                                .formatted(fromName))
                .append(
                        button(
                                "[ACCEPT]",
                                ChatFormatting.GREEN,
                                "/tpaccept " + from.getUUID(),
                                "Accept this request"))
                .append(" ")
                .append(
                        button(
                                "[DENY]",
                                ChatFormatting.RED,
                                "/tpdeny " + from.getUUID(),
                                "Deny this request"));
    }

    private static MutableComponent button(
            final String label,
            final ChatFormatting color,
            final String command,
            final String hover) {
        return Component.literal(label)
                .withStyle(
                        style ->
                                style.withColor(color)
                                        .withClickEvent(new ClickEvent.RunCommand(command))
                                        .withHoverEvent(
                                                new HoverEvent.ShowText(Component.literal(hover))));
    }

    /**
     * Why {@code from}, who {@link #canBeMoved can be moved}, cannot be put on {@code to} now, as
     * words that follow "is", or empty when nothing stops it. A removed target is in the End
     * credits (ServerPlayer.java:1128-1131) or between levels. A gliding or flying target is in the
     * air, and a teleport arrives with no velocity (Entity.java:3446), so a requester who cannot
     * fly would fall. One who can fly takes no fall damage (Player.java:1438-1441). Like vanilla's
     * own flight checks (Player.java:451,1958), a target counts as flying only while riding
     * nothing.
     *
     * <p>The spot checks are a subset of the ones vanilla makes for a respawn spot in {@code
     * DismountHelper.findSafeDismountLocation} (DismountHelper.java:80-111): no block collision, no
     * block the player type finds dangerous in it or underfoot, and inside the world border. A
     * dangerous block the requester would fall into or onto refuses the spot too ({@link
     * Landing#fallsOntoDanger}). They leave out vanilla's floor check (:87-90) and its refusal of a
     * spot in INVALID_SPAWN_INSIDE blocks (:105-107), which are the End portal and End gateway
     * (VanillaBlockTagsProvider.java:1178).
     *
     * <p>A requester who gets a seat beside the target does not fall, so only the seat has to be
     * safe, which {@link #teleport} checks.
     *
     * <p>A creative or spectator requester skips the spot checks and the drop check: the game makes
     * them invulnerable and unable to be hurt (GameType.java:68-84, Player.java:677). A requester
     * who can fly takes no fall damage (Player.java:1437-1441), so the drop check skips them too.
     * The drop check is the requester's own choice ({@link SafetyPreference#refusesDangerousDrop}),
     * and it judges the drop below the arrival spot, so a target standing over a one or two block
     * drop still passes ({@link Landing#dropHurts}).
     */
    public static Optional<String> blockedReason(final ServerPlayer from, final ServerPlayer to) {
        // Dead first: 20 ticks after death the game removes the player (LivingEntity.java:575-580).
        if (to.isDeadOrDying()) {
            return Optional.of("dead");
        }
        if (to.isRemoved()) {
            return Optional.of("not in a world");
        }
        if (to.isSpectator()) {
            return Optional.of("in spectator mode");
        }
        if (!SimpleTPAConfigManager.config().landingChecks() || from.getAbilities().invulnerable) {
            return Optional.empty();
        }
        if (!from.getAbilities().mayfly) {
            if (to.isFallFlying()) {
                return Optional.of("gliding");
            }
            if (to.getAbilities().flying && !to.isPassenger()) {
                return Optional.of("flying");
            }
        }
        final ServerLevel level = to.level();
        // The game picks the seat when they board, so teleport checks it.
        if (Landing.hasSeat(from, to)) {
            return Optional.empty();
        }
        final Optional<Vec3> destination = Landing.arrival(from, to);
        if (destination.isEmpty()
                || !Landing.isSafeSpot(level, from, destination.get())
                || !to.isPassenger()
                        && from.getType().isBlockDangerous(level.getBlockState(to.getOnPos()))) {
            return Optional.of(UNSAFE);
        }
        final AABB arrival = Landing.boxAt(from, destination.get());
        if (SafetyPreference.refusesDangerousDrop(from)
                && !from.getAbilities().mayfly
                && Landing.dropHurts(level, from, arrival)) {
            return Optional.of(
                    Landing.overVoid(level, from, arrival)
                            ? "in the air above the void"
                            : LONG_DROP);
        }
        return Optional.empty();
    }

    /** Whether {@code from} can be moved at all: alive and in a level. */
    public static boolean canBeMoved(final ServerPlayer from) {
        return !from.isDeadOrDying() && !from.isRemoved();
    }

    /**
     * Puts {@code from} on {@code to}, or in the vehicle {@code to} rides when it has a seat left.
     * False when {@code from} cannot be moved, or when that seat would hurt them: then they are
     * back where they were.
     */
    public static boolean teleport(final ServerPlayer from, final ServerPlayer to) {
        if (!canBeMoved(from)) {
            return false;
        }
        if (!arrive(from, to)) {
            return false;
        }
        if (SimpleTPAConfigManager.config().resetFall()) {
            SafeTeleport.resetFall(from);
        }
        return true;
    }

    private static boolean arrive(final ServerPlayer from, final ServerPlayer to) {
        final Entity vehicle = to.getVehicle();
        if (!Landing.hasSeat(from, to)) {
            final Vec3 arrival =
                    Landing.arrival(from, to)
                            .orElseGet(
                                    () ->
                                            new Vec3(
                                                    vehicle.getX(),
                                                    vehicle.getBoundingBox().maxY,
                                                    vehicle.getZ()));
            return move(from, to.level(), arrival, to.getYRot(), to.getXRot());
        }
        final Entity before = from.getVehicle();
        if (vehicle == before) {
            return true;
        }
        final ServerLevel level = from.level();
        final Vec3 position = from.position();
        final float yaw = from.getYRot();
        final float pitch = from.getXRot();
        // Forced, because a player who just left a vehicle may not board another for three seconds
        // (Entity.java:2521-2523, 2587).
        if (move(from, to.level(), to.position(), to.getYRot(), to.getXRot())
                && from.startRiding(vehicle, true, true)
                && (!SimpleTPAConfigManager.config().landingChecks()
                        || from.getAbilities().invulnerable
                        || Landing.isSafeSeat(from))) {
            return true;
        }
        from.stopRiding();
        move(from, level, position, yaw, pitch);
        if (before != null) {
            from.startRiding(before, true, false);
        }
        return false;
    }

    private static boolean move(
            final ServerPlayer player,
            final ServerLevel level,
            final Vec3 position,
            final float yaw,
            final float pitch) {
        return player.teleportTo(
                level, position.x, position.y, position.z, Set.of(), yaw, pitch, true);
    }

    public record DropPair(UUID fromId, UUID toId) {}

    public record TPRequest(UUID toId, String toName, UUID fromId, String fromName, long created) {
        public static TPRequest create(
                final ServerPlayer to, final ServerPlayer from, final long created) {
            return new TPRequest(
                    to.getUUID(),
                    to.getScoreboardName(),
                    from.getUUID(),
                    from.getScoreboardName(),
                    created);
        }

        public DropPair dropPair() {
            return new DropPair(this.fromId, this.toId);
        }

        public boolean matches(final UUID toId, final UUID fromId) {
            return this.toId.equals(toId) && this.fromId.equals(fromId);
        }
    }
}

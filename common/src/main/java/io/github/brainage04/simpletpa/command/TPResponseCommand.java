package io.github.brainage04.simpletpa.command;

import io.github.brainage04.brainagelib.feedback.AnswerRows;
import io.github.brainage04.simpletpa.SimpleTPA;
import io.github.brainage04.simpletpa.event.ModTickEvents;
import java.util.List;
import java.util.Optional;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

public final class TPResponseCommand {
    public enum EnumResponse {
        ACCEPT("accept", "accepted", "Accept"),
        DENY("deny", "denied", "Deny");

        private final String verb;
        private final String pastTense;
        private final String button;

        EnumResponse(final String verb, final String pastTense, final String button) {
            this.verb = verb;
            this.pastTense = pastTense;
            this.button = button;
        }

        public String command() {
            return "tp" + this.verb;
        }
    }

    private TPResponseCommand() {}

    public static int respond(final CommandSourceStack source, final EnumResponse response) {
        final ServerPlayer to = SimpleTPA.FEEDBACK.requirePlayer(source);
        if (to == null) {
            return -1;
        }

        ModTickEvents.expire(source.getServer());
        final List<TPRequestCommand.TPRequest> incoming = incoming(to);

        if (incoming.isEmpty()) {
            SimpleTPA.FEEDBACK.failure(source, "You have no incoming TP requests!");
            return -1;
        }

        if (incoming.size() > 1) {
            SimpleTPA.FEEDBACK.failure(
                    source, "You have more than 1 incoming TP request, specifically from:");
            final AnswerRows rows = AnswerRows.create();
            for (TPRequestCommand.TPRequest request : incoming) {
                rows.entry(
                        Component.literal(request.fromName()),
                        AnswerRows.Link.run(
                                response.button,
                                "/" + response.command() + " " + request.fromId(),
                                "/" + response.command() + " " + request.fromName()));
            }
            SimpleTPA.FEEDBACK.withoutPrefix().rows(source, rows);
            return -1;
        }

        return resolve(source, to, incoming.getFirst(), response);
    }

    /** {@code player} is the name or UUID of a player with a request to the source, any case. */
    public static int respond(
            final CommandSourceStack source, final String player, final EnumResponse response) {
        final ServerPlayer to = SimpleTPA.FEEDBACK.requirePlayer(source);
        if (to == null) {
            return -1;
        }

        ModTickEvents.expire(source.getServer());
        for (TPRequestCommand.TPRequest request : incoming(to)) {
            if (request.fromName().equalsIgnoreCase(player)
                    || request.fromId().toString().equalsIgnoreCase(player)) {
                return resolve(source, to, request, response);
            }
        }

        SimpleTPA.FEEDBACK.failure(source, "You do not have a TP request from %s!", player);
        return -1;
    }

    /** The names of the players with a request to the source. */
    public static List<String> senderNames(final CommandSourceStack source) {
        final ServerPlayer to = source.getPlayer();
        return to == null
                ? List.of()
                : incoming(to).stream().map(TPRequestCommand.TPRequest::fromName).toList();
    }

    private static List<TPRequestCommand.TPRequest> incoming(final ServerPlayer to) {
        return TPRequestCommand.TP_REQUESTS.stream()
                .filter(request -> request.toId().equals(to.getUUID()))
                .toList();
    }

    private static int resolve(
            final CommandSourceStack source,
            final ServerPlayer to,
            final TPRequestCommand.TPRequest request,
            final EnumResponse response) {
        final ServerPlayer from = source.getServer().getPlayerList().getPlayer(request.fromId());
        if (response == EnumResponse.ACCEPT) {
            if (from == null) {
                SimpleTPA.FEEDBACK.failure(source, "%s is not online!", request.fromName());
                return -1;
            }
            // A requester who cannot move is checked first: for a dead one the spot check answered
            // "somewhere unsafe" in a GameTest, blaming the accepting player's position.
            final Optional<String> blocked =
                    TPRequestCommand.canBeMoved(from)
                            ? TPRequestCommand.blockedReason(from, to)
                            : Optional.empty();
            if (blocked.isPresent() || !TPRequestCommand.teleport(from, to)) {
                if (TPRequestCommand.canBeMoved(from)) {
                    SimpleTPA.FEEDBACK.failure(
                            source,
                            "%s can't teleport to you while you are %s. Their TP request is still open.",
                            from.getScoreboardName(),
                            blocked.orElse(TPRequestCommand.UNSAFE));
                } else {
                    SimpleTPA.FEEDBACK.failure(
                            source,
                            "%s could not be teleported. Their TP request is still open.",
                            from.getScoreboardName());
                }
                return -1;
            }
        }
        final String fromName = from == null ? request.fromName() : from.getScoreboardName();
        tell(to, response, "You %s %s's TP request.", response.pastTense, fromName);
        if (from != null) {
            tell(
                    from,
                    response,
                    "%s %s your TP request.",
                    to.getScoreboardName(),
                    response.pastTense);
            SimpleTPA.FEEDBACK.notificationSound(from);
        }
        TPRequestCommand.DROP_WARNINGS.cancel(request.dropPair());
        TPRequestCommand.TP_REQUESTS.remove(request);
        return 1;
    }

    private static void tell(
            final ServerPlayer player,
            final EnumResponse response,
            final String message,
            final Object... arguments) {
        if (response == EnumResponse.ACCEPT) {
            SimpleTPA.FEEDBACK.success(player, message, arguments);
        } else {
            SimpleTPA.FEEDBACK.error(player, message, arguments);
        }
    }
}

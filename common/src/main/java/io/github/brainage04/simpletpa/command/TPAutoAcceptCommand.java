package io.github.brainage04.simpletpa.command;

import io.github.brainage04.brainagelib.confirmation.ConfirmationWindow;
import io.github.brainage04.simpletpa.SimpleTPA;
import io.github.brainage04.simpletpa.config.SimpleTPAConfigManager;
import io.github.brainage04.simpletpa.data.InstantTpaWhitelist;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.ChatFormatting;
import net.minecraft.SharedConstants;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

public class TPAutoAcceptCommand {
    public static final int CONFIRM_WINDOW_TICKS = 30 * SharedConstants.TICKS_PER_SECOND;
    public static final ConfirmationWindow<UUID> ACCEPT_ALL_CONFIRMATION =
            new ConfirmationWindow<>(
                    CONFIRM_WINDOW_TICKS, ConfirmationWindow.EnumBoundary.INCLUSIVE);

    public static int acceptAll(final CommandSourceStack source, final String input) {
        final ServerPlayer owner = SimpleTPA.FEEDBACK.requirePlayer(source);
        if (owner == null) {
            return -1;
        }

        final String command = input.startsWith("/") ? input.strip() : "/" + input.strip();

        if (InstantTpaWhitelist.acceptsAll(owner)) {
            InstantTpaWhitelist.setAcceptAll(owner, false);
            ACCEPT_ALL_CONFIRMATION.cancel(owner.getUUID());
            if (!InstantTpaWhitelist.save()) {
                SimpleTPA.FEEDBACK.failure(
                        source,
                        "Accept-all is off for this session, but the change could not be saved.");
                return -1;
            }
            SimpleTPA.FEEDBACK.success(
                    owner,
                    "Accept-all is now off. Only players on your auto-accept whitelist can teleport to you without asking.");
            return 1;
        }

        if (ACCEPT_ALL_CONFIRMATION.requestOrConfirm(
                        owner.getUUID(), source.getServer().getTickCount())
                == ConfirmationWindow.EnumOutcome.REQUESTED) {
            SimpleTPA.FEEDBACK.error(
                    owner,
                    SimpleTPA.lines(
                            List.of(
                                    Component.literal(
                                            "Warning: accept-all lets anyone on the server teleport to you at any time without asking."),
                                    Component.literal(
                                                    "Run %s again within %d seconds to turn it on."
                                                            .formatted(
                                                                    command,
                                                                    CONFIRM_WINDOW_TICKS
                                                                            / SharedConstants
                                                                                    .TICKS_PER_SECOND))
                                            .withStyle(ChatFormatting.YELLOW))));
            return 1;
        }

        InstantTpaWhitelist.setAcceptAll(owner, true);
        final boolean saved = InstantTpaWhitelist.save();
        final List<Component> answer = new ArrayList<>();
        answer.add(
                Component.literal(
                        (saved
                                        ? "Accept-all is now on. Anyone on the server can teleport to you without asking. Run %s again to turn it off."
                                        : "Accept-all is on for this session, but the change could not be saved. Run %s again to turn it off.")
                                .formatted(command)));
        if (!SimpleTPAConfigManager.autoAccept()) {
            answer.add(
                    Component.literal(
                                    "It has no effect while auto-accept is turned off on this server.")
                            .withStyle(ChatFormatting.YELLOW));
        }
        if (saved) {
            SimpleTPA.FEEDBACK.success(owner, SimpleTPA.lines(answer));
        } else {
            SimpleTPA.FEEDBACK.failure(source, SimpleTPA.lines(answer));
        }

        return saved ? 1 : -1;
    }

    public static int list(final CommandSourceStack source) {
        final ServerPlayer player = SimpleTPA.FEEDBACK.requirePlayer(source);
        if (player == null) {
            return -1;
        }

        final List<Component> lines = new ArrayList<>();
        lines.add(
                Component.literal(
                        InstantTpaWhitelist.acceptsAll(player)
                                ? "Accept-all is on: anyone on the server can teleport to you without asking."
                                : "Accept-all is off."));
        final List<String> allowedPlayers = InstantTpaWhitelist.list(player);
        lines.add(
                Component.literal(
                        allowedPlayers.isEmpty()
                                ? "Your auto-accept whitelist is empty."
                                : "Your auto-accept whitelist:"));
        allowedPlayers.forEach(allowed -> lines.add(Component.literal("- " + allowed)));
        SimpleTPA.FEEDBACK.neutral(player, SimpleTPA.lines(lines));
        return 1;
    }

    public static int add(final CommandSourceStack source, final ServerPlayer requester) {
        final ServerPlayer owner = SimpleTPA.FEEDBACK.requirePlayer(source);
        if (owner == null) {
            return -1;
        }

        if (owner.equals(requester)) {
            SimpleTPA.FEEDBACK.failure(
                    source, "You cannot add yourself to your auto-accept whitelist.");
            return -1;
        }

        final boolean added = InstantTpaWhitelist.add(owner, requester);
        final boolean saved = InstantTpaWhitelist.save();

        if (added && !saved) {
            SimpleTPA.FEEDBACK.failure(
                    source,
                    "%s can instantly teleport to you for this session, but your auto-accept whitelist could not be saved.",
                    requester.getScoreboardName());
            return -1;
        } else if (added) {
            SimpleTPA.FEEDBACK.success(
                    owner,
                    "%s can now instantly teleport to you when the server allows it.",
                    requester.getScoreboardName());
        } else {
            SimpleTPA.FEEDBACK.neutral(
                    owner,
                    "%s is already on your auto-accept whitelist.",
                    requester.getScoreboardName());
        }

        return 1;
    }

    /**
     * {@code player} is the name of an online player, or a name or UUID on the owner's whitelist,
     * so offline players can be removed. An online player is matched first: after renames, an
     * offline player's entry can still be stored under the name an online player has now. A stored
     * name that two entries share removes neither, and the reply names their UUIDs.
     */
    public static int remove(final CommandSourceStack source, final String player) {
        final ServerPlayer owner = SimpleTPA.FEEDBACK.requirePlayer(source);
        if (owner == null) {
            return -1;
        }

        final ServerPlayer online = source.getServer().getPlayerList().getPlayerByName(player);
        Optional<String> removed =
                online == null
                        ? Optional.empty()
                        : InstantTpaWhitelist.remove(owner, online.getUUID());
        if (removed.isEmpty()) {
            final List<UUID> matches = InstantTpaWhitelist.find(owner, player);
            if (matches.size() > 1) {
                SimpleTPA.FEEDBACK.failure(
                        source,
                        "%s matches more than one player on your auto-accept whitelist: %s. Remove one by UUID.",
                        player,
                        matches.stream().map(UUID::toString).collect(Collectors.joining(", ")));
                return -1;
            }
            if (matches.size() == 1) {
                removed = InstantTpaWhitelist.remove(owner, matches.getFirst());
            }
        }

        if (removed.isEmpty()) {
            SimpleTPA.FEEDBACK.failure(source, "%s is not on your auto-accept whitelist.", player);
            return -1;
        }

        if (!InstantTpaWhitelist.save()) {
            SimpleTPA.FEEDBACK.failure(
                    source,
                    "%s was removed from your auto-accept whitelist for this session, but the change could not be saved.",
                    removed.get());
            return -1;
        }
        SimpleTPA.FEEDBACK.success(
                owner, "%s was removed from your auto-accept whitelist.", removed.get());
        return 1;
    }

    public static int clear(final CommandSourceStack source) {
        final ServerPlayer owner = SimpleTPA.FEEDBACK.requirePlayer(source);
        if (owner == null) {
            return -1;
        }

        if (InstantTpaWhitelist.clear(owner)) {
            if (!InstantTpaWhitelist.save()) {
                SimpleTPA.FEEDBACK.failure(
                        source,
                        "Your auto-accept whitelist has been cleared for this session, but the change could not be saved.");
                return -1;
            }
            SimpleTPA.FEEDBACK.success(owner, "Your auto-accept whitelist has been cleared.");
        } else {
            SimpleTPA.FEEDBACK.neutral(owner, "Your auto-accept whitelist is already empty.");
        }

        return 1;
    }
}

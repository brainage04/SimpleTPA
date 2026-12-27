package io.github.brainage04.simpletpa.command;

import io.github.brainage04.simpletpa.SimpleTPA;
import io.github.brainage04.simpletpa.config.SimpleTPAConfigManager;
import io.github.brainage04.simpletpa.data.SafetyPreference;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;

/** The requester's own choice of whether a long drop below the target stops their TP request. */
public class TPSafetyCommand {
    public static int show(final CommandSourceStack source) {
        final ServerPlayer player = SimpleTPA.FEEDBACK.requirePlayer(source);
        if (player == null) {
            return -1;
        }
        return show(player);
    }

    private static int show(final ServerPlayer player) {
        if (!SimpleTPAConfigManager.config().landingChecks()) {
            SimpleTPA.FEEDBACK.success(player, "This server has turned off landing checks.");
            return 1;
        }
        SimpleTPA.FEEDBACK.neutral(
                player,
                "Your TP requests %s while the player you teleport to is in the air above a long drop.",
                SafetyPreference.refusesDangerousDrop(player) ? "wait" : "do not wait");
        return 1;
    }

    public static int set(final CommandSourceStack source, final boolean refuses) {
        final ServerPlayer player = SimpleTPA.FEEDBACK.requirePlayer(source);
        if (player == null) {
            return -1;
        }

        if (!SafetyPreference.setRefusesDangerousDrop(player, refuses)) {
            return show(player);
        }

        final boolean checks = SimpleTPAConfigManager.config().landingChecks();
        if (!SafetyPreference.save()) {
            SimpleTPA.FEEDBACK.failure(
                    source,
                    !checks
                            ? "This server has turned off landing checks. Your choice could not be saved."
                            : refuses
                                    ? "Your TP requests wait for this session, but your choice could not be saved."
                                    : "Your TP requests go through for this session, but your choice could not be saved.");
            return -1;
        }
        SimpleTPA.FEEDBACK.success(
                player,
                !checks
                        ? "Your choice is saved. This server has turned off landing checks."
                        : refuses
                                ? "Your TP requests wait while the player you teleport to is in the air above a long drop."
                                : "Your TP requests go through while the player you teleport to is in the air above a long drop, so you will fall when you arrive.");
        return 1;
    }
}

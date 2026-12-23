package io.github.brainage04.simpletpa.command;

import static net.minecraft.commands.Commands.literal;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.github.brainage04.simpletpa.SimpleTPA;
import io.github.brainage04.simpletpa.config.EnumReloadResult;
import io.github.brainage04.simpletpa.config.SimpleTPAConfig;
import io.github.brainage04.simpletpa.config.SimpleTPAConfigManager;
import io.github.brainage04.simpletpa.data.InstantTpaWhitelist;
import io.github.brainage04.simpletpa.data.SafetyPreference;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;

public final class SimpleTPAConfigCommand {
    private static final String STATUS = "status";

    private SimpleTPAConfigCommand() {}

    public static LiteralArgumentBuilder<CommandSourceStack> node() {
        return literal("config")
                .requires(SimpleTPAConfigCommand::canConfigure)
                .executes(context -> showAll(context.getSource()))
                .then(literal(STATUS).executes(context -> showAll(context.getSource())))
                .then(
                        literal(SimpleTPAConfig.AUTO_ACCEPT_KEY)
                                .executes(context -> showAutoAccept(context.getSource()))
                                .then(
                                        literal(STATUS)
                                                .executes(
                                                        context ->
                                                                showAutoAccept(
                                                                        context.getSource())))
                                .then(
                                        literal("enable")
                                                .executes(
                                                        context ->
                                                                setAutoAccept(
                                                                        context.getSource(), true)))
                                .then(
                                        literal("disable")
                                                .executes(
                                                        context ->
                                                                setAutoAccept(
                                                                        context.getSource(),
                                                                        false)))
                                .then(
                                        literal("toggle")
                                                .executes(
                                                        context ->
                                                                setAutoAccept(
                                                                        context.getSource(),
                                                                        !SimpleTPAConfigManager
                                                                                .autoAccept()))))
                .then(literal("reload").executes(context -> reload(context.getSource())));
    }

    private static boolean canConfigure(final CommandSourceStack source) {
        if (Commands.LEVEL_ADMINS.check(source.permissions())) {
            return true;
        }
        final ServerPlayer player = source.getPlayer();
        // /execute as changes the entity, not the sender (CommandSourceStack.java:149-176).
        return player != null
                && !source.isSilent()
                && source.getServer().isSingleplayerOwner(player.nameAndId())
                && source.withSource(player.commandSource()) == source;
    }

    private static int showAll(final CommandSourceStack source) {
        return SimpleTPA.FEEDBACK.neutral(
                source,
                "%s: %s",
                SimpleTPAConfig.AUTO_ACCEPT_KEY,
                state(SimpleTPAConfigManager.autoAccept()));
    }

    private static int showAutoAccept(final CommandSourceStack source) {
        return SimpleTPA.FEEDBACK.neutral(
                source,
                "%s is %s.",
                SimpleTPAConfig.AUTO_ACCEPT_KEY,
                state(SimpleTPAConfigManager.autoAccept()));
    }

    private static int setAutoAccept(final CommandSourceStack source, final boolean enabled) {
        if (!SimpleTPAConfigManager.setAutoAccept(enabled)) {
            return SimpleTPA.FEEDBACK.failure(
                    source,
                    "%s is %s for this session, but %s could not be saved.",
                    SimpleTPAConfig.AUTO_ACCEPT_KEY,
                    state(enabled),
                    SimpleTPAConfigManager.FILE_NAME);
        }
        return SimpleTPA.FEEDBACK.success(
                source, "%s is now %s.", true, SimpleTPAConfig.AUTO_ACCEPT_KEY, state(enabled));
    }

    private static int reload(final CommandSourceStack source) {
        return Math.min(
                reloaded(source, SimpleTPAConfigManager.FILE_NAME, SimpleTPAConfigManager.reload()),
                Math.min(
                        reloaded(source, SafetyPreference.FILE_NAME, SafetyPreference.reload()),
                        reloaded(
                                source,
                                InstantTpaWhitelist.FILE_NAME,
                                InstantTpaWhitelist.reload())));
    }

    private static int reloaded(
            final CommandSourceStack source, final String fileName, final EnumReloadResult result) {
        return switch (result) {
            case LOADED -> SimpleTPA.FEEDBACK.success(source, "Reloaded %s.", false, fileName);
            case RECREATED ->
                    SimpleTPA.FEEDBACK.success(
                            source, "%s was missing and has been recreated.", false, fileName);
            case FAILED ->
                    SimpleTPA.FEEDBACK.failure(
                            source,
                            "Could not reload %s. The current values were kept and the file is not saved until a reload succeeds.",
                            fileName);
        };
    }

    private static String state(final boolean enabled) {
        return enabled ? "enabled" : "disabled";
    }
}

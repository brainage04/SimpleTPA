package io.github.brainage04.simpletpa.command;

import static net.minecraft.commands.Commands.literal;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.github.brainage04.brainagelib.feedback.AnswerRows;
import io.github.brainage04.simpletpa.SimpleTPA;
import io.github.brainage04.simpletpa.config.EnumReloadResult;
import io.github.brainage04.simpletpa.config.SimpleTPAConfig;
import io.github.brainage04.simpletpa.config.SimpleTPAConfigManager;
import io.github.brainage04.simpletpa.data.InstantTpaWhitelist;
import io.github.brainage04.simpletpa.data.SafetyPreference;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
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
                                .executes(context -> showAll(context.getSource()))
                                .then(
                                        literal(STATUS)
                                                .executes(
                                                        context ->
                                                                showAll(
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

    /**
     * Operators from level 2 and the owner of a single-player world, when they type the command
     * themselves, and the console. Functions run silently (FunctionCommand.java:106-108), command
     * blocks at level 2 (CommandBlockEntity.java:50), and /execute as changes the entity, not the
     * sender (CommandSourceStack.java:149-176).
     */
    private static boolean canConfigure(final CommandSourceStack source) {
        if (source.isSilent()) {
            return false;
        }
        final ServerPlayer player = source.getPlayer();
        if (player == null) {
            // A function is compiled without a server, at the level that server.properties gives
            // functions, which can be the console's (ServerFunctionLibrary.java:84).
            return source.getServer() != null && Commands.LEVEL_OWNERS.check(source.permissions());
        }
        return source.withSource(player.commandSource()) == source
                && (Commands.LEVEL_GAMEMASTERS.check(source.permissions())
                        || source.getServer().isSingleplayerOwner(player.nameAndId()));
    }

    private static int showAll(final CommandSourceStack source) {
        return SimpleTPA.FEEDBACK.rows(
                source,
                AnswerRows.create()
                        .row(
                                AnswerRows.Cell.onOff(
                                                SimpleTPAConfig.autoAcceptName(),
                                                SimpleTPAConfigManager.autoAccept())
                                        .command(
                                                "/simpletpa config "
                                                        + SimpleTPAConfig.AUTO_ACCEPT_KEY
                                                        + " ")));
    }

    private static int setAutoAccept(final CommandSourceStack source, final boolean enabled) {
        final MutableComponent name = SimpleTPAConfig.autoAcceptName();
        if (!SimpleTPAConfigManager.setAutoAccept(enabled)) {
            return SimpleTPA.FEEDBACK.failure(
                    source,
                    name.append(
                            " is %s for this session, but %s could not be saved."
                                    .formatted(state(enabled), SimpleTPAConfigManager.FILE_NAME)));
        }
        return SimpleTPA.FEEDBACK.success(
                source, name.append(" is now " + state(enabled) + "."), true);
    }

    private static int reload(final CommandSourceStack source) {
        final Map<String, EnumReloadResult> results = new LinkedHashMap<>();
        results.put(SimpleTPAConfigManager.FILE_NAME, SimpleTPAConfigManager.reload());
        results.put(SafetyPreference.FILE_NAME, SafetyPreference.reload());
        results.put(InstantTpaWhitelist.FILE_NAME, InstantTpaWhitelist.reload());
        final List<Component> lines = new ArrayList<>();
        results.forEach((fileName, result) -> lines.add(reloaded(fileName, result)));
        return results.containsValue(EnumReloadResult.FAILED)
                ? SimpleTPA.FEEDBACK.failure(source, SimpleTPA.lines(lines))
                : SimpleTPA.FEEDBACK.success(source, SimpleTPA.lines(lines), false);
    }

    private static Component reloaded(final String fileName, final EnumReloadResult result) {
        return switch (result) {
            case LOADED ->
                    Component.literal("Reloaded " + fileName + ".").withStyle(ChatFormatting.GREEN);
            case RECREATED ->
                    Component.literal(fileName + " was missing and has been recreated.")
                            .withStyle(ChatFormatting.GREEN);
            case FAILED ->
                    Component.literal(
                                    "Could not reload %s. The current values were kept and the file is not saved until a reload succeeds."
                                            .formatted(fileName))
                            .withStyle(ChatFormatting.RED);
        };
    }

    private static String state(final boolean enabled) {
        return enabled ? "enabled" : "disabled";
    }
}

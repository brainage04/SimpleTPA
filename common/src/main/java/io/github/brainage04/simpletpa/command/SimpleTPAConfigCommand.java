package io.github.brainage04.simpletpa.command;

import static net.minecraft.commands.Commands.literal;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.github.brainage04.brainagelib.feedback.AnswerRows;
import io.github.brainage04.brainagelib.feedback.ModFeedback;
import io.github.brainage04.simpletpa.SimpleTPA;
import io.github.brainage04.simpletpa.config.EnumReloadResult;
import io.github.brainage04.simpletpa.config.SimpleTPAConfig;
import io.github.brainage04.simpletpa.config.SimpleTPAConfigManager;
import io.github.brainage04.simpletpa.data.InstantTpaWhitelist;
import io.github.brainage04.simpletpa.data.SafetyPreference;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;

public final class SimpleTPAConfigCommand {
    private static final String STATUS = "status";

    private SimpleTPAConfigCommand() {}

    public static LiteralArgumentBuilder<CommandSourceStack> node() {
        final LiteralArgumentBuilder<CommandSourceStack> config =
                literal("config")
                        .requires(SimpleTPAConfigCommand::canConfigure)
                        .executes(context -> showAll(context.getSource()))
                        .then(literal(STATUS).executes(context -> showAll(context.getSource())))
                        .then(literal("reload").executes(context -> reload(context.getSource())));
        for (final SimpleTPAConfig.Setting setting : SimpleTPAConfig.SETTINGS) {
            config.then(
                    literal(setting.key())
                            .executes(context -> showAll(context.getSource()))
                            .then(literal(STATUS).executes(context -> showAll(context.getSource())))
                            .then(
                                    literal("enable")
                                            .executes(
                                                    context ->
                                                            set(
                                                                    context.getSource(),
                                                                    setting,
                                                                    true)))
                            .then(
                                    literal("disable")
                                            .executes(
                                                    context ->
                                                            set(
                                                                    context.getSource(),
                                                                    setting,
                                                                    false)))
                            .then(
                                    literal("toggle")
                                            .executes(
                                                    context ->
                                                            set(
                                                                    context.getSource(),
                                                                    setting,
                                                                    !setting.enabled()))));
        }
        return config;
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
        final AnswerRows rows = AnswerRows.create();
        for (final SimpleTPAConfig.Setting setting : SimpleTPAConfig.SETTINGS) {
            rows.row(
                    AnswerRows.Cell.onOff(setting.displayName(), setting.enabled())
                            .command("/simpletpa config " + setting.key() + " "));
        }
        return SimpleTPA.FEEDBACK.rows(source, rows);
    }

    private static int set(
            final CommandSourceStack source,
            final SimpleTPAConfig.Setting setting,
            final boolean enabled) {
        final MutableComponent name = setting.displayName();
        if (!SimpleTPAConfigManager.set(setting, enabled)) {
            return SimpleTPA.FEEDBACK.failure(
                    source,
                    name.append(" is ")
                            .append(AnswerRows.onOff(enabled))
                            .append(
                                    " for this session, but %s could not be saved."
                                            .formatted(SimpleTPAConfigManager.FILE_NAME)));
        }
        return SimpleTPA.FEEDBACK.success(source, AnswerRows.nowOnOff(name, enabled), true);
    }

    private static int reload(final CommandSourceStack source) {
        final Map<String, EnumReloadResult> results = new LinkedHashMap<>();
        results.put(SimpleTPAConfigManager.FILE_NAME, SimpleTPAConfigManager.reload());
        results.put(SafetyPreference.FILE_NAME, SafetyPreference.reload());
        results.put(InstantTpaWhitelist.FILE_NAME, InstantTpaWhitelist.reload());
        ModFeedback line = SimpleTPA.FEEDBACK;
        for (Map.Entry<String, EnumReloadResult> entry : results.entrySet()) {
            final String fileName = entry.getKey();
            switch (entry.getValue()) {
                case LOADED -> line.success(source, "Reloaded %s.", false, fileName);
                case RECREATED ->
                        line.success(
                                source, "%s was missing and has been recreated.", false, fileName);
                case FAILED ->
                        line.failure(
                                source,
                                "Could not reload %s. The current values were kept and the file is not saved until a reload succeeds.",
                                fileName);
            }
            line = line.withoutPrefix();
        }
        return results.containsValue(EnumReloadResult.FAILED) ? 0 : 1;
    }
}

package io.github.brainage04.simpletpa.command;

import static net.minecraft.commands.Commands.literal;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.brainage04.brainagelib.command.ConfigCommand;
import io.github.brainage04.brainagelib.feedback.AnswerRows;
import io.github.brainage04.brainagelib.feedback.ModFeedback;
import io.github.brainage04.brainagelib.platform.IServerPlatform;
import io.github.brainage04.simpletpa.SimpleTPA;
import io.github.brainage04.simpletpa.config.EnumReloadResult;
import io.github.brainage04.simpletpa.config.SimpleTPAConfig;
import io.github.brainage04.simpletpa.config.SimpleTPAConfigManager;
import io.github.brainage04.simpletpa.data.InstantTpaWhitelist;
import io.github.brainage04.simpletpa.data.SafetyPreference;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.MutableComponent;

public final class SimpleTPAConfigCommand {
    private static final String STATUS = "status";

    private SimpleTPAConfigCommand() {}

    public static LiteralArgumentBuilder<CommandSourceStack> node() {
        final LiteralArgumentBuilder<CommandSourceStack> config =
                literal("config")
                        .requires(IServerPlatform.get().settingsPermission())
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

    private static void requireAllowed(final CommandSourceStack source)
            throws CommandSyntaxException {
        if (!ConfigCommand.mayChangeSettings(source)) {
            throw CommandSyntaxException.BUILT_IN_EXCEPTIONS.dispatcherUnknownCommand().create();
        }
    }

    private static int showAll(final CommandSourceStack source) throws CommandSyntaxException {
        requireAllowed(source);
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
            final boolean enabled)
            throws CommandSyntaxException {
        requireAllowed(source);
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

    private static int reload(final CommandSourceStack source) throws CommandSyntaxException {
        requireAllowed(source);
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

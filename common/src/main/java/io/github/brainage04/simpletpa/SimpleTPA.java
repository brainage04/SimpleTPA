package io.github.brainage04.simpletpa;

import io.github.brainage04.brainagelib.feedback.AnswerRows;
import io.github.brainage04.brainagelib.feedback.ModFeedback;
import io.github.brainage04.brainagelib.help.ServerModHelpEntry;
import io.github.brainage04.brainagelib.help.ServerModHelpRegistry;
import io.github.brainage04.simpletpa.command.TPAutoAcceptCommand;
import io.github.brainage04.simpletpa.command.TPRequestCommand;
import io.github.brainage04.simpletpa.command.core.ModCommands;
import io.github.brainage04.simpletpa.config.SimpleTPAConfigManager;
import io.github.brainage04.simpletpa.data.InstantTpaWhitelist;
import io.github.brainage04.simpletpa.data.SafetyPreference;
import io.github.brainage04.simpletpa.event.ModTickEvents;
import io.github.brainage04.simpletpa.platform.IServerPlatform;
import java.nio.file.Path;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class SimpleTPA {
    public static final String MOD_ID = "simpletpa";
    public static final String MOD_NAME = "SimpleTPA";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    public static final ModFeedback FEEDBACK = ModFeedback.create(MOD_NAME);

    private SimpleTPA() {}

    /** One line of an answer of several lines, in the colour of {@link AnswerRows#text}. */
    public static Component sentence(final String text) {
        return Component.empty().append(Component.literal(text).withStyle(ChatFormatting.WHITE));
    }

    public static void initialize(final IServerPlatform platform) {
        LOGGER.info("{} initializing on {}...", MOD_NAME, platform.loaderName());
        final Path configDirectory = platform.configDirectory();
        SimpleTPAConfigManager.initialize(configDirectory);
        platform.registerCommands(ModCommands::register);
        platform.registerEndServerTick(ModTickEvents::onEndServerTick);
        platform.registerServerStarted(
                server ->
                        InstantTpaWhitelist.load(
                                configDirectory.resolve(InstantTpaWhitelist.FILE_NAME)));
        platform.registerServerStarted(
                server ->
                        SafetyPreference.load(configDirectory.resolve(SafetyPreference.FILE_NAME)));
        platform.registerPlayerJoin(InstantTpaWhitelist::refreshName);
        platform.registerServerStopping(
                server -> {
                    try {
                        InstantTpaWhitelist.save();
                        SafetyPreference.save();
                    } finally {
                        InstantTpaWhitelist.unload();
                        SafetyPreference.unload();
                        TPRequestCommand.TP_REQUESTS.clear();
                        TPAutoAcceptCommand.ACCEPT_ALL_CONFIRMATION.clear();
                    }
                });
        ServerModHelpRegistry.register(
                new ServerModHelpEntry(
                        MOD_ID,
                        MOD_NAME,
                        "Adds player-to-player teleport requests with persistent automatic-approval lists.",
                        "/simpletpa help",
                        "/simpletpa config"));
        LOGGER.info("{} initialized.", MOD_NAME);
    }
}

package io.github.brainage04.simpletpa;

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
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class SimpleTPA {
    public static final String MOD_ID = "simpletpa";
    public static final String MOD_NAME = "SimpleTPA";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    public static final ModFeedback FEEDBACK = ModFeedback.create(MOD_NAME);

    private SimpleTPA() {}

    /**
     * The source whose answers {@code player} reads, also when someone else runs the command for
     * them with {@code /execute as}. The click stays with whoever runs it.
     */
    public static CommandSourceStack answering(
            final CommandSourceStack source, final ServerPlayer player) {
        return source.withSource(player.commandSource()) == source
                ? source
                : source.withSource(new Recipient(player));
    }

    private record Recipient(ServerPlayer player) implements CommandSource {
        @Override
        public void sendSystemMessage(final Component message) {
            this.player.sendSystemMessage(message);
        }

        @Override
        public boolean acceptsSuccess() {
            return true;
        }

        @Override
        public boolean acceptsFailure() {
            return true;
        }

        @Override
        public boolean shouldInformAdmins() {
            return false;
        }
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
                        TPRequestCommand.DROP_WARNINGS.clear();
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

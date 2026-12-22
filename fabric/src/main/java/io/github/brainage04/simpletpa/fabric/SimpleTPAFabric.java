package io.github.brainage04.simpletpa.fabric;

import com.mojang.brigadier.CommandDispatcher;
import io.github.brainage04.simpletpa.SimpleTPA;
import io.github.brainage04.simpletpa.platform.IServerPlatform;
import java.nio.file.Path;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

public final class SimpleTPAFabric implements ModInitializer, IServerPlatform {
    @Override
    public void onInitialize() {
        SimpleTPA.initialize(this);
    }

    @Override
    public String loaderName() {
        return "Fabric";
    }

    @Override
    public Path configDirectory() {
        return FabricLoader.getInstance().getConfigDir();
    }

    @Override
    public void registerCommands(
            final java.util.function.Consumer<CommandDispatcher<CommandSourceStack>> registration) {
        CommandRegistrationCallback.EVENT.register(
                (dispatcher, registryAccess, environment) -> registration.accept(dispatcher));
    }

    @Override
    public void registerEndServerTick(final java.util.function.Consumer<MinecraftServer> callback) {
        ServerTickEvents.END_SERVER_TICK.register(callback::accept);
    }

    @Override
    public void registerServerStarted(final java.util.function.Consumer<MinecraftServer> callback) {
        ServerLifecycleEvents.SERVER_STARTED.register(callback::accept);
    }

    @Override
    public void registerServerStopping(
            final java.util.function.Consumer<MinecraftServer> callback) {
        ServerLifecycleEvents.SERVER_STOPPING.register(callback::accept);
    }

    @Override
    public void registerPlayerJoin(final java.util.function.Consumer<ServerPlayer> callback) {
        ServerPlayConnectionEvents.JOIN.register(
                (handler, sender, server) -> callback.accept(handler.getPlayer()));
    }
}

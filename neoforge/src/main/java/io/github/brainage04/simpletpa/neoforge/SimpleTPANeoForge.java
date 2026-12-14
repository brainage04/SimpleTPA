package io.github.brainage04.simpletpa.neoforge;

import com.mojang.brigadier.CommandDispatcher;
import io.github.brainage04.simpletpa.SimpleTPA;
import io.github.brainage04.simpletpa.platform.IServerPlatform;
import java.nio.file.Path;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@Mod(SimpleTPA.MOD_ID)
public final class SimpleTPANeoForge implements IServerPlatform {
    public SimpleTPANeoForge(final IEventBus modEventBus) {
        modEventBus.addListener((FMLCommonSetupEvent event) -> SimpleTPA.initialize(this));
    }

    @Override
    public String loaderName() {
        return "NeoForge";
    }

    @Override
    public Path configDirectory() {
        return FMLPaths.CONFIGDIR.get();
    }

    @Override
    public void registerCommands(
            final java.util.function.Consumer<CommandDispatcher<CommandSourceStack>> registration) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(
                (RegisterCommandsEvent event) -> registration.accept(event.getDispatcher()));
    }

    @Override
    public void registerEndServerTick(final java.util.function.Consumer<MinecraftServer> callback) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(
                (ServerTickEvent.Post event) -> callback.accept(event.getServer()));
    }

    @Override
    public void registerServerStarted(final java.util.function.Consumer<MinecraftServer> callback) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(
                (ServerStartedEvent event) -> callback.accept(event.getServer()));
    }

    @Override
    public void registerServerStopping(
            final java.util.function.Consumer<MinecraftServer> callback) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(
                (ServerStoppingEvent event) -> callback.accept(event.getServer()));
    }

    @Override
    public void registerPlayerJoin(final java.util.function.Consumer<ServerPlayer> callback) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(
                (PlayerEvent.PlayerLoggedInEvent event) -> {
                    if (event.getEntity() instanceof ServerPlayer player) {
                        callback.accept(player);
                    }
                });
    }
}

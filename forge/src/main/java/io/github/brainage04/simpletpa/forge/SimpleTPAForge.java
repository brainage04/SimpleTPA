package io.github.brainage04.simpletpa.forge;

import com.mojang.brigadier.CommandDispatcher;
import io.github.brainage04.simpletpa.SimpleTPA;
import io.github.brainage04.simpletpa.platform.IServerPlatform;
import java.nio.file.Path;
import java.util.function.Consumer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLPaths;

@Mod(SimpleTPA.MOD_ID)
public final class SimpleTPAForge implements IServerPlatform {
    public SimpleTPAForge(final FMLJavaModLoadingContext context) {
        FMLCommonSetupEvent.getBus(context.getModBusGroup())
                .addListener(event -> SimpleTPA.initialize(this));
    }

    @Override
    public String loaderName() {
        return "Forge";
    }

    @Override
    public Path configDirectory() {
        return FMLPaths.CONFIGDIR.get();
    }

    @Override
    public void registerCommands(
            final Consumer<CommandDispatcher<CommandSourceStack>> registration) {
        RegisterCommandsEvent.BUS.addListener(event -> registration.accept(event.getDispatcher()));
    }

    @Override
    public void registerEndServerTick(final Consumer<MinecraftServer> callback) {
        TickEvent.ServerTickEvent.Post.BUS.addListener(event -> callback.accept(event.server()));
    }

    @Override
    public void registerServerStarted(final Consumer<MinecraftServer> callback) {
        ServerStartedEvent.BUS.addListener(event -> callback.accept(event.getServer()));
    }

    @Override
    public void registerServerStopping(final Consumer<MinecraftServer> callback) {
        ServerStoppingEvent.BUS.addListener(event -> callback.accept(event.getServer()));
    }

    @Override
    public void registerPlayerJoin(final Consumer<ServerPlayer> callback) {
        PlayerEvent.PlayerLoggedInEvent.BUS.addListener(
                event -> {
                    if (event.getEntity() instanceof ServerPlayer player) {
                        callback.accept(player);
                    }
                });
    }
}

package io.github.brainage04.simpletpa.neoforge;

import com.mojang.brigadier.CommandDispatcher;
import io.github.brainage04.simpletpa.SimpleTPA;
import io.github.brainage04.simpletpa.platform.IServerPlatform;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRuleCategory;
import net.minecraft.world.level.gamerules.GameRuleType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(SimpleTPA.MOD_ID)
public final class SimpleTPANeoForge implements IServerPlatform {
    private static final DeferredRegister<GameRule<?>> GAME_RULES =
            DeferredRegister.create(Registries.GAME_RULE, SimpleTPA.MOD_ID);
    private static final DeferredHolder<GameRule<?>, GameRule<Boolean>> AUTO_ACCEPT =
            GAME_RULES.register(
                    "auto_accept",
                    () ->
                            new GameRule<>(
                                    GameRuleCategory.PLAYER,
                                    GameRuleType.BOOL,
                                    com.mojang.brigadier.arguments.BoolArgumentType.bool(),
                                    (visitor, rule) -> visitor.visitBoolean(rule),
                                    com.mojang.serialization.Codec.BOOL,
                                    value -> value ? 1 : 0,
                                    true,
                                    FeatureFlagSet.of()));

    public SimpleTPANeoForge(final IEventBus modEventBus) {
        GAME_RULES.register(modEventBus);
        modEventBus.addListener((FMLCommonSetupEvent event) -> SimpleTPA.initialize(this));
    }

    @Override
    public String loaderName() {
        return "NeoForge";
    }

    @Override
    public GameRule<Boolean> registerAutoAcceptGameRule() {
        return AUTO_ACCEPT.get();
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
    public void registerServerStarting(
            final java.util.function.Consumer<MinecraftServer> callback) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(
                (ServerAboutToStartEvent event) -> callback.accept(event.getServer()));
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

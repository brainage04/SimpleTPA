package io.github.brainage04.simpletpa;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.brainage04.brainagelib.gametest.CommandAnswers;
import io.github.brainage04.brainagelib.gametest.GameTestPlayer;
import io.github.brainage04.brainagelib.mixin.ParseBoxResultAccessMixin;
import io.github.brainage04.minecraftmodconventions.GameTestRecorderEnvironment;
import io.github.brainage04.simpletpa.data.InstantTpaWhitelist;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.ParseContext;
import net.minecraft.commands.arguments.ValidationWrapper;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.commands.FunctionCommand;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.happyghast.HappyGhast;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.CommandBlockEntity;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

/**
 * Runs the showcase film and checks that clicking [ACCEPT] in a real client's chat teleports. The
 * client sends a clicked command only when it parses there, also without permissions, and shows a
 * confirmation screen otherwise (ClientPacketListener.verifyCommand, client
 * ClientPacketListener.java:2703-2719); a server GameTest cannot reach that.
 */
@SuppressWarnings("UnstableApiUsage") // Fabric's client GameTest API is experimental
public final class SimpleTPAClientGameTest implements FabricClientGameTest {
    private static void checkConfigAccess(final MinecraftServer server) {
        server.getWorldData().setAllowCommands(false);
        final ServerPlayer owner = server.getPlayerList().getPlayers().getFirst();
        final ServerPlayer guest =
                new ServerPlayer(
                        server,
                        owner.level(),
                        new GameProfile(UUID.randomUUID(), "LanGuest"),
                        owner.clientInformation());
        final CommandSourceStack block =
                new CommandBlockEntity(BlockPos.ZERO, Blocks.COMMAND_BLOCK.defaultBlockState())
                        .getCommandBlock()
                        .createCommandSourceStack(owner.level(), CommandSource.NULL);
        checkConfig(server, owner.createCommandSourceStack(), true, "owner with cheats off");
        checkConfig(server, guest.createCommandSourceStack(), false, "LAN guest");
        checkConfig(server, block, false, "command block");
        checkConfig(server, block.withEntity(owner), false, "command block executing as owner");
        checkConfig(
                server,
                server.getFunctions().getGameLoopSender().withEntity(owner),
                false,
                "function");
        checkConfig(
                server,
                FunctionCommand.modifySenderForExecution(owner.createCommandSourceStack()),
                false,
                "function called by owner");
        final CommandSourceStack operator =
                guest.createCommandSourceStack().withPermission(LevelBasedPermissionSet.GAMEMASTER);
        checkConfig(server, operator, true, "level 2 operator");
        checkConfig(
                server,
                guest.createCommandSourceStack().withPermission(LevelBasedPermissionSet.MODERATOR),
                false,
                "level 1 operator");
        checkConfig(
                server,
                FunctionCommand.modifySenderForExecution(operator),
                false,
                "function called by operator");
        checkConfig(server, server.createCommandSourceStack(), true, "console");
        checkConfig(
                server,
                new CommandSourceStack(
                        CommandSource.NULL,
                        Vec3.ZERO,
                        Vec2.ZERO,
                        null,
                        LevelBasedPermissionSet.OWNER,
                        Component.empty(),
                        null),
                false,
                "function compiled at the console's level");
        checkConfigRuns(server, owner);
    }

    /** Runs the command for the sources that have a chat to answer in. */
    private static void checkConfigRuns(final MinecraftServer server, final ServerPlayer owner) {
        for (CommandSourceStack source :
                List.of(owner.createCommandSourceStack(), server.createCommandSourceStack())) {
            try {
                if (CommandAnswers.execute(source, "simpletpa config status") != 1) {
                    throw new AssertionError(source.getTextName() + " got no config status");
                }
            } catch (final CommandSyntaxException denied) {
                throw new AssertionError(source.getTextName() + " could not use config", denied);
            }
        }
    }

    /** Parses the whole command, which stops at a part that {@code source} may not use. */
    private static void checkConfig(
            final MinecraftServer server,
            final CommandSourceStack source,
            final boolean allowed,
            final String role) {
        final ParseContext context =
                source.getServer() != null
                        ? ParseContext.of(source)
                        : new ParseContext.Simple(
                                source.permissions(),
                                server.reloadableRegistries().lookup(),
                                source.enabledFeatures(),
                                ValidationWrapper.Provider.IMMEDIATE);
        final boolean usable =
                !((ParseBoxResultAccessMixin)
                                server.getCommands()
                                        .parseBox()
                                        .parse("simpletpa config status", context))
                        .brainagelib$parseResults()
                        .getReader()
                        .canRead();
        if (usable != allowed) {
            throw new AssertionError(role + (usable ? " could" : " could not") + " use config");
        }
    }

    @Override
    public void runTest(final ClientGameTestContext context) {
        // The recorder takes the first world of a run for the film.
        if (!GameTestRecorderEnvironment.isEnabled()) {
            try (final TestSingleplayerContext world = context.worldBuilder().create()) {
                world.getServer().runOnServer(SimpleTPAClientGameTest::checkConfigAccess);
                checkSeatFarAway(context, world);
            }
        }
        SimpleTPAFilm.run(context, SimpleTPAClientGameTest::assertLandedOn);
    }

    /** The client sees itself in a seat on a ghast that it had not loaded before the teleport. */
    private static void checkSeatFarAway(
            final ClientGameTestContext context, final TestSingleplayerContext world) {
        final Vec3 far = new Vec3(1000.5D, 150.0D, 1000.5D);
        final GameTestPlayer friend =
                world.getServer()
                        .computeOnServer(
                                server -> {
                                    final GameTestPlayer joined =
                                            SimpleTPAFakePlayerScenario.join(
                                                    server.overworld(), "farFriend");
                                    joined.player().setNoGravity(true);
                                    final ChunkPos chunk =
                                            ChunkPos.containing(BlockPos.containing(far));
                                    server.overworld().setChunkForced(chunk.x(), chunk.z(), true);
                                    SimpleTPAFakePlayerScenario.place(
                                            joined.player(), far, 0.0F, 0.0F);
                                    return joined;
                                });
        // A ghast put in a chunk that is not active yet would be unloaded with its riders.
        for (int tick = 0;
                !world.getServer()
                        .computeOnServer(
                                server ->
                                        server.overworld()
                                                .isPositionEntityTicking(BlockPos.containing(far)));
                tick++) {
            if (tick > 600) {
                throw new AssertionError("The far chunk never became active.");
            }
            context.waitTick();
        }
        final HappyGhast farGhast =
                world.getServer()
                        .computeOnServer(
                                server -> {
                                    final HappyGhast ghast =
                                            EntityTypes.HAPPY_GHAST.create(
                                                    server.overworld(), EntitySpawnReason.COMMAND);
                                    ghast.setNoAi(true);
                                    ghast.setPos(far);
                                    // Without a harness the ghast throws its riders off.
                                    ghast.setItemSlot(
                                            EquipmentSlot.BODY,
                                            new ItemStack(Items.HARNESS.pick(DyeColor.WHITE)));
                                    server.overworld().addFreshEntity(ghast);
                                    friend.player().startRiding(ghast, true, false);
                                    final ServerPlayer owner =
                                            server.getPlayerList().getPlayers().getFirst();
                                    InstantTpaWhitelist.add(friend.player(), owner);
                                    server.getCommands()
                                            .performPrefixedCommand(
                                                    owner.createCommandSourceStack(),
                                                    "tpa farFriend");
                                    return ghast;
                                });
        context.waitFor(client -> client.player.getVehicle() instanceof HappyGhast, 200);
        context.waitTicks(20);
        context.runOnClient(
                client -> {
                    if (!(client.player.getVehicle() instanceof HappyGhast)) {
                        throw new AssertionError(
                                "The client fell off the ghast's free seat, ghast removed: "
                                        + farGhast.getRemovalReason());
                    }
                });
        world.getServer().runOnServer(server -> friend.close());
    }

    private static void assertLandedOn(final ServerPlayer friend, final ServerPlayer player) {
        if (!friend.position().equals(player.position())
                || friend.getYRot() != player.getYRot()
                || friend.getXRot() != player.getXRot()) {
            throw new AssertionError(
                    "%s did not land on %s after [ACCEPT] was clicked: %s facing %.1f/%.1f, %s facing %.1f/%.1f."
                            .formatted(
                                    friend.getScoreboardName(),
                                    player.getScoreboardName(),
                                    friend.position(),
                                    friend.getYRot(),
                                    friend.getXRot(),
                                    player.position(),
                                    player.getYRot(),
                                    player.getXRot()));
        }
    }
}

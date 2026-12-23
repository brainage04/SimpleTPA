package io.github.brainage04.simpletpa;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.brainage04.brainagelib.gametest.GameTestPlayer;
import io.github.brainage04.simpletpa.data.InstantTpaWhitelist;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.commands.FunctionCommand;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.happyghast.HappyGhast;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.CommandBlockEntity;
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
        checkConfig(owner.createCommandSourceStack(), true, "owner with cheats off");
        checkConfig(guest.createCommandSourceStack(), false, "LAN guest");
        checkConfig(block, false, "command block");
        checkConfig(block.withEntity(owner), false, "command block executing as owner");
        checkConfig(server.getFunctions().getGameLoopSender().withEntity(owner), false, "function");
        checkConfig(
                FunctionCommand.modifySenderForExecution(owner.createCommandSourceStack()),
                false,
                "function called by owner");
        final CommandSourceStack operator =
                guest.createCommandSourceStack()
                        .withPermission(LevelBasedPermissionSet.GAMEMASTER);
        checkConfig(operator, true, "level 2 operator");
        checkConfig(
                guest.createCommandSourceStack().withPermission(LevelBasedPermissionSet.MODERATOR),
                false,
                "level 1 operator");
        checkConfig(
                FunctionCommand.modifySenderForExecution(operator),
                false,
                "function called by operator");
        checkConfig(server.createCommandSourceStack(), true, "console");
    }

    private static void checkConfig(
            final CommandSourceStack source, final boolean allowed, final String role) {
        try {
            source.getServer()
                    .getCommands()
                    .getDispatcher()
                    .execute("simpletpa config status", source);
            if (!allowed) {
                throw new AssertionError(role + " could use config");
            }
        } catch (final CommandSyntaxException denied) {
            if (allowed) {
                throw new AssertionError(role + " could not use config", denied);
            }
        }
    }

    @Override
    public void runTest(final ClientGameTestContext context) {
        try (final TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getServer().runOnServer(SimpleTPAClientGameTest::checkConfigAccess);
            checkSeatFarAway(context, world);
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
                                    SimpleTPAFakePlayerScenario.place(
                                            joined.player(), far, 0.0F, 0.0F);
                                    return joined;
                                });
        context.waitTicks(40);
        world.getServer()
                .runOnServer(
                        server -> {
                            final HappyGhast ghast =
                                    EntityTypes.HAPPY_GHAST.create(
                                            server.overworld(), EntitySpawnReason.COMMAND);
                            ghast.setNoAi(true);
                            ghast.setPos(far);
                            server.overworld().addFreshEntity(ghast);
                            friend.player().startRiding(ghast, true, false);
                            final ServerPlayer owner =
                                    server.getPlayerList().getPlayers().getFirst();
                            InstantTpaWhitelist.add(friend.player(), owner);
                            server.getCommands()
                                    .performPrefixedCommand(
                                            owner.createCommandSourceStack(), "tpa farFriend");
                        });
        context.waitFor(client -> client.player.getVehicle() instanceof HappyGhast, 200);
        for (int tick = 0; tick < 60; tick++) {
            final String here =
                    context.computeOnClient(
                            client ->
                                    client.player.position()
                                            + " riding "
                                            + client.player.getVehicle()
                                            + " shift "
                                            + client.options.keyShift.isDown());
            final String there =
                    world.getServer()
                            .computeOnServer(
                                    server -> {
                                        final ServerPlayer owner =
                                                server.getPlayerList().getPlayers().getFirst();
                                        return owner.position()
                                                + " riding "
                                                + owner.getVehicle()
                                                + " friend riding "
                                                + friend.player().getVehicle();
                                    });
            System.out.println("SEAT " + tick + " client " + here + " server " + there);
            context.waitTick();
        }
        context.runOnClient(
                client -> {
                    if (!(client.player.getVehicle() instanceof HappyGhast)) {
                        throw new AssertionError("The client fell off the ghast's free seat.");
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

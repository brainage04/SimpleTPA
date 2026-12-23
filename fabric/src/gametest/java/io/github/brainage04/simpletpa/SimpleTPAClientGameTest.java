package io.github.brainage04.simpletpa;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.CommandBlockEntity;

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
        checkConfig(
                guest.createCommandSourceStack()
                        .withPermission(LevelBasedPermissionSet.ADMIN)
                        .withSuppressedOutput(),
                true,
                "operator");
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
        }
        SimpleTPAFilm.run(context, SimpleTPAClientGameTest::assertLandedOn);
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

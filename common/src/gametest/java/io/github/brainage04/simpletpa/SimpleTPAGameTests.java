package io.github.brainage04.simpletpa;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.brainage04.brainagelib.gametest.CommandAnswers;
import io.github.brainage04.brainagelib.gametest.GameTestPlayer;
import io.github.brainage04.brainagelib.help.ServerModHelpRegistry;
import io.github.brainage04.simpletpa.command.Landing;
import io.github.brainage04.simpletpa.command.TPAutoAcceptCommand;
import io.github.brainage04.simpletpa.command.TPRequestCommand;
import io.github.brainage04.simpletpa.command.TPResponseCommand;
import io.github.brainage04.simpletpa.command.TPSafetyCommand;
import io.github.brainage04.simpletpa.config.EnumReloadResult;
import io.github.brainage04.simpletpa.config.SimpleTPAConfig;
import io.github.brainage04.simpletpa.config.SimpleTPAConfigManager;
import io.github.brainage04.simpletpa.data.InstantTpaWhitelist;
import io.github.brainage04.simpletpa.data.SafetyPreference;
import io.github.brainage04.simpletpa.event.ModTickEvents;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.util.ReferenceCountUtil;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.happyghast.HappyGhast;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.CommandBlockEntity;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class SimpleTPAGameTests {
    public static final int ACCEPT_ALL_EXPIRY_MAX_TICKS =
            TPAutoAcceptCommand.CONFIRM_WINDOW_TICKS + 20;
    private static int playerPairCounter;
    private static Path testConfigDirectory;
    private static final Map<GameTestHelper, List<GameTestPlayer>> OPEN_PLAYERS =
            new IdentityHashMap<>();
    private static final Set<GameTestHelper> FINISHED =
            Collections.newSetFromMap(new IdentityHashMap<>());

    private SimpleTPAGameTests() {}

    public static void acceptFlows(final GameTestHelper helper) {
        pair(
                helper,
                players -> {
                    players[0].setPos(new Vec3(0, 0, 0));
                    standOnStone(helper, players[1], new Vec3(10.25, 10, 10.75));
                    players[1].setYRot(135.0F);
                    players[1].setXRot(20.0F);
                    command(players[0], "tprequest " + players[1].getScoreboardName());
                    command(players[1], "tpaccept");
                    at(
                            helper,
                            2,
                            () -> {
                                final ServerPlayer mover = players[0];
                                final ServerPlayer target = players[1];
                                if (mover.position().equals(target.position())
                                        && mover.getYRot() == target.getYRot()
                                        && mover.getXRot() == target.getXRot()) {
                                    succeed(helper);
                                } else {
                                    fail(
                                            helper,
                                            "accepted request did not put the sender on the receiver, facing their way: "
                                                    + mover.position()
                                                    + " "
                                                    + mover.getYRot()
                                                    + "/"
                                                    + mover.getXRot());
                                }
                            });
                });
    }

    public static void tpaAliasAcceptFlow(final GameTestHelper helper) {
        pair(
                helper,
                players -> {
                    players[0].setPos(new Vec3(0, 0, 0));
                    standOnStone(helper, players[1], new Vec3(10, 10, 10));
                    command(players[0], "tpa " + players[1].getScoreboardName());
                    command(players[1], "tpaccept");
                    at(
                            helper,
                            2,
                            () -> {
                                if (players[0].blockPosition().equals(players[1].blockPosition())) {
                                    succeed(helper);
                                } else {
                                    fail(helper, "/tpa request did not teleport after /tpaccept");
                                }
                            });
                });
    }

    public static void tpaTabCompletion(final GameTestHelper helper) {
        pair(
                helper,
                players -> {
                    final var dispatcher =
                            helper.getLevel().getServer().getCommands().getDispatcher();
                    final String target = players[1].getScoreboardName();
                    for (String literal : new String[] {"tpa ", "tprequest "}) {
                        final var parse =
                                dispatcher.parse(literal, players[0].createCommandSourceStack());
                        final boolean suggested =
                                dispatcher.getCompletionSuggestions(parse).join().getList().stream()
                                        .anyMatch(
                                                suggestion -> suggestion.getText().equals(target));
                        if (!suggested) {
                            fail(
                                    helper,
                                    "/"
                                            + literal.trim()
                                            + " did not suggest online player "
                                            + target);
                            return;
                        }
                    }
                    succeed(helper);
                });
    }

    /**
     * A request older than the lifetime expires and both players are told; a younger one stays. The
     * requests are backdated instead of waiting a minute.
     */
    public static void requestsExpire(final GameTestHelper helper) {
        final List<ServerPlayer[]> pairs = new ArrayList<>();
        pair(helper, pairs::add);
        pair(helper, pairs::add);
        final ServerPlayer[] old = pairs.get(0);
        final ServerPlayer[] young = pairs.get(1);
        command(old[0], "tpa " + old[1].getScoreboardName());
        command(young[0], "tpa " + young[1].getScoreboardName());
        backdate(old, ModTickEvents.REQUEST_LIFETIME_TICKS);
        backdate(young, ModTickEvents.REQUEST_LIFETIME_TICKS - 5);
        at(
                helper,
                2,
                () -> {
                    if (pending(old[1], old[0])) {
                        fail(helper, "a request older than its lifetime is still open");
                    } else if (!pending(young[1], young[0])) {
                        fail(helper, "a request expired before its lifetime");
                    } else if (!received(
                            old[1],
                            "[SimpleTPA] The TP request that "
                                    + old[0].getScoreboardName()
                                    + " sent you has expired.")) {
                        fail(helper, "receiver was not told, got " + texts(old[1]));
                    } else if (!received(
                            old[0],
                            "[SimpleTPA] The TP request that you sent to "
                                    + old[1].getScoreboardName()
                                    + " has expired.")) {
                        fail(helper, "sender was not told, got " + texts(old[0]));
                    } else if (fixture(old[0]).clicks() != 2 || fixture(old[1]).clicks() != 2) {
                        // The sender's own command and the end of the request, and for the
                        // receiver its arrival and its end.
                        fail(
                                helper,
                                "the request made "
                                        + fixture(old[0]).clicks()
                                        + " and "
                                        + fixture(old[1]).clicks()
                                        + " sounds");
                    } else {
                        succeed(helper);
                    }
                });
    }

    private static void backdate(final ServerPlayer[] players, final int ticks) {
        TPRequestCommand.TP_REQUESTS.replaceAll(
                request ->
                        request.matches(players[1].getUUID(), players[0].getUUID())
                                ? new TPRequestCommand.TPRequest(
                                        request.toId(),
                                        request.toName(),
                                        request.fromId(),
                                        request.fromName(),
                                        request.created() - ticks)
                                : request);
    }

    /**
     * A request at its lifetime is expired before a command uses it, even before the end-of-tick
     * sweep: it neither blocks a new request from the same sender nor can be accepted.
     */
    public static void expiredRequestsAreNotAnsweredOrReused(final GameTestHelper helper) {
        pair(
                helper,
                players -> {
                    final ServerPlayer sender = players[0];
                    final ServerPlayer receiver = players[1];
                    at(
                            helper,
                            1,
                            () -> {
                                sender.setPos(new Vec3(0, 0, 0));
                                standOnStone(helper, receiver, new Vec3(10.25, 10, 10.75));
                                final Vec3 start = sender.position();
                                final String receiverName = receiver.getScoreboardName();
                                final String senderName = sender.getScoreboardName();
                                command(sender, "tpa " + receiverName);
                                backdate(players, ModTickEvents.REQUEST_LIFETIME_TICKS);
                                if (TPRequestCommand.execute(
                                                sender.createCommandSourceStack(), receiver)
                                        != 1) {
                                    fail(helper, "an expired request blocked a new request");
                                    return;
                                }
                                if (!pending(receiver, sender)) {
                                    fail(helper, "the new request was not stored");
                                    return;
                                }
                                if (!received(
                                        sender,
                                        "[SimpleTPA] The TP request that you sent to "
                                                + receiverName
                                                + " has expired.")) {
                                    fail(helper, "sender was not told, got " + texts(sender));
                                    return;
                                }
                                if (!received(
                                        receiver,
                                        "[SimpleTPA] The TP request that "
                                                + senderName
                                                + " sent you has expired.")) {
                                    fail(helper, "receiver was not told, got " + texts(receiver));
                                    return;
                                }

                                backdate(players, ModTickEvents.REQUEST_LIFETIME_TICKS);
                                if (TPResponseCommand.respond(
                                                receiver.createCommandSourceStack(),
                                                TPResponseCommand.EnumResponse.ACCEPT)
                                        != -1) {
                                    fail(helper, "an expired request was accepted");
                                    return;
                                }
                                if (pending(receiver, sender) || !sender.position().equals(start)) {
                                    fail(
                                            helper,
                                            "an expired request was still answered or left open: "
                                                    + sender.position()
                                                    + " "
                                                    + texts(receiver));
                                    return;
                                }

                                command(sender, "tpa " + receiverName);
                                command(receiver, "tpaccept");
                                if (!sender.position().equals(receiver.position())) {
                                    fail(helper, "a new request did not teleport");
                                    return;
                                }
                                succeed(helper);
                            });
                });
    }

    public static void denyFlows(final GameTestHelper helper) {
        pair(
                helper,
                players -> {
                    players[0].setPos(new Vec3(0, 0, 0));
                    standOnStone(helper, players[1], new Vec3(10, 10, 10));
                    command(players[0], "tprequest " + players[1].getScoreboardName());
                    command(players[1], "tpdeny");
                    at(
                            helper,
                            2,
                            () -> {
                                if (players[0].blockPosition().equals(new BlockPos(0, 0, 0))) {
                                    succeed(helper);
                                } else {
                                    fail(helper, "denied request teleported");
                                }
                            });
                });
    }

    /** Denying a request removes it even when its sender has logged out. */
    public static void denyRemovesRequestFromOfflineSender(final GameTestHelper helper) {
        pair(
                helper,
                players -> {
                    final ServerPlayer sender = players[0];
                    final ServerPlayer receiver = players[1];
                    at(
                            helper,
                            1,
                            () -> {
                                final String senderName = sender.getScoreboardName();
                                command(sender, "tpa " + receiver.getScoreboardName());
                                if (!pending(receiver, sender)) {
                                    fail(helper, "the request was not stored");
                                    return;
                                }
                                fixture(sender).close();
                                command(receiver, "tpdeny");
                                if (pending(receiver, sender)) {
                                    fail(
                                            helper,
                                            "an offline sender's request stayed open: "
                                                    + texts(receiver));
                                    return;
                                }
                                if (!received(
                                        receiver,
                                        "[SimpleTPA] You denied "
                                                + senderName
                                                + "'s TP request.")) {
                                    fail(helper, "receiver was not told, got " + texts(receiver));
                                    return;
                                }
                                succeed(helper);
                            });
                });
    }

    /** With two requests open, {@code /tpaccept <name>} moves only that sender. */
    public static void namedAcceptFlow(final GameTestHelper helper) {
        final List<ServerPlayer[]> pairs = new ArrayList<>();
        for (int index = 0; index < 2; index++) {
            pair(helper, pairs::add);
        }
        at(
                helper,
                1,
                () -> {
                    final ServerPlayer to = pairs.get(0)[1];
                    final ServerPlayer named = pairs.get(0)[0];
                    final ServerPlayer other = pairs.get(1)[0];
                    standOnStone(helper, to, new Vec3(10.25, 10, 10.75));
                    final Vec3 otherStart = other.position();
                    command(other, "tpa " + to.getScoreboardName());
                    command(named, "tpa " + to.getScoreboardName());
                    command(to, "tpaccept " + named.getScoreboardName());
                    if (!named.position().equals(to.position())) {
                        fail(helper, "/tpaccept <name> did not teleport the sender it names");
                    } else if (pending(to, named)) {
                        fail(helper, "/tpaccept <name> left the accepted request open");
                    } else if (!other.position().equals(otherStart) || !pending(to, other)) {
                        fail(helper, "/tpaccept <name> resolved the other sender's request");
                    } else {
                        succeed(helper);
                    }
                });
    }

    public static void namedDenyFlow(final GameTestHelper helper) {
        pair(
                helper,
                players -> {
                    players[0].setPos(new Vec3(0, 0, 0));
                    standOnStone(helper, players[1], new Vec3(10, 10, 10));
                    command(players[0], "tpa " + players[1].getScoreboardName());
                    command(players[1], "tpdeny " + players[0].getScoreboardName());
                    at(
                            helper,
                            2,
                            () -> {
                                if (!players[0].blockPosition().equals(new BlockPos(0, 0, 0))) {
                                    fail(helper, "/tpdeny <name> teleported");
                                } else if (pending(players[1], players[0])) {
                                    fail(helper, "/tpdeny <name> left the request pending");
                                } else if (!received(
                                        players[0],
                                        "[SimpleTPA] "
                                                + players[1].getScoreboardName()
                                                + " denied your TP request.")) {
                                    fail(helper, "sender was not told, got " + texts(players[0]));
                                } else {
                                    succeed(helper);
                                }
                            });
                });
    }

    /**
     * What /tpaccept and /tpdeny answer without exactly one online request to answer; each names
     * its own command.
     */
    public static void responseNeedsOneOnlineRequest(final GameTestHelper helper) {
        pair(
                helper,
                players -> {
                    final ServerPlayer sender = players[0];
                    final ServerPlayer receiver = players[1];
                    final ServerPlayer secondSender = player(helper, "second" + playerPairCounter);
                    final ServerPlayer bystander = player(helper, "bystander" + playerPairCounter);
                    final String receiverName = receiver.getScoreboardName();
                    at(
                            helper,
                            1,
                            () -> {
                                command(receiver, "tpaccept");
                                command(bystander, "tpdeny " + receiverName);
                            });
                    at(
                            helper,
                            2,
                            () -> {
                                command(sender, "tpa " + receiverName);
                                command(secondSender, "tpa " + receiverName);
                            });
                    at(helper, 3, () -> command(receiver, "tpaccept"));
                    at(helper, 4, () -> command(receiver, "tpdeny"));
                    at(
                            helper,
                            5,
                            () -> {
                                final String accept =
                                        listedCommand(receiver, secondSender, "[Accept]");
                                if (!accept.equals("/tpaccept " + secondSender.getUUID())) {
                                    fail(helper, "[Accept] runs " + accept);
                                    return;
                                }
                                final String deny = listedCommand(receiver, sender, "[Deny]");
                                fixture(secondSender).close();
                                command(receiver, deny.substring(1));
                            });
                    at(helper, 6, () -> command(receiver, "tpaccept"));
                    at(
                            helper,
                            8,
                            () -> {
                                final String secondName = secondSender.getScoreboardName();
                                final List<String> missing =
                                        Stream.of(
                                                        "[SimpleTPA] You have no incoming TP requests!",
                                                        "[SimpleTPA] You have more than 1 incoming TP request, specifically from:",
                                                        "- "
                                                                + sender.getScoreboardName()
                                                                + " [Accept]",
                                                        "- " + secondName + " [Accept]",
                                                        "- "
                                                                + sender.getScoreboardName()
                                                                + " [Deny]",
                                                        "- " + secondName + " [Deny]",
                                                        "[SimpleTPA] "
                                                                + secondName
                                                                + " is not online!")
                                                .filter(text -> !received(receiver, text))
                                                .toList();
                                if (!missing.isEmpty()) {
                                    fail(
                                            helper,
                                            "receiver was not told "
                                                    + missing
                                                    + ", got "
                                                    + texts(receiver));
                                } else if (!received(
                                        bystander,
                                        "[SimpleTPA] You do not have a TP request from "
                                                + receiverName
                                                + "!")) {
                                    fail(helper, "bystander was not told, got " + texts(bystander));
                                } else if (pending(receiver, sender)) {
                                    fail(helper, "[Deny] left the request pending");
                                } else if (!pending(receiver, secondSender)) {
                                    fail(helper, "a request was answered without its sender");
                                } else {
                                    succeed(helper);
                                }
                            });
                });
    }

    public static void instantAutoAcceptFlow(final GameTestHelper helper) {
        pair(
                helper,
                players -> {
                    at(
                            helper,
                            1,
                            () ->
                                    command(
                                            players[1],
                                            "tpautoaccept add " + players[0].getScoreboardName()));
                    at(
                            helper,
                            2,
                            () -> {
                                players[0].setPos(new Vec3(0, 0, 0));
                                standOnStone(helper, players[1], new Vec3(10, 10, 10));
                            });
                    at(
                            helper,
                            3,
                            () ->
                                    command(
                                            players[0],
                                            "tprequest " + players[1].getScoreboardName()));
                    at(
                            helper,
                            4,
                            () -> {
                                if (players[0].blockPosition().equals(players[1].blockPosition())) {
                                    succeed(helper);
                                } else {
                                    fail(helper, "whitelist did not auto accept");
                                }
                            });
                });
    }

    /** A request sent before the receiver whitelisted its sender does not block auto-accept. */
    public static void autoAcceptAnswersPendingRequest(final GameTestHelper helper) {
        pair(
                helper,
                players -> {
                    players[0].setPos(new Vec3(0, 0, 0));
                    standOnStone(helper, players[1], new Vec3(10, 10, 10));
                    at(
                            helper,
                            1,
                            () -> command(players[0], "tpa " + players[1].getScoreboardName()));
                    at(
                            helper,
                            2,
                            () ->
                                    command(
                                            players[1],
                                            "tpautoaccept add " + players[0].getScoreboardName()));
                    at(
                            helper,
                            3,
                            () -> command(players[0], "tpa " + players[1].getScoreboardName()));
                    at(
                            helper,
                            4,
                            () -> {
                                if (!players[0].position().equals(players[1].position())) {
                                    fail(
                                            helper,
                                            "a pending request blocked auto-accept, got "
                                                    + texts(players[0]));
                                } else if (pending(players[1], players[0])) {
                                    fail(helper, "auto-accept left the earlier request open");
                                } else {
                                    succeed(helper);
                                }
                            });
                });
    }

    /** A state that stops a player from being teleported to, and the words the mod uses for it. */
    private record Blocked(String reason, BiConsumer<GameTestHelper, ServerPlayer> apply) {}

    private static final Blocked DEAD =
            new Blocked(
                    "dead",
                    (helper, player) -> {
                        fixture(player).markLoaded();
                        player.kill(helper.getLevel());
                    });
    private static final Blocked ON_THE_DEATH_SCREEN =
            new Blocked(
                    "dead",
                    (helper, player) -> {
                        DEAD.apply().accept(helper, player);
                        player.remove(Entity.RemovalReason.KILLED);
                    });
    private static final Blocked IN_END_CREDITS =
            new Blocked("not in a world", (helper, player) -> player.showEndCredits());
    private static final Blocked SPECTATOR =
            new Blocked(
                    "in spectator mode",
                    (helper, player) -> fixture(player).gameMode(GameType.SPECTATOR));
    private static final Blocked GLIDING =
            new Blocked("gliding", (helper, player) -> player.startFallFlying());
    private static final Blocked FLYING =
            new Blocked(
                    "flying",
                    (helper, player) -> {
                        fixture(player).gameMode(GameType.CREATIVE);
                        player.getAbilities().flying = true;
                    });
    private static final Blocked INSIDE_A_BLOCK =
            new Blocked(
                    "somewhere unsafe",
                    (helper, player) -> {
                        helper.setBlock(new BlockPos(1, 1, 1), Blocks.STONE);
                        player.setPos(
                                Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1, 1, 1))));
                    });
    private static final Blocked ON_MAGMA =
            new Blocked(
                    "somewhere unsafe",
                    (helper, player) -> {
                        helper.setBlock(new BlockPos(5, 1, 5), Blocks.MAGMA_BLOCK);
                        player.setPos(
                                Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(5, 2, 5))));
                    });
    // Two blocks of air between the arrival spot and the block below: too short to hurt as a drop,
    // and nothing in or directly under the spot is dangerous.
    private static final Blocked ABOVE_LAVA =
            new Blocked(
                    "somewhere unsafe",
                    (helper, player) -> {
                        helper.setBlock(new BlockPos(1, 0, 5), Blocks.STONE);
                        helper.setBlock(new BlockPos(1, 1, 5), Blocks.LAVA);
                        player.setPos(
                                Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1, 3, 5))));
                    });
    private static final Blocked ABOVE_MAGMA =
            new Blocked(
                    "somewhere unsafe",
                    (helper, player) -> {
                        helper.setBlock(new BlockPos(5, 1, 1), Blocks.MAGMA_BLOCK);
                        player.setPos(
                                Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(5, 3, 1))));
                    });
    // Exactly over the edge between stone and magma, the game stands a player on the block with the
    // greater position, so the magma goes there.
    private static final Blocked ABOVE_MAGMA_EDGE =
            new Blocked(
                    "somewhere unsafe",
                    (helper, player) -> {
                        final BlockPos one = helper.absolutePos(new BlockPos(3, 1, 3));
                        final BlockPos other = helper.absolutePos(new BlockPos(4, 1, 3));
                        final boolean oneIsGreater = one.compareTo(other) > 0;
                        helper.getLevel()
                                .setBlockAndUpdate(
                                        oneIsGreater ? one : other,
                                        Blocks.MAGMA_BLOCK.defaultBlockState());
                        helper.getLevel()
                                .setBlockAndUpdate(
                                        oneIsGreater ? other : one,
                                        Blocks.STONE.defaultBlockState());
                        player.setPos(
                                Vec3.atCenterOf(one)
                                        .add(Vec3.atCenterOf(other))
                                        .scale(0.5)
                                        .add(0.0, 1.5, 0.0));
                    });

    /**
     * A whitelisted requester is not put on a receiver who cannot be teleported to; the request
     * waits for /tpaccept instead.
     */
    public static void autoAcceptWaitsForBlockedTarget(final GameTestHelper helper) {
        checkBlocked(
                helper,
                List.of(
                        DEAD,
                        ON_THE_DEATH_SCREEN,
                        IN_END_CREDITS,
                        SPECTATOR,
                        GLIDING,
                        FLYING,
                        INSIDE_A_BLOCK,
                        ON_MAGMA,
                        ABOVE_LAVA,
                        ABOVE_MAGMA,
                        ABOVE_MAGMA_EDGE),
                (blocked, players) -> {
                    InstantTpaWhitelist.add(players[1], players[0]);
                    blocked.apply().accept(helper, players[1]);
                    command(players[0], "tpa " + players[1].getScoreboardName());
                },
                (blocked, players) ->
                        players[1].getScoreboardName()
                                + " is "
                                + blocked.reason()
                                + ", so your TP request was not accepted automatically.",
                players -> players[0]);
    }

    /** /tpaccept leaves the request open while the receiver cannot be teleported to. */
    public static void acceptWaitsForBlockedTarget(final GameTestHelper helper) {
        checkBlocked(
                helper,
                List.of(
                        SPECTATOR,
                        GLIDING,
                        FLYING,
                        INSIDE_A_BLOCK,
                        ON_MAGMA,
                        ABOVE_LAVA,
                        ABOVE_MAGMA),
                (blocked, players) -> {
                    command(players[0], "tpa " + players[1].getScoreboardName());
                    blocked.apply().accept(helper, players[1]);
                    command(players[1], "tpaccept");
                },
                (blocked, players) ->
                        players[0].getScoreboardName()
                                + " can't teleport to you while you are "
                                + blocked.reason()
                                + ". Their TP request is still open.",
                players -> players[1]);
    }

    /** /tpaccept leaves the request open while the requester cannot be moved. */
    public static void acceptWaitsForSenderWhoCannotMove(final GameTestHelper helper) {
        checkBlocked(
                helper,
                List.of(DEAD, IN_END_CREDITS),
                (blocked, players) -> {
                    command(players[0], "tpa " + players[1].getScoreboardName());
                    blocked.apply().accept(helper, players[0]);
                    command(players[1], "tpaccept");
                },
                (blocked, players) ->
                        players[0].getScoreboardName()
                                + " could not be teleported. Their TP request is still open.",
                players -> players[1]);
    }

    /** What a requester and target are doing, in a case where the requester takes no fall. */
    private record NoFall(String name, BiConsumer<ServerPlayer, ServerPlayer> setUp) {}

    /**
     * A target in the air does not stop a requester who can fly, and a flying flag still set while
     * the target rides something is not flying. The whitelisted requester is moved at once. Joined
     * players start on one spot, so each target is moved away first; otherwise a refused teleport
     * would leave the requester on the target too.
     */
    public static void teleportsWhenNobodyFalls(final GameTestHelper helper) {
        final List<NoFall> cases =
                List.of(
                        new NoFall(
                                "a creative requester to a flying target",
                                (from, to) -> {
                                    fixture(from).gameMode(GameType.CREATIVE);
                                    FLYING.apply().accept(helper, to);
                                    to.setPos(
                                            Vec3.atBottomCenterOf(
                                                    helper.absolutePos(new BlockPos(1, 5, 1))));
                                }),
                        new NoFall(
                                "a creative requester to a gliding target",
                                (from, to) -> {
                                    fixture(from).gameMode(GameType.CREATIVE);
                                    GLIDING.apply().accept(helper, to);
                                    to.setPos(
                                            Vec3.atBottomCenterOf(
                                                    helper.absolutePos(new BlockPos(5, 5, 5))));
                                }),
                        new NoFall(
                                "a survival requester to a target riding with flight on",
                                (from, to) -> {
                                    for (int x = 1; x <= 5; x++) {
                                        for (int z = 1; z <= 5; z++) {
                                            helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
                                        }
                                    }
                                    FLYING.apply().accept(helper, to);
                                    to.startRiding(
                                            helper.spawn(
                                                    EntityTypes.MINECART, new BlockPos(3, 2, 3)),
                                            true,
                                            false);
                                }));
        final List<ServerPlayer[]> pairs = new ArrayList<>();
        cases.forEach(ignored -> pair(helper, pairs::add));
        at(
                helper,
                1,
                () -> {
                    for (int i = 0; i < cases.size(); i++) {
                        final ServerPlayer from = pairs.get(i)[0];
                        final ServerPlayer to = pairs.get(i)[1];
                        cases.get(i).setUp().accept(from, to);
                        if (from.position().distanceTo(to.position()) <= 2.0) {
                            fail(helper, cases.get(i).name() + " started on the target");
                            return;
                        }
                        InstantTpaWhitelist.add(to, from);
                        command(from, "tpa " + to.getScoreboardName());
                        if (from.position().distanceTo(to.position())
                                > (to.isPassenger() ? 2.0 : 0.0)) {
                            fail(
                                    helper,
                                    cases.get(i).name() + " was not moved, got " + texts(from));
                            return;
                        }
                    }
                    succeed(helper);
                });
    }

    /** A harnessed happy ghast at {@code relativePos}, staying where it is put. */
    private static HappyGhast happyGhast(final GameTestHelper helper, final BlockPos relativePos) {
        final HappyGhast ghast = helper.spawn(EntityTypes.HAPPY_GHAST, relativePos);
        ghast.setNoAi(true);
        ghast.setItemSlot(EquipmentSlot.BODY, new ItemStack(Items.HARNESS.pick(DyeColor.WHITE)));
        return ghast;
    }

    /**
     * A stone floor around the structure, so a test owns the drop below the spot it measures. The
     * test level is ordinary terrain, so its own ground would be at a height a test cannot predict.
     */
    private static void floorBelow(final GameTestHelper helper, final int relativeY) {
        for (int x = 0; x <= 2; x++) {
            for (int z = 0; z <= 2; z++) {
                helper.setBlock(new BlockPos(x, relativeY, z), Blocks.STONE);
            }
        }
    }

    /**
     * Puts {@code player} at {@code position} on a stone block, so the arrival spot has no drop.
     * The drop check refuses a spot in the air above a drop that would hurt, and the test level's
     * own ground under these coordinates is far below.
     */
    private static void standOnStone(
            final GameTestHelper helper, final ServerPlayer player, final Vec3 position) {
        player.setPos(position);
        helper.getLevel()
                .setBlockAndUpdate(
                        BlockPos.containing(position).below(), Blocks.STONE.defaultBlockState());
    }

    /** A vehicle the target rides with {@code others} more riders, and if a seat is left. */
    private record Ride(EntityType<?> vehicle, int others, boolean seat) {}

    /**
     * A requester gets a free seat in the target's vehicle. In a full one, they arrive on top of a
     * happy ghast and beside any other vehicle.
     */
    public static void sharesTheTargetsVehicle(final GameTestHelper helper) {
        final List<Ride> rides =
                List.of(
                        new Ride(EntityTypes.OAK_BOAT, 0, true),
                        new Ride(EntityTypes.OAK_BOAT, 1, false),
                        new Ride(EntityTypes.OAK_CHEST_BOAT, 0, false),
                        new Ride(EntityTypes.MINECART, 0, false),
                        new Ride(EntityTypes.CAMEL, 0, true),
                        new Ride(EntityTypes.CAMEL, 1, false),
                        new Ride(EntityTypes.HORSE, 0, false),
                        new Ride(EntityTypes.HAPPY_GHAST, 0, true),
                        new Ride(EntityTypes.HAPPY_GHAST, 1, true),
                        new Ride(EntityTypes.HAPPY_GHAST, 2, true),
                        new Ride(EntityTypes.HAPPY_GHAST, 3, false));
        pair(
                helper,
                players ->
                        at(
                                helper,
                                1,
                                () -> {
                                    for (int x = 0; x <= 7; x++) {
                                        for (int z = 0; z <= 7; z++) {
                                            helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
                                        }
                                    }
                                    final List<String> failures = new ArrayList<>();
                                    rides.forEach(ride -> share(helper, players, ride, failures));
                                    if (failures.isEmpty()) {
                                        succeed(helper);
                                    } else {
                                        fail(helper, String.join("; ", failures));
                                    }
                                }));
    }

    private static void share(
            final GameTestHelper helper,
            final ServerPlayer[] players,
            final Ride ride,
            final List<String> failures) {
        final ServerPlayer from = players[0];
        final ServerPlayer to = players[1];
        final Entity vehicle = helper.spawn(ride.vehicle(), new BlockPos(4, 2, 4));
        from.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1, 2, 1))));
        to.startRiding(vehicle, true, false);
        final List<Entity> others = new ArrayList<>();
        for (int i = 0; i < ride.others(); i++) {
            final Entity other = helper.spawn(EntityTypes.PIG, new BlockPos(4, 2, 4));
            other.startRiding(vehicle, true, false);
            others.add(other);
        }
        final String name = ride.toString();
        // The vehicle moves on between the request and the answer.
        command(from, "tpa " + to.getScoreboardName());
        vehicle.setPos(vehicle.position().add(0.25, 0.0, 0.25));
        from.fallDistance = 10;
        from.setIgnoreFallDamageFromCurrentImpulse(true, from.position());
        command(to, "tpaccept");

        final AABB box = vehicle.getBoundingBox();
        final Vec3 at = from.position();
        if (pending(to, from)) {
            failures.add(name + " was refused: " + texts(to));
        } else if (from.fallDistance != 0 || from.isIgnoringFallDamageFromCurrentImpulse()) {
            failures.add(name + " carried the requester's fall through a vehicle teleport");
        } else if (ride.seat() != (from.getVehicle() == vehicle)) {
            failures.add(name + " left the requester riding " + from.getVehicle());
        } else if (!ride.seat() && ride.vehicle() == EntityTypes.HAPPY_GHAST) {
            if (at.distanceToSqr(vehicle.getX(), box.maxY, vehicle.getZ()) > 1.0E-8) {
                failures.add(name + " put the requester at " + at + ", not on top of " + box);
            }
        } else if (!ride.seat()
                && (from.getBoundingBox().intersects(box)
                        || at.y != helper.absolutePos(new BlockPos(1, 2, 1)).getY()
                        || at.distanceTo(vehicle.position()) > 3.0)) {
            failures.add(name + " put the requester at " + at + ", not on the ground beside it");
        }
        from.stopRiding();
        to.stopRiding();
        others.forEach(Entity::discard);
        vehicle.discard();
    }

    /** A block in the way of a seat, and whether it keeps the requester out. */
    private record Obstacle(Block block, BlockPos pos, boolean refused) {}

    /**
     * A free seat needs no ground below it, a requester leaves their own vehicle for it, asking
     * again from the same vehicle changes nothing, and a requester whose own seat would hurt them
     * stays where they are, in the vehicle they had.
     */
    public static void aFreeSeatNeedsNoGround(final GameTestHelper helper) {
        pair(
                helper,
                players ->
                        at(
                                helper,
                                1,
                                () -> {
                                    final ServerPlayer from = players[0];
                                    final ServerPlayer to = players[1];
                                    final HappyGhast ghast =
                                            happyGhast(helper, new BlockPos(1, 12, 1));
                                    to.startRiding(ghast, true, false);
                                    final AABB seat =
                                            from.getBoundingBox()
                                                    .move(to.position().subtract(from.position()));
                                    if (!Landing.dropHurts(to.level(), from, seat)) {
                                        fail(helper, "the drop below the ghast was too short");
                                        return;
                                    }
                                    final Entity pig =
                                            helper.spawn(EntityTypes.PIG, new BlockPos(1, 2, 1));
                                    final Vec3 start = pig.position();
                                    from.startRiding(pig, true, false);
                                    InstantTpaWhitelist.add(to, from);
                                    command(from, "tpa " + to.getScoreboardName());
                                    if (from.getVehicle() != ghast) {
                                        fail(helper, "no seat on the ghast, got " + texts(from));
                                        return;
                                    }
                                    final List<Entity> riders = ghast.getPassengers();
                                    command(from, "tpa " + to.getScoreboardName());
                                    if (!ghast.getPassengers().equals(riders)) {
                                        fail(helper, "asking again moved the requester");
                                        return;
                                    }
                                    final BlockPos ownSeat = BlockPos.containing(from.position());
                                    if (ownSeat.equals(to.blockPosition())) {
                                        fail(helper, "the seats are not apart");
                                        return;
                                    }
                                    final BlockPos ownEyes =
                                            BlockPos.containing(from.getEyePosition());
                                    from.stopRiding();
                                    from.setPos(start);
                                    from.startRiding(pig, true, false);
                                    // Lava at the feet or stone at the eyes of the own seat hurts;
                                    // stone at the feet or in the target's seat does not.
                                    for (Obstacle obstacle :
                                            List.of(
                                                    new Obstacle(Blocks.LAVA, ownSeat, true),
                                                    new Obstacle(Blocks.STONE, ownEyes, true),
                                                    new Obstacle(Blocks.STONE, ownSeat, false),
                                                    new Obstacle(
                                                            Blocks.STONE,
                                                            BlockPos.containing(
                                                                    to.getEyePosition()),
                                                            false))) {
                                        final ServerLevel level = helper.getLevel();
                                        level.setBlockAndUpdate(
                                                obstacle.pos(),
                                                obstacle.block().defaultBlockState());
                                        command(from, "tpa " + to.getScoreboardName());
                                        level.setBlockAndUpdate(
                                                obstacle.pos(), Blocks.AIR.defaultBlockState());
                                        final Entity expected = obstacle.refused() ? pig : ghast;
                                        if (from.getVehicle() != expected
                                                || pending(to, from) != obstacle.refused()) {
                                            fail(
                                                    helper,
                                                    obstacle
                                                            + " left the requester riding "
                                                            + from.getVehicle()
                                                            + ", got "
                                                            + texts(from));
                                            return;
                                        }
                                        command(to, "tpdeny");
                                        from.stopRiding();
                                        from.setPos(start);
                                        from.startRiding(pig, true, false);
                                    }
                                    succeed(helper);
                                }));
    }

    /**
     * A requester who cannot board a full boat arrives on the bank beside it, and the request waits
     * when there is only water around it.
     */
    public static void aFullBoatNeedsGroundBesideIt(final GameTestHelper helper) {
        pair(
                helper,
                players ->
                        at(
                                helper,
                                1,
                                () -> {
                                    final ServerPlayer from = players[0];
                                    final ServerPlayer to = players[1];
                                    for (int x = -3; x <= 5; x++) {
                                        for (int z = -3; z <= 5; z++) {
                                            helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
                                            helper.setBlock(new BlockPos(x, 1, z), Blocks.WATER);
                                            helper.setBlock(new BlockPos(x, 2, z), Blocks.WATER);
                                        }
                                    }
                                    final Entity boat =
                                            helper.spawn(
                                                    EntityTypes.OAK_CHEST_BOAT,
                                                    new BlockPos(1, 2, 1));
                                    // Afloat, with its edge below the top of the bank.
                                    boat.setPos(boat.position().add(-0.3, 0.35, 0.0));
                                    to.startRiding(boat, true, false);
                                    InstantTpaWhitelist.add(to, from);
                                    command(from, "tpa " + to.getScoreboardName());
                                    if (!pending(to, from)) {
                                        fail(helper, "arrived in open water at " + from.position());
                                        return;
                                    }
                                    fixture(from).gameMode(GameType.CREATIVE);
                                    command(from, "tpa " + to.getScoreboardName());
                                    final boolean onTheBoat =
                                            from.getY() == boat.getBoundingBox().maxY;
                                    fixture(from).gameMode(GameType.SURVIVAL);
                                    if (!onTheBoat) {
                                        fail(
                                                helper,
                                                "a creative requester arrived at "
                                                        + from.position());
                                        return;
                                    }
                                    for (int z = -3; z <= 5; z++) {
                                        helper.setBlock(new BlockPos(2, 2, z), Blocks.STONE);
                                    }
                                    final double bank =
                                            helper.absolutePos(new BlockPos(2, 3, 1)).getY();
                                    for (float yaw : new float[] {0.0F, 90.0F, 180.0F, 270.0F}) {
                                        from.setPos(to.position().add(0.0, 20.0, 0.0));
                                        from.setYRot(yaw);
                                        command(from, "tpa " + to.getScoreboardName());
                                        if (from.getY() != bank
                                                || from.getBoundingBox()
                                                        .intersects(boat.getBoundingBox())) {
                                            fail(
                                                    helper,
                                                    "arrived at "
                                                            + from.position()
                                                            + ", not on the bank at "
                                                            + bank
                                                            + ": "
                                                            + texts(from));
                                            return;
                                        }
                                    }
                                    succeed(helper);
                                }));
    }

    /** A command that answers with several lines names the mod on the first one only. */
    public static void severalLinesNameTheModOnce(final GameTestHelper helper) {
        pair(
                helper,
                players -> {
                    final ServerPlayer owner = players[1];
                    at(
                            helper,
                            1,
                            () -> {
                                InstantTpaWhitelist.add(owner, players[0]);
                                fixture(owner).clearMessages();
                                runAs(helper, players[0], owner, "tpautoaccept list");
                            });
                    at(
                            helper,
                            2,
                            () -> {
                                final List<String> expected =
                                        List.of(
                                                "[SimpleTPA] Accept-all: Off",
                                                "Your auto-accept whitelist:",
                                                "- " + players[0].getScoreboardName());
                                final List<String> answers =
                                        texts(owner).stream().limit(expected.size()).toList();
                                // Other tests' players join and leave meanwhile.
                                final long named =
                                        texts(owner).stream()
                                                .filter(text -> text.startsWith("[SimpleTPA]"))
                                                .count();
                                if (answers.equals(expected) && named == 1) {
                                    succeed(helper);
                                } else {
                                    fail(helper, "the list was shown as " + answers);
                                }
                            });
                });
    }

    /**
     * A target in the air above a drop that would hurt is refused while the requester's safety
     * check is on, and the same request goes through once they turn it off.
     */
    public static void refusesLongDrop(final GameTestHelper helper) {
        pair(
                helper,
                players -> {
                    final ServerPlayer from = players[0];
                    final ServerPlayer to = players[1];
                    final Vec3 start = from.position();
                    at(
                            helper,
                            1,
                            () -> {
                                floorBelow(helper, 1);
                                to.setPos(
                                        Vec3.atBottomCenterOf(
                                                helper.absolutePos(new BlockPos(1, 6, 1))));
                                InstantTpaWhitelist.add(to, from);
                                command(from, "tpa " + to.getScoreboardName());
                            });
                    at(
                            helper,
                            2,
                            () -> {
                                final String expected =
                                        "[SimpleTPA] "
                                                + to.getScoreboardName()
                                                + " is in the air above a long drop.";
                                if (!from.position().equals(start)) {
                                    fail(helper, "teleported into a long drop");
                                    return;
                                }
                                if (!pending(to, from)) {
                                    fail(helper, "the request closed over a long drop");
                                    return;
                                }
                                if (!received(from, expected)
                                        || !received(
                                                from,
                                                "Run /tpa "
                                                        + to.getScoreboardName()
                                                        + " again within 30 seconds to teleport anyway.")) {
                                    fail(helper, "missing long drop warning: " + texts(from));
                                    return;
                                }
                                command(from, "tpasafety off");
                                command(to, "tpaccept");
                            });
                    at(
                            helper,
                            3,
                            () -> {
                                final String off =
                                        "[SimpleTPA] Your TP requests go through while the player you teleport to is in the air above a long drop, so you will fall when you arrive.";
                                if (!received(from, off)) {
                                    fail(helper, "no safety-off message, got " + texts(from));
                                    return;
                                }
                                if (!from.position().equals(to.position())) {
                                    fail(
                                            helper,
                                            "the request did not go through once the check was off, got "
                                                    + texts(from));
                                    return;
                                }
                                succeed(helper);
                            });
                });
    }

    public static void arrivalFall(final GameTestHelper helper) {
        pair(
                helper,
                players -> {
                    final ServerPlayer from = players[0];
                    final ServerPlayer to = players[1];
                    standOnStone(
                            helper,
                            to,
                            Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1, 3, 1))));
                    InstantTpaWhitelist.add(to, from);
                    from.fallDistance = 10;
                    from.setIgnoreFallDamageFromCurrentImpulse(true, from.position());
                    command(from, "tpa " + to.getScoreboardName());
                    if (!from.position().equals(to.position())
                            || from.fallDistance != 0
                            || from.isIgnoringFallDamageFromCurrentImpulse()) {
                        fail(helper, "Carried fall on arrival: " + from.fallDistance);
                        return;
                    }
                    final MinecraftServer server = helper.getLevel().getServer();
                    final CommandSourceStack operator = server.createCommandSourceStack();
                    try {
                        server.getCommands()
                                .performPrefixedCommand(
                                        operator, "simpletpa config reset_fall disable");
                        // The previous two blocks plus the next one are still safe.
                        to.setPos(from.position().add(0, 1, 0));
                        from.fallDistance = 2;
                        command(from, "tpa " + to.getScoreboardName());
                        if (!from.position().equals(to.position()) || from.fallDistance != 2) {
                            fail(helper, "A checked short drop must keep the previous fall");
                            return;
                        }
                        final Vec3 start = from.position();
                        to.setPos(start.add(0, 1, 0));
                        from.fallDistance = 10;
                        from.setIgnoreFallDamageFromCurrentImpulse(true, start);
                        command(from, "tpa " + to.getScoreboardName());
                        if (!from.position().equals(start)
                                || !pending(to, from)
                                || from.fallDistance != 10
                                || !from.isIgnoringFallDamageFromCurrentImpulse()) {
                            fail(helper, "The drop check ignored the fall already in progress");
                            return;
                        }
                        server.getCommands()
                                .performPrefixedCommand(
                                        operator, "simpletpa config landing_checks disable");
                        SimpleTPAConfigManager.reload();
                        command(from, "tpasafety");
                        if (!received(
                                from, "[SimpleTPA] This server has turned off landing checks.")) {
                            fail(
                                    helper,
                                    "The safety command promised a check that is off: "
                                            + texts(from));
                            return;
                        }
                        command(from, "tpasafety off");
                        if (!received(
                                from,
                                "[SimpleTPA] Your choice is saved. This server has turned off landing checks.")) {
                            fail(
                                    helper,
                                    "The preference change did not explain the server override: "
                                            + texts(from));
                            return;
                        }
                        command(from, "tpasafety on");
                        fixture(to).gameMode(GameType.SPECTATOR);
                        command(to, "tpaccept");
                        if (!from.position().equals(start) || !pending(to, from)) {
                            fail(helper, "Landing checks off let a spectator accept");
                            return;
                        }
                        fixture(to).gameMode(GameType.SURVIVAL);
                        command(to, "tpaccept");
                        if (!from.position().equals(to.position())
                                || from.fallDistance != 10
                                || !from.isIgnoringFallDamageFromCurrentImpulse()) {
                            fail(helper, "Expected an unchecked arrival with the fall intact");
                            return;
                        }
                        server.getCommands()
                                .performPrefixedCommand(
                                        operator, "simpletpa config reset_fall enable");
                        to.setPos(from.position().add(0, 1, 0));
                        command(from, "tpa " + to.getScoreboardName());
                        if (!from.position().equals(to.position())
                                || from.fallDistance != 0
                                || from.isIgnoringFallDamageFromCurrentImpulse()) {
                            fail(helper, "Disabling landing checks also turned off the fall reset");
                            return;
                        }
                        for (final Blocked hazard :
                                List.of(ABOVE_LAVA, INSIDE_A_BLOCK, FLYING, GLIDING)) {
                            pair(
                                    helper,
                                    pair -> {
                                        InstantTpaWhitelist.add(pair[1], pair[0]);
                                        hazard.apply().accept(helper, pair[1]);
                                        command(pair[0], "tpa " + pair[1].getScoreboardName());
                                        if (!pair[0].position().equals(pair[1].position())
                                                || pending(pair[1], pair[0])) {
                                            fail(
                                                    helper,
                                                    "Landing checks off still refused "
                                                            + hazard.reason());
                                        }
                                    });
                        }
                    } finally {
                        server.getCommands()
                                .performPrefixedCommand(
                                        operator, "simpletpa config landing_checks enable");
                        server.getCommands()
                                .performPrefixedCommand(
                                        operator, "simpletpa config reset_fall enable");
                    }
                    succeed(helper);
                });
    }

    public static void repeatLongDrop(final GameTestHelper helper) {
        pair(
                helper,
                players -> {
                    final ServerPlayer from = players[0];
                    final ServerPlayer to = players[1];
                    final Vec3 start = from.position();
                    final String request = "tpa " + to.getScoreboardName();
                    floorBelow(helper, 1);
                    to.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1, 6, 1))));
                    final int afterWarning =
                            30 * net.minecraft.SharedConstants.TICKS_PER_SECOND + 1;
                    command(from, request);
                    backdate(players, ModTickEvents.REQUEST_LIFETIME_TICKS - afterWarning - 2);
                    InstantTpaWhitelist.add(to, from);
                    command(from, request);
                    at(
                            helper,
                            afterWarning,
                            () -> {
                                fixture(from).clearMessages();
                                command(from, request);
                                if (!from.position().equals(start)
                                        || !received(
                                                from,
                                                "Run /"
                                                        + request
                                                        + " again within 30 seconds to teleport anyway.")) {
                                    fail(
                                            helper,
                                            "An expired warning must warn again: " + texts(from));
                                    return;
                                }
                                to.getAbilities().flying = true;
                                command(from, request);
                                to.getAbilities().flying = false;
                                command(from, request);
                                if (!from.position().equals(start)) {
                                    fail(helper, "A warning survived a flight refusal");
                                    return;
                                }
                            });
                    at(
                            helper,
                            afterWarning + 5,
                            () -> {
                                if (pending(to, from)) {
                                    fail(helper, "The original request did not expire");
                                    return;
                                }
                                command(from, request);
                                if (!from.position().equals(to.position()) || pending(to, from)) {
                                    fail(
                                            helper,
                                            "The repeat did not complete the request: "
                                                    + texts(from));
                                    return;
                                }
                                succeed(helper);
                            });
                });
    }

    /**
     * Short drops pass: a target sneaking at the edge of a block, and a target over the air two
     * blocks above the floor. Both are shorter than the game's safe fall distance
     * (Attributes.SAFE_FALL_DISTANCE).
     */
    public static void acceptsShortDrop(final GameTestHelper helper) {
        final List<ServerPlayer[]> pairs = new ArrayList<>();
        pair(helper, pairs::add);
        pair(helper, pairs::add);
        pair(helper, pairs::add);
        pair(helper, pairs::add);
        pair(helper, pairs::add);
        at(
                helper,
                1,
                () -> {
                    floorBelow(helper, 1);
                    helper.setBlock(new BlockPos(1, 3, 1), Blocks.STONE);
                    final Vec3 ledge =
                            Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1, 4, 1)));
                    final ServerPlayer edgeFrom = pairs.get(0)[0];
                    final ServerPlayer edgeTo = pairs.get(0)[1];
                    edgeTo.setShiftKeyDown(true);
                    edgeTo.setPos(ledge.x + 1.02, ledge.y, ledge.z);
                    final ServerPlayer airFrom = pairs.get(1)[0];
                    final ServerPlayer airTo = pairs.get(1)[1];
                    airTo.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(2, 4, 2))));
                    // Standing on stone with a hazard beside it, partly under the player's box.
                    helper.setBlock(new BlockPos(5, 3, 5), Blocks.STONE);
                    helper.setBlock(new BlockPos(6, 2, 5), Blocks.STONE);
                    helper.setBlock(new BlockPos(6, 3, 5), Blocks.LAVA);
                    helper.setBlock(new BlockPos(4, 3, 5), Blocks.MAGMA_BLOCK);
                    final Vec3 top =
                            Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(5, 4, 5)));
                    pairs.get(2)[1].setPos(top.x + 0.3, top.y, top.z);
                    pairs.get(3)[1].setPos(top.x - 0.3, top.y, top.z);
                    // Above a slab, with shallow lava beside it that lies below the slab's top.
                    helper.setBlock(new BlockPos(1, 3, 5), Blocks.STONE_SLAB);
                    helper.setBlock(new BlockPos(2, 2, 5), Blocks.STONE);
                    helper.setBlock(
                            new BlockPos(2, 3, 5),
                            Blocks.LAVA.defaultBlockState().setValue(LiquidBlock.LEVEL, 6));
                    final Vec3 overSlab =
                            Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1, 5, 5)));
                    pairs.get(4)[1].setPos(overSlab.x + 0.3, overSlab.y, overSlab.z);
                    for (ServerPlayer[] pair : pairs) {
                        InstantTpaWhitelist.add(pair[1], pair[0]);
                        command(pair[0], "tpa " + pair[1].getScoreboardName());
                    }
                    for (ServerPlayer[] pair : pairs) {
                        if (!pair[0].position().equals(pair[1].position())) {
                            fail(
                                    helper,
                                    "a short drop was refused: "
                                            + pair[1].position()
                                            + " got "
                                            + texts(pair[0]));
                            return;
                        }
                    }
                    succeed(helper);
                });
    }

    /**
     * A request that crosses dimensions judges the drop against the target's level. The target
     * stands on a stone block in the Nether with nothing but air below it in the Overworld at the
     * same coordinates, so reading the requester's level would refuse the request as a long drop.
     */
    public static void teleportsBetweenDimensions(final GameTestHelper helper) {
        pair(
                helper,
                players -> {
                    final ServerPlayer from = players[0];
                    final ServerPlayer to = players[1];
                    at(
                            helper,
                            1,
                            () -> {
                                final ServerLevel nether =
                                        helper.getLevel().getServer().getLevel(Level.NETHER);
                                if (nether == null) {
                                    fail(helper, "the test server has no Nether");
                                    return;
                                }
                                final BlockPos spot = helper.absolutePos(new BlockPos(1, 6, 1));
                                final Vec3 seat = Vec3.atBottomCenterOf(spot);
                                // Nothing within the check's reach below the same coordinates in
                                // the requester's level, so only the target's level can say the
                                // drop is short.
                                for (int below = 1; below <= 5; below++) {
                                    helper.setBlock(new BlockPos(1, 6 - below, 1), Blocks.AIR);
                                }
                                if (!to.teleportTo(
                                        nether, seat.x, seat.y, seat.z, Set.of(), 0.0F, 0.0F,
                                        false)) {
                                    fail(helper, "the target could not be put in the Nether");
                                    return;
                                }
                                nether.setBlockAndUpdate(
                                        spot.below(), Blocks.STONE.defaultBlockState());
                                InstantTpaWhitelist.add(to, from);
                                command(from, "tpa " + to.getScoreboardName());
                                if (!from.position().equals(to.position())) {
                                    fail(
                                            helper,
                                            "a drop in the target's own level was refused, got "
                                                    + texts(from));
                                    return;
                                }
                                succeed(helper);
                            });
                });
    }

    /**
     * The drop check floors the damage after the fall damage multiplier, as the game does
     * (LivingEntity.java:1856-1857): at a multiplier of 0.5 a four block drop deals floor((4 + 1e-6
     * - 3) * 0.5) = 0 damage, while flooring first would read 1 * 0.5 and refuse.
     */
    public static void smallFallMultiplierAcceptsAHurtlessDrop(final GameTestHelper helper) {
        pair(
                helper,
                players -> {
                    final ServerPlayer from = players[0];
                    final ServerPlayer to = players[1];
                    at(
                            helper,
                            1,
                            () -> {
                                final AttributeInstance multiplier =
                                        from.getAttribute(Attributes.FALL_DAMAGE_MULTIPLIER);
                                if (multiplier == null) {
                                    fail(helper, "the requester has no fall damage multiplier");
                                    return;
                                }
                                multiplier.setBaseValue(0.5);
                                floorBelow(helper, 1);
                                to.setPos(
                                        Vec3.atBottomCenterOf(
                                                helper.absolutePos(new BlockPos(1, 6, 1))));
                                InstantTpaWhitelist.add(to, from);
                                command(from, "tpa " + to.getScoreboardName());
                                if (!from.position().equals(to.position())) {
                                    fail(
                                            helper,
                                            "a drop that deals no damage was refused, got "
                                                    + texts(from));
                                    return;
                                }
                                succeed(helper);
                            });
                });
    }

    /**
     * Drops the game does not hurt for go through, and Slow Falling counts only while it lasts.
     * Each target is four blocks above the stone floor, a drop that refuses on its own: over water,
     * over a cobweb (tagged as resetting fall damage), over powder snow for a requester in leather
     * boots, and above the plain floor for a requester with a long Slow Falling. A requester whose
     * Slow Falling ends at once is still refused.
     */
    public static void resettingLandingsAndSlowFallingAcceptADrop(final GameTestHelper helper) {
        final List<ServerPlayer[]> pairs = new ArrayList<>();
        for (int index = 0; index < 5; index++) {
            pair(helper, pairs::add);
        }
        final List<Vec3> starts = pairs.stream().map(players -> players[0].position()).toList();
        at(
                helper,
                1,
                () -> {
                    floorBelow(helper, 1);
                    helper.setBlock(new BlockPos(0, 2, 0), Blocks.WATER);
                    helper.setBlock(new BlockPos(0, 3, 2), Blocks.COBWEB);
                    helper.setBlock(new BlockPos(2, 2, 0), Blocks.POWDER_SNOW);
                    final BlockPos[] targets = {
                        new BlockPos(0, 6, 0),
                        new BlockPos(0, 6, 2),
                        new BlockPos(2, 6, 0),
                        new BlockPos(2, 6, 2),
                        new BlockPos(1, 6, 1)
                    };
                    pairs.get(2)[0].setItemSlot(
                            EquipmentSlot.FEET, new ItemStack(Items.LEATHER_BOOTS));
                    pairs.get(3)[0].addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 600));
                    pairs.get(4)[0].addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 1));
                    for (int index = 0; index < pairs.size(); index++) {
                        final ServerPlayer from = pairs.get(index)[0];
                        final ServerPlayer to = pairs.get(index)[1];
                        to.setPos(Vec3.atBottomCenterOf(helper.absolutePos(targets[index])));
                        InstantTpaWhitelist.add(to, from);
                        command(from, "tpa " + to.getScoreboardName());
                    }
                    final String[] cases = {
                        "a drop into water",
                        "a drop through a cobweb",
                        "a drop into powder snow in leather boots",
                        "a drop with a long Slow Falling"
                    };
                    for (int index = 0; index < cases.length; index++) {
                        final ServerPlayer from = pairs.get(index)[0];
                        if (!from.position().equals(pairs.get(index)[1].position())) {
                            fail(helper, cases[index] + " was refused, got " + texts(from));
                            return;
                        }
                    }
                    final ServerPlayer shortSlow = pairs.get(4)[0];
                    final ServerPlayer shortSlowTarget = pairs.get(4)[1];
                    final String refusal =
                            "[SimpleTPA] "
                                    + shortSlowTarget.getScoreboardName()
                                    + " is in the air above a long drop.";
                    if (!shortSlow.position().equals(starts.get(4))
                            || !received(shortSlow, refusal)) {
                        fail(
                                helper,
                                "a drop with a Slow Falling that ends at once was not refused, got "
                                        + shortSlow.position()
                                        + " "
                                        + texts(shortSlow));
                        return;
                    }
                    succeed(helper);
                });
    }

    /**
     * A fall that goes on below a resetting block counts again from that block's bottom, and the
     * drop check's Slow Falling and powder snow edges. Each target stands at y 6 over its own stone
     * floor: one block above a single powder snow block with four blocks of air below it (refused,
     * the fall below deals one damage); over water three blocks deep (accepted); a five block drop
     * for a requester with infinite Slow Falling (accepted); a four block drop onto powder snow for
     * a requester in leather boots who stands above its top, so it holds them (accepted). Last, a
     * target at the top of the world with 130 blocks of air below, for a requester whose Slow
     * Falling ends on the way down (refused).
     *
     * <p>The game encases the test area in barriers (TestInstanceBlockEntity.java:362-368), and the
     * roof of this empty structure is at y 8, so a target above y 6 would be inside or on it. The
     * powder snow column's floor therefore replaces the barrier below the area.
     */
    public static void fallBelowResetsAndSlowFallingEdges(final GameTestHelper helper) {
        final List<ServerPlayer[]> pairs = new ArrayList<>();
        for (int index = 0; index < 5; index++) {
            pair(helper, pairs::add);
        }
        at(
                helper,
                1,
                () -> {
                    helper.setBlock(new BlockPos(0, -1, 0), Blocks.STONE);
                    helper.setBlock(new BlockPos(0, 4, 0), Blocks.POWDER_SNOW);
                    helper.setBlock(new BlockPos(0, 0, 2), Blocks.STONE);
                    for (int y = 1; y <= 3; y++) {
                        helper.setBlock(new BlockPos(0, y, 2), Blocks.WATER);
                    }
                    helper.setBlock(new BlockPos(2, 0, 0), Blocks.STONE);
                    helper.setBlock(new BlockPos(2, 0, 2), Blocks.STONE);
                    helper.setBlock(new BlockPos(2, 1, 2), Blocks.POWDER_SNOW);
                    final ServerLevel level = helper.getLevel();
                    final BlockPos column = helper.absolutePos(new BlockPos(1, 0, 1));
                    final BlockPos top =
                            new BlockPos(column.getX(), level.getMaxY() - 2, column.getZ());
                    for (int below = 0; below <= 130; below++) {
                        if (!level.getBlockState(top.below(below)).isAir()) {
                            fail(
                                    helper,
                                    "the test needs 130 blocks of air below "
                                            + top
                                            + ", found a block at "
                                            + top.below(below));
                            return;
                        }
                    }
                    final Vec3[] targets = {
                        Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(0, 6, 0))),
                        Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(0, 6, 2))),
                        Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(2, 6, 0))),
                        Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(2, 6, 2))),
                        Vec3.atBottomCenterOf(top)
                    };
                    pairs.get(2)[0].addEffect(
                            new MobEffectInstance(
                                    MobEffects.SLOW_FALLING, MobEffectInstance.INFINITE_DURATION));
                    final ServerPlayer booted = pairs.get(3)[0];
                    booted.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.LEATHER_BOOTS));
                    standOnStone(
                            helper,
                            booted,
                            Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(5, 4, 5))));
                    pairs.get(4)[0].addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 600));
                    final List<Vec3> requesters =
                            pairs.stream().map(players -> players[0].position()).toList();
                    for (int index = 0; index < pairs.size(); index++) {
                        final ServerPlayer from = pairs.get(index)[0];
                        final ServerPlayer to = pairs.get(index)[1];
                        to.setPos(targets[index]);
                        InstantTpaWhitelist.add(to, from);
                        command(from, "tpa " + to.getScoreboardName());
                    }
                    final String[] cases = {
                        "a fall that goes on four blocks below a single powder snow block",
                        "a drop into deep water",
                        "a drop with an infinite Slow Falling",
                        "a drop onto powder snow in leather boots",
                        "a drop from the top of the world with a Slow Falling that ends mid-fall"
                    };
                    final boolean[] refused = {true, false, false, false, true};
                    final List<String> failures = new ArrayList<>();
                    for (int index = 0; index < pairs.size(); index++) {
                        final ServerPlayer from = pairs.get(index)[0];
                        final ServerPlayer to = pairs.get(index)[1];
                        if (!refused[index]) {
                            if (!from.position().equals(to.position())) {
                                failures.add(cases[index] + " was refused, got " + texts(from));
                            }
                            continue;
                        }
                        final String refusal =
                                "[SimpleTPA] "
                                        + to.getScoreboardName()
                                        + " is in the air above a long drop.";
                        if (!from.position().equals(requesters.get(index))
                                || !received(from, refusal)) {
                            failures.add(
                                    cases[index]
                                            + " was not refused, got "
                                            + from.position()
                                            + " "
                                            + texts(from));
                        }
                    }
                    if (!failures.isEmpty()) {
                        fail(helper, String.join("; ", failures));
                        return;
                    }
                    succeed(helper);
                });
    }

    /**
     * Blocks that change the damage of a landing on them are judged by their own fall damage
     * (PointedDripstoneBlock.java:54-58, HayBlock.java:17-19, HoneyBlock.java:45-54,
     * SlimeBlock.java:15-19). Each target stands at y 6 over its own block: a stalagmite tip at y
     * 4, 1.31 blocks down, which adds 2.5 blocks and doubles the damage (refused); hay at y 0 and a
     * honey block at y 1, five and 4.06 blocks down, which deal a fifth of the damage (accepted); a
     * slime block at y 0, which deals none (accepted), and the same for a sneaking requester.
     */
    public static void blocksWithTheirOwnFallDamageAreJudgedByIt(final GameTestHelper helper) {
        final List<ServerPlayer[]> pairs = new ArrayList<>();
        for (int index = 0; index < 5; index++) {
            pair(helper, pairs::add);
        }
        at(
                helper,
                1,
                () -> {
                    helper.setBlock(new BlockPos(1, 3, 1), Blocks.STONE);
                    // Pointed dripstone's default state is a stalagmite tip
                    // (SpeleothemBlock.java:63-65).
                    helper.setBlock(new BlockPos(1, 4, 1), Blocks.POINTED_DRIPSTONE);
                    helper.setBlock(new BlockPos(3, 0, 1), Blocks.HAY_BLOCK);
                    helper.setBlock(new BlockPos(5, 1, 1), Blocks.HONEY_BLOCK);
                    helper.setBlock(new BlockPos(1, 0, 3), Blocks.SLIME_BLOCK);
                    helper.setBlock(new BlockPos(3, 0, 3), Blocks.SLIME_BLOCK);
                    final BlockPos[] targets = {
                        new BlockPos(1, 6, 1),
                        new BlockPos(3, 6, 1),
                        new BlockPos(5, 6, 1),
                        new BlockPos(1, 6, 3),
                        new BlockPos(3, 6, 3)
                    };
                    pairs.get(4)[0].setShiftKeyDown(true);
                    final List<Vec3> requesters =
                            pairs.stream().map(players -> players[0].position()).toList();
                    for (int index = 0; index < pairs.size(); index++) {
                        final ServerPlayer from = pairs.get(index)[0];
                        final ServerPlayer to = pairs.get(index)[1];
                        to.setPos(Vec3.atBottomCenterOf(helper.absolutePos(targets[index])));
                        InstantTpaWhitelist.add(to, from);
                        command(from, "tpa " + to.getScoreboardName());
                    }
                    final String[] cases = {
                        "a short drop onto a stalagmite tip",
                        "a five block drop onto hay",
                        "a four block drop onto a honey block",
                        "a five block drop onto a slime block",
                        "a five block drop onto a slime block for a sneaking requester"
                    };
                    final boolean[] refused = {true, false, false, false, false};
                    final List<String> failures = new ArrayList<>();
                    for (int index = 0; index < pairs.size(); index++) {
                        final ServerPlayer from = pairs.get(index)[0];
                        final ServerPlayer to = pairs.get(index)[1];
                        if (!refused[index]) {
                            if (!from.position().equals(to.position())) {
                                failures.add(cases[index] + " was refused, got " + texts(from));
                            }
                            continue;
                        }
                        final String refusal =
                                "[SimpleTPA] "
                                        + to.getScoreboardName()
                                        + " is in the air above a long drop.";
                        if (!from.position().equals(requesters.get(index))
                                || !received(from, refusal)) {
                            failures.add(
                                    cases[index]
                                            + " was not refused, got "
                                            + from.position()
                                            + " "
                                            + texts(from));
                        }
                    }
                    if (!failures.isEmpty()) {
                        fail(helper, String.join("; ", failures));
                        return;
                    }
                    succeed(helper);
                });
    }

    /**
     * With the fall_damage game rule off the game deals no fall damage (Player.java:662-663), so a
     * target four blocks above the floor, a drop that refuses with the rule on, is reachable.
     */
    public static void fallDamageRuleOffAcceptsADrop(final GameTestHelper helper) {
        pair(
                helper,
                players -> {
                    final ServerPlayer from = players[0];
                    final ServerPlayer to = players[1];
                    at(
                            helper,
                            1,
                            () -> {
                                floorBelow(helper, 1);
                                to.setPos(
                                        Vec3.atBottomCenterOf(
                                                helper.absolutePos(new BlockPos(1, 6, 1))));
                                InstantTpaWhitelist.add(to, from);
                                final MinecraftServer server = helper.getLevel().getServer();
                                final GameRules rules = server.getGameRules();
                                final boolean fallDamage = rules.get(GameRules.FALL_DAMAGE);
                                // Set and restored within this call, so no other test sees the
                                // rule off.
                                rules.set(GameRules.FALL_DAMAGE, false, server);
                                try {
                                    command(from, "tpa " + to.getScoreboardName());
                                } finally {
                                    rules.set(GameRules.FALL_DAMAGE, fallDamage, server);
                                }
                                if (!from.position().equals(to.position())) {
                                    fail(
                                            helper,
                                            "a drop was refused while fall damage is off, got "
                                                    + texts(from));
                                    return;
                                }
                                succeed(helper);
                            });
                });
    }

    /**
     * Below the minimum build height the game deals out_of_world damage (Entity.java:599-601,
     * LivingEntity.java:2179-2180), which is no fall damage, so a drop no fall can hurt still kills
     * when nothing stops it before that height. With the fall_damage game rule off, a target over a
     * column empty down to the minimum build height is refused, while the same column with a block
     * at that height is accepted. A requester whose fall damage multiplier is 0 or who has an
     * infinite Slow Falling is refused over the empty column too. The column lies far from the
     * structure, so clearing it touches no other test.
     */
    public static void voidDropRefusedWithoutFallDamage(final GameTestHelper helper) {
        pair(
                helper,
                players -> {
                    final ServerPlayer from = players[0];
                    final ServerPlayer to = players[1];
                    final Vec3 start = from.position();
                    at(
                            helper,
                            1,
                            () -> {
                                final ServerLevel level = helper.getLevel();
                                final BlockPos column =
                                        helper.absolutePos(new BlockPos(1, 0, 1))
                                                .offset(3_000, 0, 3_000);
                                final BlockPos spot = column.atY(level.getMaxY() - 10);
                                final BlockPos bottom = column.atY(level.getMinY());
                                level.getChunkAt(spot);
                                for (int y = bottom.getY(); y <= spot.getY() + 2; y++) {
                                    level.setBlockAndUpdate(
                                            column.atY(y), Blocks.AIR.defaultBlockState());
                                }
                                to.setPos(Vec3.atBottomCenterOf(spot));
                                final AABB arrival =
                                        from.getBoundingBox()
                                                .move(to.position().subtract(from.position()));
                                InstantTpaWhitelist.add(to, from);
                                final MinecraftServer server = level.getServer();
                                final GameRules rules = server.getGameRules();
                                final boolean fallDamage = rules.get(GameRules.FALL_DAMAGE);
                                final boolean floorHurts;
                                // Set and restored within this call, so no other test sees the
                                // rule off.
                                rules.set(GameRules.FALL_DAMAGE, false, server);
                                try {
                                    command(from, "tpa " + to.getScoreboardName());
                                    level.setBlockAndUpdate(
                                            bottom, Blocks.STONE.defaultBlockState());
                                    floorHurts = Landing.dropHurts(level, from, arrival);
                                    level.setBlockAndUpdate(bottom, Blocks.AIR.defaultBlockState());
                                } finally {
                                    rules.set(GameRules.FALL_DAMAGE, fallDamage, server);
                                }
                                final String expected =
                                        "[SimpleTPA] "
                                                + to.getScoreboardName()
                                                + " is in the air above the void, so your TP request was not accepted automatically.";
                                if (!from.position().equals(start)) {
                                    fail(
                                            helper,
                                            "teleported over the void while fall damage is off");
                                    return;
                                }
                                if (!pending(to, from)) {
                                    fail(helper, "the request over the void closed");
                                    return;
                                }
                                if (!received(from, expected)) {
                                    fail(
                                            helper,
                                            "not told \"" + expected + "\", got " + texts(from));
                                    return;
                                }
                                if (floorHurts) {
                                    fail(
                                            helper,
                                            "a drop onto the block at the minimum build height was"
                                                    + " refused while fall damage is off");
                                    return;
                                }
                                final AttributeInstance multiplier =
                                        from.getAttribute(Attributes.FALL_DAMAGE_MULTIPLIER);
                                if (multiplier == null) {
                                    fail(helper, "the requester has no fall damage multiplier");
                                    return;
                                }
                                final double baseMultiplier = multiplier.getBaseValue();
                                multiplier.setBaseValue(0.0);
                                if (!Landing.dropHurts(level, from, arrival)) {
                                    fail(
                                            helper,
                                            "a drop into the void passed for a fall damage"
                                                    + " multiplier of 0");
                                    return;
                                }
                                multiplier.setBaseValue(baseMultiplier);
                                from.addEffect(
                                        new MobEffectInstance(
                                                MobEffects.SLOW_FALLING,
                                                MobEffectInstance.INFINITE_DURATION));
                                if (!Landing.dropHurts(level, from, arrival)) {
                                    fail(
                                            helper,
                                            "a drop into the void passed for an infinite"
                                                    + " Slow Falling");
                                    return;
                                }
                                succeed(helper);
                            });
                });
    }

    /**
     * A drop that leaves the requester held in powder snow is refused unless they wear leather
     * boots, which let them climb out (PowderSnowBlock.java:59-60, 139-145;
     * LivingEntity.java:2665). Each target stands at y 6 over its own column on a stone floor at y
     * 0: two blocks of powder snow (refused); one block of powder snow (refused); one block of
     * powder snow for a requester in a leather helmet, which stops freezing but not the hold
     * (refused); two blocks of powder snow for a requester in leather boots who stands above their
     * top (accepted); and powder snow at y 2 over air, which the requester sinks through to stand
     * with only their head in it, a one block fall below it (accepted). An infinite Slow Falling,
     * which no fall can hurt, and /tpasafety off still end held in the first column (refused).
     */
    public static void powderSnowHoldsARequesterWithoutLeatherBoots(final GameTestHelper helper) {
        final List<ServerPlayer[]> pairs = new ArrayList<>();
        for (int index = 0; index < 5; index++) {
            pair(helper, pairs::add);
        }
        at(
                helper,
                1,
                () -> {
                    final int[][] columns = {{0, 0}, {2, 0}, {4, 0}, {0, 2}, {2, 2}};
                    final int[][] snow = {{1, 2}, {1, 1}, {1, 1}, {1, 2}, {2, 2}};
                    for (int index = 0; index < columns.length; index++) {
                        final int x = columns[index][0];
                        final int z = columns[index][1];
                        helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
                        for (int y = snow[index][0]; y <= snow[index][1]; y++) {
                            helper.setBlock(new BlockPos(x, y, z), Blocks.POWDER_SNOW);
                        }
                    }
                    pairs.get(2)[0].setItemSlot(
                            EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
                    final ServerPlayer booted = pairs.get(3)[0];
                    booted.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.LEATHER_BOOTS));
                    standOnStone(
                            helper,
                            booted,
                            Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(5, 4, 5))));
                    final List<Vec3> requesters =
                            pairs.stream().map(players -> players[0].position()).toList();
                    for (int index = 0; index < pairs.size(); index++) {
                        final ServerPlayer from = pairs.get(index)[0];
                        final ServerPlayer to = pairs.get(index)[1];
                        to.setPos(
                                Vec3.atBottomCenterOf(
                                        helper.absolutePos(
                                                new BlockPos(
                                                        columns[index][0], 6, columns[index][1]))));
                        InstantTpaWhitelist.add(to, from);
                        command(from, "tpa " + to.getScoreboardName());
                    }
                    final String[] cases = {
                        "a drop into two blocks of powder snow",
                        "a drop into one block of powder snow",
                        "a drop into powder snow in a leather helmet",
                        "a drop into powder snow in leather boots",
                        "a drop through powder snow that ends below it"
                    };
                    final boolean[] refused = {true, true, true, false, false};
                    final List<String> failures = new ArrayList<>();
                    for (int index = 0; index < pairs.size(); index++) {
                        final ServerPlayer from = pairs.get(index)[0];
                        final ServerPlayer to = pairs.get(index)[1];
                        if (!refused[index]) {
                            if (!from.position().equals(to.position())) {
                                failures.add(cases[index] + " was refused, got " + texts(from));
                            }
                            continue;
                        }
                        final String refusal =
                                "[SimpleTPA] "
                                        + to.getScoreboardName()
                                        + " is somewhere unsafe, so your TP request was not accepted automatically.";
                        if (!from.position().equals(requesters.get(index))
                                || !received(from, refusal)) {
                            failures.add(
                                    cases[index]
                                            + " was not refused, got "
                                            + from.position()
                                            + " "
                                            + texts(from));
                        }
                    }
                    final ServerPlayer slowFaller = pairs.get(0)[0];
                    slowFaller.addEffect(
                            new MobEffectInstance(
                                    MobEffects.SLOW_FALLING, MobEffectInstance.INFINITE_DURATION));
                    SafetyPreference.setRefusesDangerousDrop(slowFaller, false);
                    expectReason(
                            failures,
                            "powder snow with an infinite Slow Falling",
                            slowFaller,
                            pairs.get(0)[1],
                            Optional.of("somewhere unsafe"));
                    SafetyPreference.setRefusesDangerousDrop(slowFaller, true);
                    if (!failures.isEmpty()) {
                        fail(helper, String.join("; ", failures));
                        return;
                    }
                    succeed(helper);
                });
    }

    /**
     * The block a long fall ends on or in decides, however deep it lies. A target twelve blocks
     * above the block below: stone refuses, water above it (Entity.java:1684-1689) or a slime block
     * (SlimeBlock.java:15-19) accepts, also when only the edge of the player's box is over the
     * slime. A target 150 blocks above magma is refused as unsafe for a requester with the drop
     * check off. Powder snow below y 0 is found from a height where the landing height rounds down.
     * The columns lie far from the structure, so clearing them touches no other test.
     */
    public static void deepLandingsAreFound(final GameTestHelper helper) {
        pair(
                helper,
                players -> {
                    final ServerPlayer from = players[0];
                    final ServerPlayer to = players[1];
                    final ServerLevel level = helper.getLevel();
                    final BlockPos column =
                            helper.absolutePos(new BlockPos(1, 0, 1)).offset(3_100, 0, 3_100);
                    final BlockPos spot = column.atY(level.getMaxY() - 10);
                    level.getChunkAt(spot);
                    for (int y = level.getMinY(); y <= spot.getY() + 2; y++) {
                        level.setBlockAndUpdate(column.atY(y), Blocks.AIR.defaultBlockState());
                        level.setBlockAndUpdate(
                                column.atY(y).east(), Blocks.AIR.defaultBlockState());
                    }
                    to.setPos(Vec3.atBottomCenterOf(spot));
                    final BlockPos floor = spot.below(13);
                    final List<String> failures = new ArrayList<>();
                    level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
                    expectReason(
                            failures,
                            "stone",
                            from,
                            to,
                            Optional.of("in the air above a long drop"));
                    level.setBlockAndUpdate(floor.above(), Blocks.WATER.defaultBlockState());
                    expectReason(failures, "water", from, to, Optional.empty());
                    level.setBlockAndUpdate(floor.above(), Blocks.AIR.defaultBlockState());
                    level.setBlockAndUpdate(floor, Blocks.SLIME_BLOCK.defaultBlockState());
                    expectReason(failures, "slime", from, to, Optional.empty());
                    level.setBlockAndUpdate(floor, Blocks.AIR.defaultBlockState());
                    level.setBlockAndUpdate(floor.east(), Blocks.SLIME_BLOCK.defaultBlockState());
                    to.setPos(Vec3.atBottomCenterOf(spot).add(0.45, 0.0, 0.0));
                    expectReason(failures, "the edge of slime", from, to, Optional.empty());
                    level.setBlockAndUpdate(floor.east(), Blocks.AIR.defaultBlockState());
                    to.setPos(Vec3.atBottomCenterOf(spot));
                    level.setBlockAndUpdate(
                            spot.below(151), Blocks.MAGMA_BLOCK.defaultBlockState());
                    SafetyPreference.setRefusesDangerousDrop(from, false);
                    expectReason(failures, "deep magma", from, to, Optional.of("somewhere unsafe"));
                    SafetyPreference.setRefusesDangerousDrop(from, true);
                    // From y 3.15 to -1.0, the sum of start and fall comes out just below -1.0.
                    level.setBlockAndUpdate(column.atY(-2), Blocks.STONE.defaultBlockState());
                    level.setBlockAndUpdate(column.atY(-1), Blocks.POWDER_SNOW.defaultBlockState());
                    to.setPos(Vec3.atBottomCenterOf(column).with(Direction.Axis.Y, 3.15));
                    expectReason(
                            failures,
                            "powder snow below y 0",
                            from,
                            to,
                            Optional.of("somewhere unsafe"));
                    if (failures.isEmpty()) {
                        succeed(helper);
                    } else {
                        fail(helper, String.join("; ", failures));
                    }
                });
    }

    private static void expectReason(
            final List<String> failures,
            final String landing,
            final ServerPlayer from,
            final ServerPlayer to,
            final Optional<String> expected) {
        final Optional<String> reason = TPRequestCommand.blockedReason(from, to);
        if (!reason.equals(expected)) {
            failures.add("over " + landing + ": expected " + expected + ", got " + reason);
        }
    }

    /**
     * A requester with an infinite Levitation never falls (LivingEntity.java:3119-3120), so a long
     * drop below the target does not refuse them; a requester whose Levitation runs out falls once
     * it does, and is refused. Both targets stand at y 6, four blocks above the stone floor.
     */
    public static void infiniteLevitationSkipsTheDropCheck(final GameTestHelper helper) {
        final List<ServerPlayer[]> pairs = new ArrayList<>();
        for (int index = 0; index < 2; index++) {
            pair(helper, pairs::add);
        }
        at(
                helper,
                1,
                () -> {
                    floorBelow(helper, 1);
                    pairs.get(0)[0].addEffect(
                            new MobEffectInstance(
                                    MobEffects.LEVITATION, MobEffectInstance.INFINITE_DURATION));
                    pairs.get(1)[0].addEffect(new MobEffectInstance(MobEffects.LEVITATION, 200));
                    final List<Vec3> requesters =
                            pairs.stream().map(players -> players[0].position()).toList();
                    final BlockPos[] targets = {new BlockPos(0, 6, 0), new BlockPos(2, 6, 2)};
                    for (int index = 0; index < pairs.size(); index++) {
                        final ServerPlayer from = pairs.get(index)[0];
                        final ServerPlayer to = pairs.get(index)[1];
                        to.setPos(Vec3.atBottomCenterOf(helper.absolutePos(targets[index])));
                        InstantTpaWhitelist.add(to, from);
                        command(from, "tpa " + to.getScoreboardName());
                    }
                    final ServerPlayer floating = pairs.get(0)[0];
                    if (!floating.position().equals(pairs.get(0)[1].position())) {
                        fail(
                                helper,
                                "a requester with an infinite Levitation was refused, got "
                                        + texts(floating));
                        return;
                    }
                    final ServerPlayer falling = pairs.get(1)[0];
                    final String refusal =
                            "[SimpleTPA] "
                                    + pairs.get(1)[1].getScoreboardName()
                                    + " is in the air above a long drop.";
                    if (!falling.position().equals(requesters.get(1))
                            || !received(falling, refusal)) {
                        fail(
                                helper,
                                "a requester whose Levitation runs out was not refused, got "
                                        + falling.position()
                                        + " "
                                        + texts(falling));
                        return;
                    }
                    succeed(helper);
                });
    }

    /**
     * A creative requester skips the landing checks a survival one is held to: they are put in the
     * air above a long drop, and on a spot the spot checks call unsafe.
     */
    public static void creativeSkipsLandingChecks(final GameTestHelper helper) {
        final List<ServerPlayer[]> pairs = new ArrayList<>();
        for (int index = 0; index < 4; index++) {
            pair(helper, pairs::add);
        }
        final List<Vec3> starts = pairs.stream().map(players -> players[0].position()).toList();
        at(
                helper,
                1,
                () -> {
                    floorBelow(helper, 1);
                    helper.setBlock(new BlockPos(5, 1, 5), Blocks.MAGMA_BLOCK);
                    for (int index = 0; index < pairs.size(); index++) {
                        final ServerPlayer to = pairs.get(index)[1];
                        if (index < 2) {
                            to.setPos(
                                    Vec3.atBottomCenterOf(
                                            helper.absolutePos(new BlockPos(1, 6, 1))));
                        } else {
                            to.setPos(
                                    Vec3.atBottomCenterOf(
                                            helper.absolutePos(new BlockPos(5, 2, 5))));
                        }
                        if (index == 1 || index == 3) {
                            fixture(pairs.get(index)[0]).gameMode(GameType.CREATIVE);
                        }
                        InstantTpaWhitelist.add(to, pairs.get(index)[0]);
                        command(pairs.get(index)[0], "tpa " + to.getScoreboardName());
                    }
                });
        at(
                helper,
                2,
                () -> {
                    final String drop = " is in the air above a long drop.";
                    final String unsafe =
                            " is somewhere unsafe, so your TP request was not accepted automatically.";
                    final String[][] refusals = {
                        {drop, "a survival requester over a long drop was not refused"},
                        {null, "a creative requester over a long drop was refused"},
                        {unsafe, "a survival requester on a dangerous block was not refused"},
                        {null, "a creative requester on a dangerous block was refused"}
                    };
                    for (int index = 0; index < pairs.size(); index++) {
                        final ServerPlayer from = pairs.get(index)[0];
                        final boolean moved = !from.position().equals(starts.get(index));
                        final String refusal = refusals[index][0];
                        if ((refusal == null) != moved) {
                            fail(
                                    helper,
                                    refusals[index][1]
                                            + ", got "
                                            + from.position()
                                            + " "
                                            + texts(from));
                            return;
                        }
                        if (refusal != null
                                && !received(
                                        from,
                                        "[SimpleTPA] "
                                                + pairs.get(index)[1].getScoreboardName()
                                                + refusal)) {
                            fail(helper, "not told \"" + refusal + "\", got " + texts(from));
                            return;
                        }
                    }
                    succeed(helper);
                });
    }

    /** /tpasafety shows the default, turns the check off and on, and says which it is. */
    public static void safetyCommandShowsAndSets(final GameTestHelper helper) {
        pair(
                helper,
                players -> {
                    final ServerPlayer from = players[0];
                    at(
                            helper,
                            1,
                            () -> {
                                command(from, "tpasafety");
                                if (!received(
                                        from,
                                        "[SimpleTPA] Your TP requests wait while the player you teleport to is in the air above a long drop.")) {
                                    fail(helper, "the default is not on, got " + texts(from));
                                    return;
                                }
                                fixture(from).clearMessages();
                                command(from, "tpasafety off");
                                if (!received(
                                        from,
                                        "[SimpleTPA] Your TP requests go through while the player you teleport to is in the air above a long drop, so you will fall when you arrive.")) {
                                    fail(helper, "no safety-off message, got " + texts(from));
                                    return;
                                }
                                fixture(from).clearMessages();
                                command(from, "tpasafety");
                                if (!received(
                                        from,
                                        "[SimpleTPA] Your TP requests do not wait while the player you teleport to is in the air above a long drop.")) {
                                    fail(helper, "the choice was not shown, got " + texts(from));
                                    return;
                                }
                                fixture(from).clearMessages();
                                command(from, "tpasafety on");
                                if (!received(
                                        from,
                                        "[SimpleTPA] Your TP requests wait while the player you teleport to is in the air above a long drop.")) {
                                    fail(helper, "no safety-on message, got " + texts(from));
                                    return;
                                }
                                fixture(from).clearMessages();
                                command(from, "tpasafety on");
                                final Outbound sent = outbound(from);
                                if (!sent.messages()
                                        .equals(
                                                List.of(
                                                        "[SimpleTPA] Your TP requests wait while the player you teleport to is in the air above a long drop."))) {
                                    fail(
                                            helper,
                                            "turning on what is on must show it once, got "
                                                    + sent.messages());
                                    return;
                                }
                                if (sent.clicks() != 1) {
                                    fail(
                                            helper,
                                            "turning on what is on must click once, got "
                                                    + sent.clicks());
                                    return;
                                }
                                succeed(helper);
                            });
                });
    }

    private record Outbound(List<String> messages, int clicks) {}

    /**
     * The chat messages and UI clicks sent to {@code player} since their connection was last
     * drained. Reading the connection takes the messages away from {@link GameTestPlayer#messages}.
     */
    private static Outbound outbound(final ServerPlayer player) {
        final EmbeddedChannel channel = fixture(player).channel();
        channel.runPendingTasks();
        channel.flushOutbound();
        final List<String> messages = new ArrayList<>();
        int clicks = 0;
        Object packet;
        while ((packet = channel.readOutbound()) != null) {
            if (packet instanceof ClientboundSystemChatPacket(Component content, boolean overlay)) {
                if (!overlay) {
                    messages.add(content.getString());
                }
            } else if (packet instanceof ClientboundSoundPacket sound
                    && sound.getSound().value() == SoundEvents.UI_BUTTON_CLICK.value()) {
                clicks++;
            }
            ReferenceCountUtil.release(packet);
        }
        return new Outbound(messages, clicks);
    }

    /**
     * One sender-receiver pair per state. {@code act} runs in tick 1; a tick later the sender must
     * not have moved, the request must still be open and {@code toldWho} must have been sent {@code
     * message}.
     */
    private static void checkBlocked(
            final GameTestHelper helper,
            final List<Blocked> states,
            final BiConsumer<Blocked, ServerPlayer[]> act,
            final BiFunction<Blocked, ServerPlayer[], String> message,
            final Function<ServerPlayer[], ServerPlayer> toldWho) {
        final List<ServerPlayer[]> pairs = new ArrayList<>();
        states.forEach(ignored -> pair(helper, pairs::add));
        final List<Vec3> starts = pairs.stream().map(players -> players[0].position()).toList();
        at(
                helper,
                1,
                () -> {
                    for (int i = 0; i < states.size(); i++) {
                        act.accept(states.get(i), pairs.get(i));
                    }
                });
        at(
                helper,
                2,
                () -> {
                    for (int i = 0; i < states.size(); i++) {
                        final Blocked blocked = states.get(i);
                        final ServerPlayer[] players = pairs.get(i);
                        final String expected = "[SimpleTPA] " + message.apply(blocked, players);
                        final ServerPlayer told = toldWho.apply(players);
                        if (!players[0].position().equals(starts.get(i))) {
                            fail(helper, "teleported while " + blocked.reason());
                            return;
                        }
                        if (!pending(players[1], players[0])) {
                            fail(helper, "the request closed while " + blocked.reason());
                            return;
                        }
                        if (!received(told, expected)) {
                            fail(helper, "not told \"" + expected + "\", got " + texts(told));
                            return;
                        }
                    }
                    succeed(helper);
                });
    }

    public static void requestButtons(final GameTestHelper helper) {
        pair(
                helper,
                players -> {
                    final String sender = players[0].getScoreboardName();
                    final UUID senderId = players[0].getUUID();
                    players[0].setPos(new Vec3(0, 0, 0));
                    standOnStone(helper, players[1], new Vec3(10, 10, 10));
                    command(players[0], "tpa " + players[1].getScoreboardName());
                    at(
                            helper,
                            2,
                            () -> {
                                final Component notice =
                                        messages(players[1]).stream()
                                                .filter(
                                                        message ->
                                                                message.getString()
                                                                        .contains(
                                                                                "has sent you a TP request"))
                                                .findFirst()
                                                .orElse(null);
                                if (notice == null) {
                                    fail(helper, "receiver got no request notice");
                                    return;
                                }
                                final String expectedText =
                                        "[SimpleTPA] "
                                                + sender
                                                + " has sent you a TP request. Use /tpaccept to accept, or /tpdeny to deny. [ACCEPT] [DENY]";
                                if (!notice.getString().equals(expectedText)) {
                                    fail(helper, "notice text was \"" + notice.getString() + "\"");
                                    return;
                                }
                                final String accept =
                                        checkButton(
                                                notice,
                                                "[ACCEPT]",
                                                ChatFormatting.GREEN,
                                                "/tpaccept " + senderId,
                                                "Accept this request");
                                final String deny =
                                        checkButton(
                                                notice,
                                                "[DENY]",
                                                ChatFormatting.RED,
                                                "/tpdeny " + senderId,
                                                "Deny this request");
                                if (accept != null || deny != null) {
                                    fail(helper, accept != null ? accept : deny);
                                    return;
                                }
                                final List<String> offered = suggestions(players[1], "tpaccept ");
                                if (!offered.equals(List.of(sender))) {
                                    fail(helper, "/tpaccept suggested " + offered);
                                    return;
                                }
                                // Run what the [ACCEPT] button would send, without the leading
                                // slash like the client does.
                                command(players[1], "tpaccept " + senderId);
                            });
                    at(
                            helper,
                            4,
                            () -> {
                                if (players[0].blockPosition().equals(players[1].blockPosition())) {
                                    succeed(helper);
                                } else {
                                    fail(helper, "[ACCEPT] button command did not teleport");
                                }
                            });
                });
    }

    public static void tpautoAlias(final GameTestHelper helper) {
        pair(
                helper,
                players -> {
                    final var dispatcher =
                            helper.getLevel().getServer().getCommands().getDispatcher();
                    final var subcommands =
                            dispatcher
                                    .getCompletionSuggestions(
                                            dispatcher.parse(
                                                    "tpauto ",
                                                    players[1].createCommandSourceStack()))
                                    .join()
                                    .getList()
                                    .stream()
                                    .map(suggestion -> suggestion.getText())
                                    .collect(Collectors.toSet());
                    if (!subcommands.containsAll(Set.of("*", "list", "add", "remove", "clear"))) {
                        fail(helper, "/tpauto suggested " + subcommands);
                        return;
                    }
                    final boolean playerSuggested =
                            dispatcher
                                    .getCompletionSuggestions(
                                            dispatcher.parse(
                                                    "tpauto add ",
                                                    players[1].createCommandSourceStack()))
                                    .join()
                                    .getList()
                                    .stream()
                                    .anyMatch(
                                            suggestion ->
                                                    suggestion
                                                            .getText()
                                                            .equals(
                                                                    players[0]
                                                                            .getScoreboardName()));
                    if (!playerSuggested) {
                        fail(
                                helper,
                                "/tpauto add did not suggest " + players[0].getScoreboardName());
                        return;
                    }
                    at(
                            helper,
                            1,
                            () ->
                                    command(
                                            players[1],
                                            "tpauto add " + players[0].getScoreboardName()));
                    at(
                            helper,
                            2,
                            () -> {
                                players[0].setPos(new Vec3(0, 0, 0));
                                standOnStone(helper, players[1], new Vec3(10, 10, 10));
                                command(players[0], "tpa " + players[1].getScoreboardName());
                            });
                    at(
                            helper,
                            4,
                            () -> {
                                if (!InstantTpaWhitelist.list(players[1])
                                        .equals(List.of(players[0].getScoreboardName()))) {
                                    fail(helper, "/tpauto add did not whitelist the sender");
                                } else if (!players[0]
                                        .blockPosition()
                                        .equals(players[1].blockPosition())) {
                                    fail(helper, "/tpauto whitelist did not auto accept");
                                } else {
                                    succeed(helper);
                                }
                            });
                });
    }

    /** A whitelisted player who went offline can be removed by name, in any case. */
    public static void removeOfflinePlayer(final GameTestHelper helper) {
        pair(
                helper,
                players -> {
                    final String friend = players[0].getScoreboardName();
                    at(helper, 1, () -> command(players[1], "tpautoaccept add " + friend));
                    at(
                            helper,
                            2,
                            () -> {
                                fixture(players[0]).close();
                                final List<String> offered =
                                        suggestions(players[1], "tpautoaccept remove ");
                                if (!offered.equals(List.of(friend))) {
                                    fail(helper, "/tpautoaccept remove suggested " + offered);
                                    return;
                                }
                                command(
                                        players[1],
                                        "tpautoaccept remove " + friend.toUpperCase(Locale.ROOT));
                            });
                    at(
                            helper,
                            3,
                            () -> {
                                if (!InstantTpaWhitelist.list(players[1]).isEmpty()) {
                                    fail(
                                            helper,
                                            "an offline player was not removed, got "
                                                    + texts(players[1]));
                                } else if (!received(
                                        players[1],
                                        "[SimpleTPA] "
                                                + friend
                                                + " was removed from your auto-accept whitelist.")) {
                                    fail(helper, "owner was not told, got " + texts(players[1]));
                                } else {
                                    succeed(helper);
                                }
                            });
                });
    }

    /** A whitelisted player who joins under a new name is listed under that name. */
    public static void whitelistNamesFollowRenames(final GameTestHelper helper) {
        final int id = ++playerPairCounter;
        final ServerPlayer owner = player(helper, "owner" + id);
        final UUID friendId = UUID.randomUUID();
        final ServerPlayer friend = player(helper, "carl" + id, friendId);
        InstantTpaWhitelist.add(owner, friend);
        fixture(friend).close();
        player(helper, "bob" + id, friendId);
        at(
                helper,
                1,
                () -> {
                    final List<String> listed = InstantTpaWhitelist.list(owner);
                    if (!listed.equals(List.of("bob" + id))) {
                        fail(helper, "the whitelist still lists " + listed);
                    } else {
                        succeed(helper);
                    }
                });
    }

    /**
     * After two renames, {@code remove <name>} takes the online player with that name, not the
     * offline player whose entry was stored under it. The join hook gives both entries the name
     * {@code bob} before the removal, so a remove that tried stored names first would meet an
     * ambiguous name and fail this test whatever order the whitelist keeps its entries in.
     */
    public static void removePrefersOnlinePlayer(final GameTestHelper helper) {
        final int id = ++playerPairCounter;
        final String bob = "bob" + id;
        final ServerPlayer owner = player(helper, "owner" + id);
        final ServerPlayer formerBob = player(helper, bob);
        final UUID nowBobId = UUID.randomUUID();
        final ServerPlayer carl = player(helper, "carl" + id, nowBobId);
        InstantTpaWhitelist.add(owner, formerBob);
        InstantTpaWhitelist.add(owner, carl);
        fixture(formerBob).close();
        fixture(carl).close();
        final ServerPlayer nowBob = player(helper, bob, nowBobId);
        at(helper, 1, () -> command(owner, "tpautoaccept remove " + bob));
        at(
                helper,
                2,
                () -> {
                    final List<String> listed = InstantTpaWhitelist.list(owner);
                    if (InstantTpaWhitelist.allows(owner, nowBob)) {
                        fail(
                                helper,
                                "the online " + bob + " is still whitelisted: " + texts(owner));
                    } else if (listed.size() != 1) {
                        fail(helper, "remove did not take exactly one entry: " + listed);
                    } else if (!received(
                            owner,
                            "[SimpleTPA] "
                                    + bob
                                    + " was removed from your auto-accept whitelist.")) {
                        fail(helper, "owner was not told, got " + texts(owner));
                    } else {
                        succeed(helper);
                    }
                });
    }

    /**
     * Two offline players stored under one name: {@code remove <name>} takes neither and names both
     * UUIDs, and {@code list} and the suggestions tell the two apart.
     */
    public static void ambiguousNameIsNotRemoved(final GameTestHelper helper) {
        final int id = ++playerPairCounter;
        final String bob = "bob" + id;
        final ServerPlayer owner = player(helper, "owner" + id);
        final UUID firstId = UUID.randomUUID();
        final UUID secondId = UUID.randomUUID();
        final ServerPlayer first = player(helper, bob, firstId);
        final ServerPlayer second = player(helper, "carl" + id, secondId);
        InstantTpaWhitelist.add(owner, first);
        InstantTpaWhitelist.add(owner, second);
        fixture(first).close();
        fixture(second).close();
        fixture(player(helper, bob, secondId)).close();
        final List<String> ids =
                Stream.of(firstId, secondId)
                        .map(UUID::toString)
                        .sorted(String.CASE_INSENSITIVE_ORDER)
                        .toList();
        at(helper, 1, () -> command(owner, "tpautoaccept remove " + bob));
        at(
                helper,
                2,
                () -> {
                    final List<String> listed = InstantTpaWhitelist.list(owner);
                    final List<String> offered = suggestions(owner, "tpautoaccept remove ");
                    if (listed.size() != 2) {
                        fail(helper, "remove took an entry of an ambiguous name: " + listed);
                    } else if (!listed.equals(
                            ids.stream().map(uuid -> bob + " (" + uuid + ")").toList())) {
                        fail(helper, "list does not tell the two apart: " + listed);
                    } else if (!offered.equals(ids)) {
                        fail(helper, "remove suggested " + offered);
                    } else if (texts(owner).stream()
                            .noneMatch(
                                    text ->
                                            text.contains("more than one")
                                                    && text.contains(ids.get(0))
                                                    && text.contains(ids.get(1)))) {
                        fail(helper, "owner was not given the UUIDs, got " + texts(owner));
                    } else {
                        succeed(helper);
                    }
                });
    }

    public static void acceptAllNeedsConfirmation(final GameTestHelper helper) {
        pair(
                helper,
                players -> {
                    at(helper, 1, () -> runAs(helper, players[0], players[1], "tpauto"));
                    at(
                            helper,
                            2,
                            () -> {
                                players[0].setPos(new Vec3(0, 0, 0));
                                standOnStone(helper, players[1], new Vec3(10, 10, 10));
                                command(players[0], "tpa " + players[1].getScoreboardName());
                            });
                    at(
                            helper,
                            4,
                            () -> {
                                if (InstantTpaWhitelist.acceptsAll(players[1])) {
                                    fail(helper, "a single /tpauto turned accept-all on");
                                } else if (!received(
                                                players[1],
                                                "[SimpleTPA] Warning: accept-all lets anyone on the server teleport to you at any time without asking.")
                                        || !received(
                                                players[1],
                                                "Run /tpautoaccept * again within 30 seconds to turn it on.")) {
                                    fail(helper, "no accept-all warning, got " + texts(players[1]));
                                } else if (fixture(players[1]).clicks() != 1) {
                                    fail(helper, "only the request may click for its receiver");
                                } else if (!players[0]
                                        .blockPosition()
                                        .equals(new BlockPos(0, 0, 0))) {
                                    fail(helper, "unconfirmed accept-all teleported the requester");
                                } else {
                                    succeed(helper);
                                }
                            });
                });
    }

    public static void acceptAllConfirmationExpires(final GameTestHelper helper) {
        pair(
                helper,
                players -> {
                    final int secondRun = 2 + TPAutoAcceptCommand.CONFIRM_WINDOW_TICKS + 2;
                    at(helper, 2, () -> command(players[1], "tpautoaccept *"));
                    at(
                            helper,
                            secondRun,
                            () -> {
                                fixture(players[1]).clearMessages();
                                command(players[1], "tpautoaccept *");
                            });
                    at(
                            helper,
                            secondRun + 2,
                            () -> {
                                if (InstantTpaWhitelist.acceptsAll(players[1])) {
                                    fail(helper, "a run after the window confirmed accept-all");
                                } else if (!received(
                                        players[1],
                                        "Run /tpautoaccept * again within 30 seconds to turn it on.")) {
                                    fail(
                                            helper,
                                            "late run did not warn again, got "
                                                    + texts(players[1]));
                                } else {
                                    succeed(helper);
                                }
                            });
                });
    }

    public static void acceptAllTeleports(final GameTestHelper helper) {
        pair(
                helper,
                players -> {
                    at(helper, 1, () -> command(players[1], "tpautoaccept"));
                    at(helper, 2, () -> command(players[1], "tpautoaccept"));
                    at(
                            helper,
                            3,
                            () -> {
                                players[0].setPos(new Vec3(0, 0, 0));
                                standOnStone(helper, players[1], new Vec3(10, 10, 10));
                                command(players[0], "tpa " + players[1].getScoreboardName());
                            });
                    at(
                            helper,
                            5,
                            () -> {
                                if (!received(
                                        players[1],
                                        "[SimpleTPA] Accept-all is now On. Anyone on the server can teleport to you without asking. Run /tpautoaccept * again to turn it off.")) {
                                    fail(
                                            helper,
                                            "no accept-all confirmation, got " + texts(players[1]));
                                } else if (!InstantTpaWhitelist.list(players[1]).isEmpty()) {
                                    fail(helper, "accept-all changed the whitelist");
                                } else if (!players[0]
                                        .blockPosition()
                                        .equals(players[1].blockPosition())) {
                                    fail(
                                            helper,
                                            "accept-all did not teleport a requester who is not whitelisted");
                                } else {
                                    succeed(helper);
                                }
                            });
                });
    }

    public static void acceptAllToggleOff(final GameTestHelper helper) {
        pair(
                helper,
                players -> {
                    at(helper, 1, () -> command(players[1], "tpauto *"));
                    at(helper, 2, () -> command(players[1], "tpauto *"));
                    at(helper, 3, () -> command(players[1], "tpauto *"));
                    at(
                            helper,
                            4,
                            () -> {
                                players[0].setPos(new Vec3(0, 0, 0));
                                standOnStone(helper, players[1], new Vec3(10, 10, 10));
                                command(players[0], "tpa " + players[1].getScoreboardName());
                            });
                    at(
                            helper,
                            6,
                            () -> {
                                if (InstantTpaWhitelist.acceptsAll(players[1])) {
                                    fail(helper, "third run did not turn accept-all off");
                                } else if (!received(
                                        players[1],
                                        "[SimpleTPA] Accept-all is now Off. Only players on your auto-accept whitelist can teleport to you without asking.")) {
                                    fail(
                                            helper,
                                            "no accept-all off message, got " + texts(players[1]));
                                } else if (!players[0]
                                        .blockPosition()
                                        .equals(new BlockPos(0, 0, 0))) {
                                    fail(
                                            helper,
                                            "requester teleported after accept-all was turned off");
                                } else {
                                    succeed(helper);
                                }
                            });
                });
    }

    /** Runs in one step, because the config is shared with tests that run alongside. */
    public static void acceptAllWhileAutoAcceptDisabled(final GameTestHelper helper) {
        pair(
                helper,
                players -> {
                    at(
                            helper,
                            1,
                            () -> {
                                SimpleTPAConfigManager.config().setAutoAccept(false);
                                try {
                                    command(players[1], "tpauto");
                                    command(players[1], "tpauto");
                                    players[0].setPos(new Vec3(0, 0, 0));
                                    standOnStone(helper, players[1], new Vec3(10, 10, 10));
                                    command(players[0], "tpa " + players[1].getScoreboardName());
                                    if (!InstantTpaWhitelist.acceptsAll(players[1])) {
                                        fail(helper, "accept-all was not turned on");
                                    } else if (!received(
                                            players[1],
                                            "It has no effect while auto-accept is turned off on this server.")) {
                                        fail(helper, "no config note, got " + texts(players[1]));
                                    } else if (!players[0]
                                                    .blockPosition()
                                                    .equals(new BlockPos(0, 0, 0))
                                            || !pending(players[1], players[0])) {
                                        fail(helper, "accept-all bypassed auto_accept disabled");
                                    } else {
                                        succeed(helper);
                                    }
                                } finally {
                                    SimpleTPAConfigManager.config().setAutoAccept(true);
                                }
                            });
                });
    }

    /** Everything runs in one server tick, so other tests' entries round-trip unchanged. */
    public static void acceptAllPersistence(final GameTestHelper helper) {
        pair(
                helper,
                players -> {
                    at(
                            helper,
                            1,
                            () -> {
                                command(players[1], "tpautoaccept");
                                command(players[1], "tpautoaccept");
                                command(
                                        players[0],
                                        "tpautoaccept add " + players[1].getScoreboardName());
                            });
                    at(
                            helper,
                            3,
                            () -> {
                                final Path file = whitelistFile();
                                final UUID legacyOwner = UUID.randomUUID();
                                final UUID legacyAllowed = UUID.randomUUID();
                                final JsonObject saved;
                                try {
                                    InstantTpaWhitelist.save();
                                    saved =
                                            JsonParser.parseString(Files.readString(file))
                                                    .getAsJsonObject();
                                    final JsonArray legacy = new JsonArray();
                                    final JsonObject entry = new JsonObject();
                                    entry.addProperty("uuid", legacyAllowed.toString());
                                    entry.addProperty("name", "legacyFriend");
                                    legacy.add(entry);
                                    saved.add(legacyOwner.toString(), legacy);
                                    Files.writeString(file, saved.toString());
                                } catch (IOException exception) {
                                    throw new IllegalStateException(exception);
                                }

                                final JsonArray acceptAllEntries =
                                        saved.getAsJsonArray(players[1].getUUID().toString());
                                if (acceptAllEntries == null
                                        || acceptAllEntries.size() != 1
                                        || !acceptAllEntries
                                                .get(0)
                                                .getAsJsonObject()
                                                .get("uuid")
                                                .getAsString()
                                                .equals(InstantTpaWhitelist.ACCEPT_ALL_MARKER)) {
                                    fail(helper, "accept-all was saved as " + acceptAllEntries);
                                    return;
                                }

                                InstantTpaWhitelist.setAcceptAll(players[1], false);
                                InstantTpaWhitelist.clear(players[0]);
                                InstantTpaWhitelist.load(file);
                                InstantTpaWhitelist.save();

                                final ServerPlayer legacyPlayer =
                                        player(
                                                helper,
                                                "legacyOwner" + playerPairCounter,
                                                legacyOwner);
                                if (!InstantTpaWhitelist.acceptsAll(players[1])) {
                                    fail(helper, "accept-all did not survive a reload");
                                } else if (InstantTpaWhitelist.acceptsAll(players[0])) {
                                    fail(
                                            helper,
                                            "reload turned accept-all on for a whitelist owner");
                                } else if (!InstantTpaWhitelist.list(players[0])
                                        .equals(List.of(players[1].getScoreboardName()))) {
                                    fail(helper, "whitelist did not survive a reload");
                                } else if (!InstantTpaWhitelist.list(legacyPlayer)
                                        .equals(List.of("legacyFriend"))) {
                                    fail(helper, "legacy whitelist entry did not load");
                                } else {
                                    succeed(helper);
                                }
                            });
                });
    }

    /** Runs in one tick and restores the file afterwards. */
    public static void whitelistFromPreviousVersionLoads(final GameTestHelper helper) {
        pair(
                helper,
                players -> {
                    final Path file = whitelistFile();
                    final UUID friend = UUID.fromString("00000000-0000-4000-8000-000000000001");
                    final String owner = players[0].getUUID().toString();
                    final String acceptAllOwner = players[1].getUUID().toString();
                    final String whitelistEntry =
                            "\""
                                    + owner
                                    + "\": [\n    {\n      \"uuid\": \""
                                    + friend
                                    + "\",\n      \"name\": \"legacyFriend\"\n    }\n  ]";
                    final String acceptAllEntry =
                            "\""
                                    + acceptAllOwner
                                    + "\": [\n    {\n      \"uuid\": \"*\",\n      \"name\": \"everyone\"\n    }\n  ]";
                    final String previous =
                            "{\n  "
                                    + (owner.compareTo(acceptAllOwner) < 0
                                            ? whitelistEntry + ",\n  " + acceptAllEntry
                                            : acceptAllEntry + ",\n  " + whitelistEntry)
                                    + "\n}";
                    try {
                        InstantTpaWhitelist.save();
                        final byte[] original = Files.readAllBytes(file);
                        try {
                            Files.writeString(file, previous);
                            InstantTpaWhitelist.load(file);
                            if (!InstantTpaWhitelist.list(players[0])
                                    .equals(List.of("legacyFriend"))) {
                                fail(
                                        helper,
                                        "the previous version's whitelist did not load: "
                                                + InstantTpaWhitelist.list(players[0]));
                                return;
                            }
                            if (!InstantTpaWhitelist.acceptsAll(players[1])) {
                                fail(helper, "the previous version's accept-all did not load");
                                return;
                            }
                            InstantTpaWhitelist.save();
                            if (!Files.readString(file).equals(previous)) {
                                fail(
                                        helper,
                                        "saving unchanged settings changed the file to "
                                                + Files.readString(file));
                                return;
                            }
                        } finally {
                            Files.write(file, original);
                            InstantTpaWhitelist.load(file);
                        }
                    } catch (IOException exception) {
                        throw new IllegalStateException(exception);
                    }
                    succeed(helper);
                });
    }

    /**
     * Runs in one tick and restores the file afterwards, so other tests' entries round-trip
     * unchanged.
     */
    public static void unreadableWhitelistIsNotOverwritten(final GameTestHelper helper) {
        pair(
                helper,
                players -> {
                    final Path file = whitelistFile();
                    try {
                        InstantTpaWhitelist.save();
                        final byte[] original = Files.readAllBytes(file);
                        try {
                            for (String document :
                                    List.of(
                                            "{\"" + players[0].getUUID() + "\": [",
                                            "{\"schemaVersion\": 2, \"owners\": {}}")) {
                                final byte[] bytes =
                                        document.getBytes(java.nio.charset.StandardCharsets.UTF_8);
                                Files.write(file, bytes);
                                InstantTpaWhitelist.load(file);
                                if (TPAutoAcceptCommand.add(
                                                players[0].createCommandSourceStack(), players[1])
                                        != -1) {
                                    fail(
                                            helper,
                                            "adding to an unreadable whitelist reported success");
                                    return;
                                }
                                if (!InstantTpaWhitelist.list(players[0])
                                        .equals(List.of(players[1].getScoreboardName()))) {
                                    fail(
                                            helper,
                                            "the unsaved whitelist change did not apply for the session");
                                    return;
                                }
                                if (!received(
                                        players[0],
                                        "[SimpleTPA] "
                                                + players[1].getScoreboardName()
                                                + " can instantly teleport to you for this session, but your auto-accept whitelist could not be saved.")) {
                                    fail(
                                            helper,
                                            "the player was not told the change was not saved: "
                                                    + texts(players[0]));
                                    return;
                                }
                                InstantTpaWhitelist.clear(players[0]);
                                InstantTpaWhitelist.save();
                                if (!java.util.Arrays.equals(Files.readAllBytes(file), bytes)) {
                                    fail(
                                            helper,
                                            "an unreadable whitelist was overwritten: " + document);
                                    return;
                                }
                            }
                        } finally {
                            Files.write(file, original);
                            InstantTpaWhitelist.load(file);
                        }
                    } catch (IOException exception) {
                        throw new IllegalStateException(exception);
                    }
                    succeed(helper);
                });
    }

    /**
     * A missing player file that cannot be recreated keeps the values in effect, as a failed reload
     * promises. Runs in one tick and restores both files afterwards.
     */
    public static void missingPlayerFilesThatCannotBeRecreatedKeepValues(
            final GameTestHelper helper) {
        pair(
                helper,
                players -> {
                    final ServerPlayer owner = players[0];
                    final ServerPlayer friend = players[1];
                    at(
                            helper,
                            1,
                            () -> {
                                final Path whitelist = whitelistFile();
                                final Path safety =
                                        testConfigDirectory.resolve(SafetyPreference.FILE_NAME);
                                final Path blocked =
                                        testConfigDirectory.resolve("blocked-" + UUID.randomUUID());
                                try {
                                    InstantTpaWhitelist.save();
                                    SafetyPreference.save();
                                    final byte[] originalWhitelist = Files.readAllBytes(whitelist);
                                    final byte[] originalSafety = Files.readAllBytes(safety);
                                    try {
                                        InstantTpaWhitelist.add(owner, friend);
                                        SafetyPreference.setRefusesDangerousDrop(owner, false);
                                        Files.writeString(blocked, "not a directory");

                                        if (InstantTpaWhitelist.load(
                                                                blocked.resolve(
                                                                        InstantTpaWhitelist
                                                                                .FILE_NAME))
                                                        != EnumReloadResult.FAILED
                                                || !InstantTpaWhitelist.list(owner)
                                                        .equals(
                                                                List.of(
                                                                        friend
                                                                                .getScoreboardName()))) {
                                            fail(
                                                    helper,
                                                    "an unrecreatable whitelist lost its values: "
                                                            + InstantTpaWhitelist.list(owner));
                                            return;
                                        }
                                        if (SafetyPreference.load(
                                                                blocked.resolve(
                                                                        SafetyPreference.FILE_NAME))
                                                        != EnumReloadResult.FAILED
                                                || SafetyPreference.refusesDangerousDrop(owner)) {
                                            fail(
                                                    helper,
                                                    "an unrecreatable safety file lost its value");
                                            return;
                                        }
                                    } finally {
                                        Files.write(whitelist, originalWhitelist);
                                        Files.write(safety, originalSafety);
                                        InstantTpaWhitelist.load(whitelist);
                                        SafetyPreference.load(safety);
                                    }
                                } catch (IOException exception) {
                                    throw new IllegalStateException(exception);
                                }
                                succeed(helper);
                            });
                });
    }

    /**
     * A Fabric server whose start failed still fires SERVER_STOPPING, without having loaded the
     * whitelist. Runs in one tick and loads the file again afterwards.
     */
    public static void whitelistNotSavedBeforeLoad(final GameTestHelper helper) {
        pair(
                helper,
                players -> {
                    final Path file = whitelistFile();
                    try {
                        InstantTpaWhitelist.add(players[0], players[1]);
                        InstantTpaWhitelist.save();
                        final byte[] saved = Files.readAllBytes(file);
                        InstantTpaWhitelist.unload();
                        try {
                            if (InstantTpaWhitelist.save()) {
                                fail(helper, "a whitelist that was never loaded was saved");
                                return;
                            }
                            if (!java.util.Arrays.equals(Files.readAllBytes(file), saved)) {
                                fail(
                                        helper,
                                        "a save before load changed the file to "
                                                + Files.readString(file));
                                return;
                            }
                        } finally {
                            InstantTpaWhitelist.load(file);
                            InstantTpaWhitelist.clear(players[0]);
                            InstantTpaWhitelist.save();
                        }
                    } catch (IOException exception) {
                        throw new IllegalStateException(exception);
                    }
                    succeed(helper);
                });
    }

    public static void addWildcardRejected(final GameTestHelper helper) {
        pair(
                helper,
                players -> {
                    final var dispatcher =
                            helper.getLevel().getServer().getCommands().getDispatcher();
                    final var parse =
                            dispatcher.parse(
                                    "tpautoaccept add *", players[1].createCommandSourceStack());
                    if (!parse.getReader().canRead() && parse.getExceptions().isEmpty()) {
                        fail(helper, "/tpautoaccept add * parsed as a command");
                        return;
                    }
                    command(players[1], "tpautoaccept add *");
                    command(players[1], "tpauto add *");
                    at(
                            helper,
                            2,
                            () -> {
                                if (InstantTpaWhitelist.acceptsAll(players[1])
                                        || !InstantTpaWhitelist.list(players[1]).isEmpty()) {
                                    fail(helper, "add * changed auto-accept settings");
                                } else {
                                    succeed(helper);
                                }
                            });
                });
    }

    public static void combinedServerHelp(final GameTestHelper helper) {
        if (ServerModHelpRegistry.entries().stream()
                .anyMatch(
                        entry ->
                                entry.modId().equals(SimpleTPA.MOD_ID)
                                        && entry.helpCommand().equals("/simpletpa help")
                                        && "/simpletpa config"
                                                .equals(entry.adminConfigCommand()))) {
            succeed(helper);
        } else {
            fail(helper, "missing help");
        }
    }

    /**
     * Every command clicks once for the player who runs it. The other one hears only that a request
     * came in or was answered.
     */
    public static void everyCommandAnswersInTheSharedStyle(final GameTestHelper helper) {
        pair(
                helper,
                players ->
                        at(
                                helper,
                                1,
                                () -> {
                                    final GameTestPlayer other = fixture(players[1]);
                                    final String name = players[1].getScoreboardName();
                                    other.clearMessages();
                                    // The reload below keeps what the tests beside this one set.
                                    InstantTpaWhitelist.save();
                                    SafetyPreference.save();
                                    try {
                                        CommandAnswers.check(
                                                fixture(players[0]),
                                                Set.of(
                                                        "tpa",
                                                        "tpaccept",
                                                        "tpdeny",
                                                        "tpautoaccept",
                                                        "tpauto",
                                                        "tpasafety",
                                                        "simpletpa"),
                                                List.of(
                                                        "tpa " + name,
                                                        "tpaccept",
                                                        "tpaccept " + name,
                                                        "tpdeny",
                                                        "tpdeny " + name,
                                                        "tpautoaccept list",
                                                        "tpautoaccept add " + name,
                                                        "tpautoaccept list",
                                                        "tpautoaccept remove " + name,
                                                        "tpautoaccept clear",
                                                        "tpautoaccept",
                                                        "tpautoaccept *",
                                                        "tpauto",
                                                        "tpasafety",
                                                        "tpasafety off",
                                                        "tpasafety on",
                                                        "simpletpa",
                                                        "simpletpa help",
                                                        "simpletpa config",
                                                        "simpletpa config status",
                                                        "simpletpa config auto_accept",
                                                        "simpletpa config auto_accept status",
                                                        "simpletpa config auto_accept disable",
                                                        "simpletpa config auto_accept enable",
                                                        "simpletpa config auto_accept toggle",
                                                        "simpletpa config auto_accept toggle",
                                                        "simpletpa config landing_checks",
                                                        "simpletpa config landing_checks status",
                                                        "simpletpa config landing_checks disable",
                                                        "simpletpa config landing_checks toggle",
                                                        "simpletpa config landing_checks enable",
                                                        "simpletpa config reset_fall",
                                                        "simpletpa config reset_fall status",
                                                        "simpletpa config reset_fall disable",
                                                        "simpletpa config reset_fall toggle",
                                                        "simpletpa config reset_fall enable",
                                                        "simpletpa config reload"));
                                        if (other.clicks() != 1) {
                                            fail(
                                                    helper,
                                                    "one request made "
                                                            + other.clicks()
                                                            + " sounds");
                                            return;
                                        }
                                        command(
                                                players[1],
                                                "tpa " + players[0].getScoreboardName());
                                        other.clearMessages();
                                        command(players[0], "tpdeny " + name);
                                        if (other.clicks() != 1) {
                                            fail(
                                                    helper,
                                                    "the answer to a request made "
                                                            + other.clicks()
                                                            + " sounds");
                                            return;
                                        }
                                    } finally {
                                        SimpleTPAConfigManager.setAutoAccept(true);
                                    }
                                    succeed(helper);
                                }));
    }

    /**
     * An operator's config commands change the setting, save it and reload it; a player without
     * permission and a command block cannot reach them; a file that fails to load keeps the values
     * in effect.
     */
    public static void configCommands(final GameTestHelper helper) {
        pair(
                helper,
                players -> {
                    fixture(players[0]).clearMessages();
                    command(players[0], "simpletpa help");
                    final String help = String.join("\n", fixture(players[0]).messageTexts());
                    if (!help.startsWith("[SimpleTPA] ")
                            || help.split("\\[SimpleTPA]").length != 2) {
                        fail(helper, "help must name the mod once: " + help);
                        return;
                    }
                    final var server = helper.getLevel().getServer();
                    final var dispatcher = server.getCommands().getDispatcher();
                    final var operator = server.createCommandSourceStack();
                    final Path file = testConfigDirectory.resolve(SimpleTPAConfigManager.FILE_NAME);
                    final BlockPos commandBlock = new BlockPos(1, 1, 1);
                    helper.setBlock(commandBlock, Blocks.COMMAND_BLOCK);
                    final CommandSourceStack block =
                            helper.getBlockEntity(commandBlock, CommandBlockEntity.class)
                                    .getCommandBlock()
                                    .createCommandSourceStack(
                                            helper.getLevel(), CommandSource.NULL);

                    try {
                        command(players[0], "simpletpa config auto_accept disable");
                        if (!SimpleTPAConfigManager.autoAccept()) {
                            fail(helper, "a player without permission changed the config");
                            return;
                        }
                        if (dispatcher
                                .getRoot()
                                .getChild("simpletpa")
                                .getChild("config")
                                .canUse(block)) {
                            fail(helper, "a command block may use the config command");
                            return;
                        }

                        try {
                            final CommandSourceStack player = players[0].createCommandSourceStack();
                            if (dispatcher.execute(
                                            "simpletpa config status",
                                            player.withPermission(
                                                    LevelBasedPermissionSet.GAMEMASTER))
                                    != 1) {
                                fail(helper, "a level 2 operator got no config status");
                                return;
                            }
                            final List<String> answers = new ArrayList<>();
                            dispatcher.execute(
                                    "simpletpa config auto_accept disable",
                                    operator.withSource(new Listener(answers)));
                            if (!answers.equals(List.of("[SimpleTPA] Auto Accept is now Off."))) {
                                fail(helper, "disable answered " + answers);
                                return;
                            }
                            if (SimpleTPAConfigManager.autoAccept()
                                    || !Files.readString(file).contains("\"auto_accept\": false")) {
                                fail(
                                        helper,
                                        "disable was not applied and saved: " + readOrEmpty(file));
                                return;
                            }
                            dispatcher.execute("simpletpa config auto_accept toggle", operator);
                            if (!SimpleTPAConfigManager.autoAccept()) {
                                fail(helper, "toggle did not turn auto_accept on");
                                return;
                            }

                            Files.writeString(file, "{\"auto_accept\": false}");
                            dispatcher.execute("simpletpa config reload", operator);
                            if (SimpleTPAConfigManager.autoAccept()) {
                                fail(helper, "reload did not read the edited file");
                                return;
                            }

                            Files.writeString(file, "{\"auto_accept\": \"maybe\"}");
                            dispatcher.execute("simpletpa config reload", operator);
                            dispatcher.execute("simpletpa config auto_accept enable", operator);
                            if (!SimpleTPAConfigManager.autoAccept()
                                    || !Files.readString(file)
                                            .equals("{\"auto_accept\": \"maybe\"}")) {
                                fail(
                                        helper,
                                        "a file that failed to load changed the config or was overwritten: "
                                                + readOrEmpty(file));
                                return;
                            }
                        } catch (CommandSyntaxException | IOException exception) {
                            throw new IllegalStateException(exception);
                        }

                        final List<String> offered =
                                suggestions(operator, "simpletpa config auto_accept ");
                        if (!offered.containsAll(
                                List.of("status", "enable", "disable", "toggle"))) {
                            fail(helper, "auto_accept suggested " + offered);
                            return;
                        }
                        final List<String> settings = suggestions(operator, "simpletpa config ");
                        if (!settings.containsAll(
                                List.of("status", SimpleTPAConfig.AUTO_ACCEPT_KEY, "reload"))) {
                            fail(helper, "config suggested " + settings);
                            return;
                        }
                    } finally {
                        try {
                            Files.writeString(file, "{}");
                        } catch (IOException exception) {
                            throw new IllegalStateException(exception);
                        }
                        SimpleTPAConfigManager.reload();
                    }
                    succeed(helper);
                });
    }

    /**
     * Hand edits to the player files apply on reload, and a broken edit keeps the lists in memory
     * and is never saved over. Runs in one step and restores both files afterwards.
     */
    public static void reloadReadsPlayerFiles(final GameTestHelper helper) {
        pair(
                helper,
                players -> {
                    final var server = helper.getLevel().getServer();
                    final var dispatcher = server.getCommands().getDispatcher();
                    final var operator = server.createCommandSourceStack();
                    final Path whitelist = whitelistFile();
                    final Path safety = testConfigDirectory.resolve(SafetyPreference.FILE_NAME);
                    final UUID friend = UUID.fromString("00000000-0000-4000-8000-000000000002");
                    try {
                        InstantTpaWhitelist.save();
                        SafetyPreference.save();
                        final byte[] originalWhitelist = Files.readAllBytes(whitelist);
                        final byte[] originalSafety = Files.readAllBytes(safety);
                        try {
                            Files.writeString(
                                    whitelist,
                                    "{\""
                                            + players[0].getUUID()
                                            + "\": [{\"uuid\": \""
                                            + friend
                                            + "\", \"name\": \"handEdited\"}]}");
                            Files.writeString(safety, "{\"" + players[0].getUUID() + "\": false}");
                            dispatcher.execute("simpletpa config reload", operator);
                            if (!InstantTpaWhitelist.list(players[0]).equals(List.of("handEdited"))
                                    || SafetyPreference.refusesDangerousDrop(players[0])) {
                                fail(helper, "reload did not apply the hand edited player files");
                                return;
                            }

                            final byte[] broken =
                                    "{broken".getBytes(java.nio.charset.StandardCharsets.UTF_8);
                            Files.write(whitelist, broken);
                            Files.write(safety, broken);
                            dispatcher.execute("simpletpa config reload", operator);
                            if (!InstantTpaWhitelist.list(players[0]).equals(List.of("handEdited"))
                                    || SafetyPreference.refusesDangerousDrop(players[0])) {
                                fail(helper, "a failed reload changed the values in memory");
                                return;
                            }
                            if (TPAutoAcceptCommand.add(
                                            players[0].createCommandSourceStack(), players[1])
                                    != -1) {
                                fail(helper, "adding after a failed reload reported success");
                                return;
                            }
                            if (TPSafetyCommand.set(players[0].createCommandSourceStack(), true)
                                    != -1) {
                                fail(helper, "/tpasafety after a failed reload reported success");
                                return;
                            }
                            if (!Arrays.equals(Files.readAllBytes(whitelist), broken)
                                    || !Arrays.equals(Files.readAllBytes(safety), broken)) {
                                fail(helper, "a file that failed to reload was overwritten");
                                return;
                            }

                            Files.delete(whitelist);
                            Files.delete(safety);
                            dispatcher.execute("simpletpa config reload", operator);
                            if (!Files.exists(whitelist)
                                    || !Files.exists(safety)
                                    || !InstantTpaWhitelist.list(players[0]).isEmpty()
                                    || !SafetyPreference.refusesDangerousDrop(players[0])) {
                                fail(helper, "reload did not recreate the missing player files");
                                return;
                            }
                        } finally {
                            Files.write(whitelist, originalWhitelist);
                            Files.write(safety, originalSafety);
                            InstantTpaWhitelist.reload();
                            SafetyPreference.reload();
                        }
                    } catch (CommandSyntaxException | IOException exception) {
                        throw new IllegalStateException(exception);
                    }
                    succeed(helper);
                });
    }

    private static String readOrEmpty(final Path file) throws IOException {
        return Files.exists(file) ? Files.readString(file) : "";
    }

    private static void deleteTree(final Path root) {
        if (root == null) {
            return;
        }
        try (Stream<Path> paths = Files.walk(root)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.delete(path);
            }
        } catch (IOException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static String checkButton(
            final Component message,
            final String label,
            final ChatFormatting color,
            final String command,
            final String hover) {
        final Component button = find(message, label);
        if (button == null) {
            return "no " + label + " button";
        }
        final var style = button.getStyle();
        if (!TextColor.fromLegacyFormat(color).equals(style.getColor())) {
            return label + " colour was " + style.getColor();
        }
        if (!(style.getClickEvent() instanceof ClickEvent.RunCommand(String run))
                || !run.equals(command)) {
            return label + " click event was " + style.getClickEvent();
        }
        if (!(style.getHoverEvent() instanceof HoverEvent.ShowText(Component text))
                || !text.getString().equals(hover)) {
            return label + " hover was " + style.getHoverEvent();
        }
        return null;
    }

    private static String listedCommand(
            final ServerPlayer receiver, final ServerPlayer sender, final String button) {
        final String line = "- " + sender.getScoreboardName() + " " + button;
        final Component entry =
                messages(receiver).stream()
                        .filter(message -> message.getString().equals(line))
                        .findFirst()
                        .orElseThrow();
        if (find(entry, button).getStyle().getClickEvent()
                instanceof ClickEvent.RunCommand(String run)) {
            return run;
        }
        throw new IllegalStateException(button + " runs nothing");
    }

    private static Component find(final Component component, final String text) {
        if (component.getSiblings().isEmpty() && component.getString().equals(text)) {
            return component;
        }
        for (Component sibling : component.getSiblings()) {
            final Component found = find(sibling, text);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    /** Keeps what a command answers to a source that is not a player. */
    private record Listener(List<String> answers) implements CommandSource {
        @Override
        public void sendSystemMessage(final Component message) {
            this.answers.add(message.getString());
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

    private static List<Component> messages(final ServerPlayer player) {
        return fixture(player).messages();
    }

    /** Whether {@code text} is a whole line of a message {@code player} got. */
    private static boolean received(final ServerPlayer player, final String text) {
        return texts(player).stream().flatMap(String::lines).anyMatch(text::equals);
    }

    private static boolean pending(final ServerPlayer receiver, final ServerPlayer sender) {
        return TPRequestCommand.TP_REQUESTS.stream()
                .anyMatch(request -> request.matches(receiver.getUUID(), sender.getUUID()));
    }

    private static List<String> texts(final ServerPlayer player) {
        return fixture(player).messageTexts();
    }

    /** What the server suggests to {@code player} at the end of {@code input}. */
    private static List<String> suggestions(final ServerPlayer player, final String input) {
        return suggestions(player.createCommandSourceStack(), input);
    }

    private static List<String> suggestions(final CommandSourceStack source, final String input) {
        final var dispatcher = source.getServer().getCommands().getDispatcher();
        return dispatcher
                .getCompletionSuggestions(dispatcher.parse(input, source))
                .join()
                .getList()
                .stream()
                .map(suggestion -> suggestion.getText())
                .toList();
    }

    private static ServerPlayer player(final GameTestHelper helper, final String name) {
        return player(helper, name, UUID.randomUUID());
    }

    private static ServerPlayer player(
            final GameTestHelper helper, final String name, final UUID id) {
        isolateStores();
        final GameTestPlayer fixture =
                GameTestPlayer.join(helper, new GameProfile(id, name)).gameMode(GameType.SURVIVAL);
        synchronized (OPEN_PLAYERS) {
            OPEN_PLAYERS.computeIfAbsent(helper, ignored -> new ArrayList<>()).add(fixture);
        }
        return fixture.player();
    }

    private static GameTestPlayer fixture(final ServerPlayer player) {
        synchronized (OPEN_PLAYERS) {
            return OPEN_PLAYERS.values().stream()
                    .flatMap(List::stream)
                    .filter(fixture -> fixture.player() == player)
                    .findFirst()
                    .orElseThrow(
                            () ->
                                    new IllegalStateException(
                                            player.getScoreboardName()
                                                    + " is not a joined test player"));
        }
    }

    /** An operator's /execute as: {@code player} must get the answer. */
    private static void runAs(
            final GameTestHelper helper,
            final ServerPlayer operator,
            final ServerPlayer player,
            final String command) {
        helper.getLevel()
                .getServer()
                .getCommands()
                .performPrefixedCommand(
                        operator.createCommandSourceStack()
                                .withPermission(PermissionSet.ALL_PERMISSIONS),
                        "execute as " + player.getScoreboardName() + " run " + command);
    }

    private static void command(final ServerPlayer player, final String command) {
        fixture(player).command(command);
    }

    /**
     * Points the config and both player stores at a temporary directory, once, so no test writes
     * the config directory of the run.
     */
    private static synchronized void isolateStores() {
        if (testConfigDirectory == null) {
            try {
                testConfigDirectory = Files.createTempDirectory("simpletpa-config");
            } catch (IOException exception) {
                throw new IllegalStateException(exception);
            }
            final Path directory = testConfigDirectory;
            Runtime.getRuntime().addShutdownHook(new Thread(() -> deleteTree(directory)));
            SimpleTPAConfigManager.initialize(directory);
            InstantTpaWhitelist.load(directory.resolve(InstantTpaWhitelist.FILE_NAME));
            SafetyPreference.load(directory.resolve(SafetyPreference.FILE_NAME));
        }
    }

    private static Path whitelistFile() {
        isolateStores();
        return testConfigDirectory.resolve(InstantTpaWhitelist.FILE_NAME);
    }

    private static void pair(final GameTestHelper helper, final Consumer<ServerPlayer[]> body) {
        final int id = ++playerPairCounter;
        body.accept(
                new ServerPlayer[] {
                    player(helper, "sender" + id), player(helper, "receiver" + id)
                });
    }

    /**
     * Runs {@code step} at {@code tick} unless the test has already ended. Vanilla still runs a
     * failed test's later steps (GameTestInfo.java:93-104,122-135), and an error they throw would
     * replace the first failure's message.
     */
    private static void at(final GameTestHelper helper, final int tick, final Runnable step) {
        helper.runAtTickTime(
                tick,
                () -> {
                    synchronized (OPEN_PLAYERS) {
                        if (FINISHED.contains(helper)) {
                            return;
                        }
                    }
                    try {
                        step.run();
                    } catch (RuntimeException exception) {
                        finish(helper);
                        throw exception;
                    }
                });
    }

    private static void succeed(final GameTestHelper helper) {
        finish(helper);
        helper.succeed();
    }

    private static void fail(final GameTestHelper helper, final String message) {
        finish(helper);
        helper.fail(message);
    }

    private static void finish(final GameTestHelper helper) {
        final List<GameTestPlayer> players;
        synchronized (OPEN_PLAYERS) {
            FINISHED.add(helper);
            players = OPEN_PLAYERS.remove(helper);
        }
        if (players != null) {
            players.forEach(GameTestPlayer::close);
        }
    }
}

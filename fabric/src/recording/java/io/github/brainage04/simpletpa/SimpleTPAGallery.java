package io.github.brainage04.simpletpa;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.brainage04.minecraftmodconventions.ClientGameTestCommands;
import io.github.brainage04.minecraftmodconventions.ClientGameTestScenes;
import io.github.brainage04.minecraftmodconventions.GalleryKit;
import io.github.brainage04.minecraftmodconventions.GalleryView;
import io.github.brainage04.minecraftmodconventions.NaturalGallery;
import io.github.brainage04.simpletpa.command.TPRequestCommand;
import io.github.brainage04.simpletpa.data.InstantTpaWhitelist;
import java.util.List;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ServerboundChatCommandPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Takes the five store pictures of SimpleTPA, one friend and one place for each request. */
@SuppressWarnings("UnstableApiUsage") // Fabric marks its client GameTest API experimental
public final class SimpleTPAGallery implements FabricClientGameTest {
    // The places are picked for the clearing-frozen-peak-ring world in gallery-worlds.json.
    private static final GalleryView PLAINS = new GalleryView(104.5D, 93.0D, 0.5D, -16.0F, 7.0F);
    private static final GalleryView PLAINS_FRIEND =
            new GalleryView(104.5D, 92.0D, 7.5D, -180.0F, 0.0F);
    private static final GalleryView TAIGA = new GalleryView(512.5D, 71.0D, 920.5D, 74.0F, 7.0F);
    private static final GalleryView TAIGA_FRIEND =
            new GalleryView(506.5D, 72.0D, 920.5D, -90.0F, 0.0F);
    private static final GalleryView BADLANDS =
            new GalleryView(-6895.5D, 87.0D, 3000.5D, -16.0F, 7.0F);
    private static final GalleryView BADLANDS_FRIEND =
            new GalleryView(-6895.5D, 87.0D, 3007.5D, -180.0F, 0.0F);
    private static final GalleryView LAVA_LAKE =
            new GalleryView(-11806.5D, 63.0D, 7705.5D, 134.25513F, 12.65327F);
    private static final GalleryView LAVA_LAKE_FRIEND =
            new GalleryView(-11810.5D, 62.0D, 7698.5D, -29.744873F, 0.0F);

    private static final int ITEM_NAME_TICKS = 45;
    private static final int CHAT_OPEN_TICKS = 4;
    private static final int HOVER_TICKS = 2;
    private static final int CLOSE_TICKS = 2;
    private static final int ARRIVAL_TIMEOUT_TICKS = 40;
    private static final double ARRIVAL_DISTANCE = 0.05D;
    private static final double STANDING_STILL = 1.0E-4D;

    private NaturalGallery gallery;

    // Item stacks need the world loaded, and the entrypoint class loads before it.
    private static final class Kits {
        static final GalleryKit PLAINS_FRIEND_KIT =
                GalleryKit.wearing(
                                Items.IRON_HELMET,
                                Items.DIAMOND_CHESTPLATE,
                                Items.IRON_LEGGINGS,
                                Items.DIAMOND_BOOTS)
                        .holding(Items.DIAMOND_PICKAXE);
        static final GalleryKit TAIGA_FRIEND_KIT =
                GalleryKit.wearing(
                                Items.IRON_HELMET,
                                Items.IRON_CHESTPLATE,
                                Items.IRON_LEGGINGS,
                                Items.IRON_BOOTS)
                        .holding(Items.IRON_SWORD)
                        .offhand(Items.SHIELD);
        static final GalleryKit BADLANDS_FRIEND_KIT =
                GalleryKit.wearing(
                                Items.DIAMOND_HELMET,
                                Items.DIAMOND_CHESTPLATE,
                                Items.IRON_LEGGINGS,
                                Items.IRON_BOOTS)
                        .holding(Items.DIAMOND_AXE);
        static final GalleryKit LAVA_LAKE_FRIEND_KIT =
                GalleryKit.wearing(
                                Items.DIAMOND_HELMET,
                                Items.DIAMOND_CHESTPLATE,
                                Items.DIAMOND_LEGGINGS,
                                Items.DIAMOND_BOOTS)
                        .holding(Items.DIAMOND_SWORD)
                        .offhand(Items.SHIELD);
    }

    @Override
    public void runTest(final ClientGameTestContext context) {
        NaturalGallery.run(context, Difficulty.NORMAL, _ -> PLAINS, this::takePictures);
    }

    private void takePictures(final NaturalGallery session) {
        this.gallery = session;
        if (this.gallery.wants("01-tpa-request")) {
            this.visit(
                    "Deluxe_Dave",
                    PLAINS,
                    PLAINS_FRIEND,
                    plainsKit(),
                    Kits.PLAINS_FRIEND_KIT,
                    this::accept);
        }
        if (this.gallery.wants("03-tpdeny-declined")) {
            this.gallery.onServer(viewer -> clearTrees(viewer.level()));
            this.visit(
                    "Hyeoni777",
                    TAIGA,
                    TAIGA_FRIEND,
                    taigaKit(),
                    Kits.TAIGA_FRIEND_KIT,
                    this::deny);
        }
        if (this.gallery.wants("04-auto-accept-whitelist")) {
            this.visit(
                    "NineTailDemonFox",
                    BADLANDS,
                    BADLANDS_FRIEND,
                    badlandsKit(),
                    Kits.BADLANDS_FRIEND_KIT,
                    this::autoAccept);
        }
        if (this.gallery.wants("05-landing-safety-blocked")) {
            this.visit(
                    "GodsBoomm",
                    LAVA_LAKE,
                    LAVA_LAKE_FRIEND,
                    lavaLakeKit(),
                    Kits.LAVA_LAKE_FRIEND_KIT,
                    this::block);
        }
    }

    /** Trees stand between the camera and the two players in the pregenerated world. */
    private static void clearTrees(final ServerLevel level) {
        for (BlockPos pos :
                BlockPos.betweenClosed(
                        BlockPos.containing(TAIGA.at(9.0D, -5.0D, 0.0D)),
                        BlockPos.containing(TAIGA.at(-7.0D, 4.0D, 25.0D)))) {
            final BlockState state = level.getBlockState(pos);
            if (state.is(BlockTags.LOGS) || state.is(BlockTags.LEAVES)) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
    }

    private void visit(
            final String friendName,
            final GalleryView view,
            final GalleryView friendView,
            final GalleryKit kit,
            final GalleryKit friendKit,
            final Consumer<ServerPlayer> pictures) {
        final ServerPlayer friend =
                this.gallery
                        .join(List.of(this.gallery.roster().friend(friendName)))
                        .getFirst()
                        .player();
        this.gallery.onServer(
                viewer -> {
                    forgetRequests(viewer, friend);
                    kit.equip(viewer);
                    view.place(viewer);
                    friendKit.equip(friend);
                    friendView.place(friend);
                });
        this.gallery.look(view, CameraType.THIRD_PERSON_BACK);
        this.gallery.waitForHands();
        this.gallery.settle();
        this.gallery.context().waitTicks(ITEM_NAME_TICKS);
        ClientGameTestCommands.clearChat(this.gallery.context());
        try {
            pictures.accept(friend);
        } finally {
            this.gallery.onServer(
                    viewer -> forgetRequests(viewer, friend));
            this.gallery.dismissBots();
        }
    }

    private static void forgetRequests(final ServerPlayer viewer, final ServerPlayer friend) {
        for (ServerPlayer player : List.of(viewer, friend)) {
            InstantTpaWhitelist.setAcceptAll(player, false);
            InstantTpaWhitelist.clear(player);
        }
        TPRequestCommand.TP_REQUESTS.clear();
    }

    private void accept(final ServerPlayer friend) {
        this.request(friend);
        this.gallery.capture("01-tpa-request");
        this.answer(friend, "/tpaccept ", "You accepted ");
        this.waitForArrival(friend);
        this.gallery.capture("02-click-accept-arrival");
    }

    private void deny(final ServerPlayer friend) {
        final Vec3 before = friend.position();
        this.request(friend);
        this.answer(friend, "/tpdeny ", "You denied ");
        this.gallery.context().waitTicks(CLOSE_TICKS);
        requireStill(friend, before);
        this.gallery.capture("03-tpdeny-declined");
    }

    private void autoAccept(final ServerPlayer friend) {
        final String name = friend.getScoreboardName();
        this.gallery.onServer(
                viewer -> {
                    InstantTpaWhitelist.clear(viewer);
                    run(viewer, "tpautoaccept add " + name);
                    run(friend, "tpa " + viewer.getScoreboardName());
                });
        ClientGameTestCommands.awaitChat(
                this.gallery.context(),
                name + " can now instantly teleport to you",
                name + " has teleported to you.");
        this.waitForArrival(friend);
        this.gallery.capture("04-auto-accept-whitelist");
    }

    /** The friend stands in lava, so the landing check keeps the viewer where they are. */
    private void block(final ServerPlayer friend) {
        final String name = friend.getScoreboardName();
        this.gallery.onServer(
                viewer -> {
                    friend.addEffect(
                            new MobEffectInstance(
                                    MobEffects.FIRE_RESISTANCE,
                                    MobEffectInstance.INFINITE_DURATION,
                                    0,
                                    false,
                                    false));
                    if (friend.level()
                            .getBlockStates(friend.getBoundingBox())
                            .noneMatch(state -> state.getFluidState().is(FluidTags.LAVA))) {
                        throw new AssertionError(
                                "The friend must stand in lava, but is at " + friend.position());
                    }
                    InstantTpaWhitelist.add(friend, viewer);
                    run(viewer, "tpa " + name);
                    friend.igniteForSeconds(60.0F);
                    friend.setSharedFlagOnFire(true);
                });
        ClientGameTestCommands.awaitChat(
                this.gallery.context(),
                name + " is somewhere unsafe",
                "You have sent " + name + " a TP request.");
        this.gallery.onServer(viewer -> requireStill(viewer, LAVA_LAKE.position()));
        final int id = friend.getId();
        this.gallery
                .context()
                .waitFor(
                        client -> client.level.getEntity(id).displayFireAnimation(),
                        ARRIVAL_TIMEOUT_TICKS);
        this.gallery.context().waitTicks(CLOSE_TICKS);
        this.gallery.capture("05-landing-safety-blocked");
    }

    private void request(final ServerPlayer friend) {
        this.gallery.onServer(viewer -> run(friend, "tpa " + viewer.getScoreboardName()));
        ClientGameTestCommands.awaitChat(
                this.gallery.context(),
                friend.getScoreboardName() + " has sent you a TP request.",
                "[ACCEPT]",
                "[DENY]");
    }

    /** Clicks a button of the request in the open chat, as a player does. */
    private void answer(final ServerPlayer friend, final String button, final String reply) {
        final ClientGameTestContext context = this.gallery.context();
        context.setScreen(() -> new ChatScreen("", false));
        context.waitTicks(CHAT_OPEN_TICKS);
        ClientGameTestCommands.clickChatCommand(context, button + friend.getUUID(), HOVER_TICKS);
        ClientGameTestCommands.awaitChat(
                context, reply + friend.getScoreboardName() + "'s TP request.");
        if (context.computeOnClient(client -> client.gui.screen() instanceof ChatScreen)) {
            context.getInput().pressKey(InputConstants.KEY_ESCAPE);
        }
    }

    private void waitForArrival(final ServerPlayer friend) {
        final int id = friend.getId();
        this.gallery
                .context()
                .waitFor(
                        client ->
                                client.level
                                                .getEntity(id)
                                                .position()
                                                .distanceTo(client.player.position())
                                        <= ARRIVAL_DISTANCE,
                        ARRIVAL_TIMEOUT_TICKS);
        this.gallery.context().waitTicks(CLOSE_TICKS);
        this.gallery.onServer(
                viewer -> {
                    requireStill(friend, viewer.position());
                    ClientGameTestScenes.require(
                            Math.abs(Mth.wrapDegrees(friend.getYRot() - viewer.getYRot())) < 0.01F
                                    && Math.abs(friend.getXRot() - viewer.getXRot()) < 0.01F,
                            "The friend must arrive facing the way the viewer faces");
                });
    }

    private static void requireStill(final ServerPlayer player, final Vec3 position) {
        ClientGameTestScenes.require(
                player.position().distanceTo(position) <= STANDING_STILL,
                player.getScoreboardName()
                        + " must be at "
                        + position
                        + ", not "
                        + player.position());
    }

    private static void run(final ServerPlayer player, final String command) {
        player.connection.handleChatCommand(new ServerboundChatCommandPacket(command));
    }

    private static GalleryKit plainsKit() {
        return GalleryKit.wearing(
                        Items.IRON_HELMET,
                        Items.IRON_CHESTPLATE,
                        Items.IRON_LEGGINGS,
                        Items.IRON_BOOTS)
                .offhand(Items.SHIELD)
                .hotbar(
                        new ItemStack(Items.IRON_SWORD),
                        new ItemStack(Items.IRON_AXE),
                        new ItemStack(Items.IRON_SHOVEL),
                        new ItemStack(Items.IRON_PICKAXE),
                        new ItemStack(Items.BREAD, 21),
                        new ItemStack(Items.GOLDEN_APPLE, 2),
                        new ItemStack(Items.LAVA_BUCKET),
                        new ItemStack(Items.COBBLESTONE, 47),
                        new ItemStack(Items.WATER_BUCKET))
                .vitals(20.0F, 18, 7, 0.35F, 0.0F);
    }

    private static GalleryKit taigaKit() {
        return GalleryKit.wearing(
                        Items.DIAMOND_HELMET,
                        Items.IRON_CHESTPLATE,
                        Items.IRON_LEGGINGS,
                        Items.DIAMOND_BOOTS)
                .hotbar(
                        new ItemStack(Items.DIAMOND_SWORD),
                        new ItemStack(Items.IRON_AXE),
                        new ItemStack(Items.BOW),
                        new ItemStack(Items.DIAMOND_PICKAXE),
                        new ItemStack(Items.COOKED_BEEF, 18),
                        new ItemStack(Items.GOLDEN_APPLE, 4),
                        new ItemStack(Items.LAVA_BUCKET),
                        new ItemStack(Items.SPRUCE_PLANKS, 53),
                        new ItemStack(Items.WATER_BUCKET))
                .vitals(17.0F, 16, 19, 0.72F, 0.0F);
    }

    private static GalleryKit badlandsKit() {
        return GalleryKit.wearing(
                        Items.DIAMOND_HELMET,
                        Items.DIAMOND_CHESTPLATE,
                        Items.DIAMOND_LEGGINGS,
                        Items.DIAMOND_BOOTS)
                .offhand(Items.SHIELD)
                .hotbar(
                        new ItemStack(Items.DIAMOND_SWORD),
                        new ItemStack(Items.FISHING_ROD),
                        new ItemStack(Items.DIAMOND_SHOVEL),
                        new ItemStack(Items.ENDER_PEARL, 12),
                        new ItemStack(Items.GOLDEN_CARROT, 34),
                        new ItemStack(Items.GOLDEN_APPLE, 7),
                        new ItemStack(Items.LAVA_BUCKET),
                        new ItemStack(Items.COBBLESTONE, 61),
                        new ItemStack(Items.WATER_BUCKET))
                .vitals(20.0F, 20, 34, 0.18F, 4.0F);
    }

    private static GalleryKit lavaLakeKit() {
        return GalleryKit.wearing(
                        Items.IRON_HELMET,
                        Items.DIAMOND_CHESTPLATE,
                        Items.DIAMOND_LEGGINGS,
                        Items.IRON_BOOTS)
                .hotbar(
                        new ItemStack(Items.DIAMOND_SWORD),
                        new ItemStack(Items.DIAMOND_AXE),
                        new ItemStack(Items.BOW),
                        new ItemStack(Items.DIAMOND_PICKAXE),
                        new ItemStack(Items.COOKED_BEEF, 27),
                        new ItemStack(Items.GOLDEN_APPLE, 5),
                        new ItemStack(Items.LAVA_BUCKET),
                        new ItemStack(Items.SANDSTONE, 39),
                        new ItemStack(Items.WATER_BUCKET))
                .vitals(15.0F, 17, 26, 0.58F, 0.0F);
    }
}

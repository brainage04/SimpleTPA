package io.github.brainage04.simpletpa.command;

import io.github.brainage04.brainagelib.teleport.SafeTeleport;
import io.github.brainage04.simpletpa.config.SimpleTPAConfigManager;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.camel.Camel;
import net.minecraft.world.entity.animal.happyghast.HappyGhast;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.level.block.PowderSnowBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidIds;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Where a requester arrives, and whether the drop below that spot would hurt them. */
public final class Landing {
    /** What {@link #support} answers when nothing stops a fall before the world's lowest block. */
    private static final double NO_SUPPORT = Double.NEGATIVE_INFINITY;

    private static final double SUPPORT_SCAN_OFFSET = 1.0E-4;

    private static final int CAMEL_SEATS = 2;

    /** How far from the vehicle to look for ground, nearest first. */
    private static final double[] VEHICLE_GAPS = {0.05, 0.5, 1.0};

    private static final List<Vec3> SIDES =
            List.of(
                    new Vec3(1.0, 0.0, 0.0),
                    new Vec3(-1.0, 0.0, 0.0),
                    new Vec3(0.0, 0.0, 1.0),
                    new Vec3(0.0, 0.0, -1.0),
                    new Vec3(1.0, 0.0, 1.0),
                    new Vec3(1.0, 0.0, -1.0),
                    new Vec3(-1.0, 0.0, 1.0),
                    new Vec3(-1.0, 0.0, -1.0));

    private Landing() {}

    /** Whether {@code from} arrives in a seat beside {@code to}, or already sits in one. */
    public static boolean hasSeat(final ServerPlayer from, final ServerPlayer to) {
        final Entity vehicle = to.getVehicle();
        if (vehicle == null || from.isSpectator()) {
            return false;
        }
        // A camel accepts a third rider (Camel.java:565-567), but a player may not mount one that
        // has two, because they would sit in one place (Camel.java:392).
        return vehicle == from.getVehicle()
                || vehicle.canAddPassenger(from)
                        && !(vehicle instanceof Camel
                                && vehicle.getPassengers().size() >= CAMEL_SEATS);
    }

    /**
     * Where {@code from} arrives when teleported to {@code to}: {@code to}'s position, or, when the
     * vehicle they ride is full, the top of a happy ghast or safe ground beside any other vehicle.
     * Empty when there is no such ground.
     */
    public static Optional<Vec3> arrival(final ServerPlayer from, final ServerPlayer to) {
        final Entity vehicle = to.getVehicle();
        if (vehicle == null || hasSeat(from, to)) {
            return Optional.of(to.position());
        }
        if (vehicle instanceof HappyGhast) {
            return Optional.of(vehicle.getDismountLocationForPassenger(from));
        }
        return besideVehicle(to.level(), from, vehicle);
    }

    /**
     * The first safe place to stand beside {@code vehicle}, up to a block above its top or below
     * its bottom. The game's own search for a dismounting player answers the roof of a boat that
     * floats just below the edge of its bank (AbstractBoat.java:657-685).
     */
    private static Optional<Vec3> besideVehicle(
            final ServerLevel level, final ServerPlayer from, final Entity vehicle) {
        final AABB box = vehicle.getBoundingBox();
        final Vec3 centre = box.getCenter();
        for (double gap : VEHICLE_GAPS) {
            final double reachX = (box.getXsize() + from.getBbWidth()) / 2.0 + gap;
            final double reachZ = (box.getZsize() + from.getBbWidth()) / 2.0 + gap;
            for (Vec3 side : SIDES) {
                final double x = centre.x + side.x * reachX;
                final double z = centre.z + side.z * reachZ;
                for (int y = Mth.floor(box.maxY) + 1; y >= Mth.floor(box.minY) - 1; y--) {
                    final double floor = level.getBlockFloorHeight(BlockPos.containing(x, y, z));
                    if (!DismountHelper.isBlockFloorValid(floor)) {
                        continue;
                    }
                    final Vec3 spot = new Vec3(x, y + floor, z);
                    if (isSafeSpot(level, from, spot)
                            && !level.isWaterAt(
                                    BlockPos.containing(spot.add(0.0, from.getEyeHeight(), 0.0)))) {
                        return Optional.of(spot);
                    }
                }
            }
        }
        return Optional.empty();
    }

    static AABB boxAt(final ServerPlayer from, final Vec3 position) {
        return from.getBoundingBox().move(position.subtract(from.position()));
    }

    /** Whether nothing at or below {@code spot} would hurt {@code from}, apart from the fall. */
    static boolean isSafeSpot(final ServerLevel level, final ServerPlayer from, final Vec3 spot) {
        final AABB box = boxAt(from, spot);
        return isClear(level, from, box) && !fallsOntoDanger(level, from, spot, box);
    }

    /** Whether nothing hurts {@code from} in the seat they sit in now. */
    static boolean isSafeSeat(final ServerPlayer from) {
        final AABB box = from.getBoundingBox();
        return !from.isInWall()
                && from.level().getBlockStates(box).noneMatch(from.getType()::isBlockDangerous)
                && from.level().getWorldBorder().isWithinBounds(box);
    }

    private static boolean isClear(
            final ServerLevel level, final ServerPlayer from, final AABB box) {
        return level.noBlockCollision(from, box)
                && level.getBlockStates(box).noneMatch(from.getType()::isBlockDangerous)
                && level.getWorldBorder().isWithinBounds(box);
    }

    /**
     * Whether {@code entity}'s top holds a player standing on it. The game's own answer is {@code
     * canBeCollidedWith} (Entity.java:2425-2431), which decides entity collision for a falling
     * player (EntityGetter.java:54-71). A ridden happy ghast answers it false on the server and
     * true on the client, and the client is the side that decides a player's fall (Player.java:
     * 1265-1267), so it counts here too.
     */
    private static boolean standable(final ServerPlayer from, final Entity entity) {
        return entity.canBeCollidedWith(from)
                || entity instanceof HappyGhast ghast && !ghast.isBaby() && ghast.isAlive();
    }

    /**
     * Whether {@code from}, put at {@code arrival}, would fall into or onto a block that hurts
     * them, however short the fall. Lava has no collision, so a target in the air above it passes
     * the checks of the spot itself. Every block the fall passes through counts, and of the blocks
     * that hold the player up only the one nearest their feet, so lava or magma beside a safe block
     * does not. Powder snow counts when the fall ends held in it ({@link #heldInPowderSnow}).
     */
    private static boolean fallsOntoDanger(
            final ServerLevel level,
            final ServerPlayer from,
            final Vec3 destination,
            final AABB arrival) {
        final double support = Math.max(level.getMinY(), support(level, from, arrival));
        if (heldInPowderSnow(level, from, arrival, support)) {
            return true;
        }
        final AABB path = arrival.setMinY(support + SUPPORT_SCAN_OFFSET).setMaxY(arrival.minY);
        if (BlockPos.betweenClosedStream(path)
                .anyMatch(
                        pos -> {
                            final BlockState state = level.getBlockState(pos);
                            // Shallow lava beside a slab can lie wholly below the player.
                            return hurtsInAFall(from, state)
                                    && (!state.getFluidState().is(FluidIds.LAVA)
                                            || pos.getY()
                                                            + state.getFluidState()
                                                                    .getHeight(level, pos)
                                                    > path.minY);
                        })) {
            return true;
        }
        return supportingBlock(level, from, arrival, support, destination)
                .map(level::getBlockState)
                .filter(state -> hurtsInAFall(from, state))
                .isPresent();
    }

    /**
     * The block that holds {@code from} up at the height {@code support} in {@code box}'s column:
     * the one nearest {@code position}, with ties to the greater position, as
     * CollisionGetter.findSupportingBlock picks it (CollisionGetter.java:138-153). It need not be
     * the block under their middle. Empty when an entity holds them up.
     */
    private static Optional<BlockPos> supportingBlock(
            final ServerLevel level,
            final ServerPlayer from,
            final AABB box,
            final double support,
            final Vec3 position) {
        final AABB face = box.setMinY(support - SUPPORT_SCAN_OFFSET).setMaxY(support);
        final VoxelShape faceShape = Shapes.create(face);
        final CollisionContext context = CollisionContext.of(from);
        return BlockPos.betweenClosedStream(face)
                .filter(
                        pos ->
                                Shapes.joinIsNotEmpty(
                                        level.getBlockState(pos)
                                                .getCollisionShape(level, pos, context)
                                                .move(pos.getX(), pos.getY(), pos.getZ()),
                                        faceShape,
                                        BooleanOp.AND))
                .map(BlockPos::immutable)
                .min(
                        Comparator.<BlockPos>comparingDouble(pos -> pos.distToCenterSqr(position))
                                .thenComparing((first, second) -> second.compareTo(first)));
    }

    /**
     * Powder snow is left to {@link #heldInPowderSnow}: it holds a falling player and deals no fall
     * damage (PowderSnowBlock.java:101-107, 116-131).
     */
    private static boolean hurtsInAFall(final ServerPlayer from, final BlockState state) {
        return from.getType().isBlockDangerous(state)
                && !(state.getBlock() instanceof PowderSnowBlock);
    }

    /** Include standable entities such as ridden happy ghasts in the destination's floor. */
    public static boolean dropHurts(
            final ServerLevel level, final ServerPlayer from, final AABB arrival) {
        return SafeTeleport.dropHurts(
                level,
                from,
                arrival,
                support(level, from, arrival),
                SimpleTPAConfigManager.config().resetFall());
    }

    /**
     * Whether {@code from}, falling from {@code arrival} to {@code support}, ends held in powder
     * snow they cannot climb out of. Powder snow holds a living entity whose feet are in it
     * (PowderSnowBlock.java:59-60, the block at its position, Entity.java:3837-3839) and freezes
     * one that wears no leather (LivingEntity.java:3977-3988, 3140-3148). Only an entity that can
     * walk on powder snow climbs out of it (LivingEntity.java:2665), which for a player means
     * leather boots (PowderSnowBlock.java:139-145).
     */
    private static boolean heldInPowderSnow(
            final ServerLevel level,
            final ServerPlayer from,
            final AABB arrival,
            final double support) {
        final Vec3 feet = arrival.getBottomCenter();
        return !PowderSnowBlock.canEntityWalkOnPowderSnow(from)
                && level.getBlockState(
                                        BlockPos.containing(
                                                feet.x, support + SUPPORT_SCAN_OFFSET, feet.z))
                                .getBlock()
                        instanceof PowderSnowBlock;
    }

    /**
     * Whether nothing below {@code arrival} stops {@code from}'s fall before the level's minimum
     * build height. Below it the game deals out_of_world damage every tick (Entity.java:599-601,
     * LivingEntity.java:2179-2180), which is no fall damage (DamageTypeTagsProvider.java:84) and
     * gets past invulnerability (DamageTypeTagsProvider.java:56), so it kills a requester whom no
     * fall can hurt.
     */
    static boolean overVoid(final ServerLevel level, final ServerPlayer from, final AABB arrival) {
        return support(level, from, arrival) == NO_SUPPORT;
    }

    /**
     * The top of the first block or standable entity below {@code box}, or {@link #NO_SUPPORT}. The
     * search goes down to the level's minimum build height, since the block a fall ends on or in
     * decides whether it hurts however deep it lies.
     */
    private static double support(
            final ServerLevel level, final ServerPlayer from, final AABB box) {
        final double reach = box.minY - level.getMinY();
        if (reach <= 0.0) {
            return NO_SUPPORT;
        }
        final AABB column = box.setMinY(level.getMinY()).setMaxY(box.minY);
        final List<VoxelShape> colliders = Entity.collectAllColliders(from, level, column);
        final double fall = Shapes.collide(Direction.Axis.Y, box, colliders, -reach);
        double support = fall > -reach ? box.minY + fall : NO_SUPPORT;
        for (Entity entity : level.getEntities(from, column, entity -> standable(from, entity))) {
            final double top = entity.getBoundingBox().maxY;
            if (top <= box.minY) {
                support = Math.max(support, top);
            }
        }
        return support;
    }
}

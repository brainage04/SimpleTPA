package io.github.brainage04.simpletpa.command;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.camel.Camel;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.entity.animal.happyghast.HappyGhast;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HayBlock;
import net.minecraft.world.level.block.HoneyBlock;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.PowderSnowBlock;
import net.minecraft.world.level.block.SlimeBlock;
import net.minecraft.world.level.block.SpeleothemBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SpeleothemThickness;
import net.minecraft.world.level.gamerules.GameRules;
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

    private static final double FALL_ROUNDING_EPSILON = 1.0E-6;
    private static final double RESET_SCAN_OFFSET = 1.0E-4;
    private static final double SUPPORT_SCAN_OFFSET = 1.0E-4;
    private static final double SLOW_FALLING_GRAVITY_CAP = 0.01;

    /** How far below the feet the game reads the block a fall lands on (Entity.java:1081-1083). */
    private static final double LANDING_EFFECT_DEPTH = 0.2;

    // PointedDripstoneBlock.java:39-40,54-58; HayBlock.java:17-19; HoneyBlock.java:45-54.
    private static final double STALAGMITE_FALL_DISTANCE_OFFSET = 2.5;
    private static final float STALAGMITE_FALL_DAMAGE_MODIFIER = 2.0F;
    private static final float SOFT_BLOCK_FALL_DAMAGE_MODIFIER = 0.2F;

    private static final int CAMEL_SEATS = 2;
    private static final double EYE_MARGIN = 0.2;
    private static final double VEHICLE_GAP = 0.05;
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
     * The first safe place to stand right beside {@code vehicle}, up to a block above its top or
     * below its bottom. The game's own search for a dismounting player answers the roof of a boat
     * that floats just below the edge of its bank (AbstractBoat.java:657-685).
     */
    private static Optional<Vec3> besideVehicle(
            final ServerLevel level, final ServerPlayer from, final Entity vehicle) {
        final AABB box = vehicle.getBoundingBox();
        final Vec3 centre = box.getCenter();
        final double reachX = (box.getXsize() + from.getBbWidth()) / 2.0 + VEHICLE_GAP;
        final double reachZ = (box.getZsize() + from.getBbWidth()) / 2.0 + VEHICLE_GAP;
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

    /**
     * Whether nothing can hurt {@code from} in any seat of the vehicle {@code to} rides, because
     * which seat they get is decided when they board. A rider may reach past the vehicle's edge. A
     * block at their feet, such as a dock's, does no harm: only one at eye height suffocates
     * (Entity.java:2302-2318).
     */
    static boolean areSeatsSafe(final ServerPlayer from, final ServerPlayer to) {
        final EntityDimensions rider = from.getDimensions(Pose.STANDING);
        final double reach = rider.width() / 2.0;
        final AABB seats =
                to.getVehicle()
                        .getBoundingBox()
                        .inflate(reach, 0.0, reach)
                        .setMinY(to.getY())
                        .setMaxY(to.getY() + rider.height());
        final double eyes = to.getY() + rider.eyeHeight();
        final ServerLevel level = to.level();
        return level.getBlockStates(seats).noneMatch(from.getType()::isBlockDangerous)
                && level.getWorldBorder().isWithinBounds(seats)
                && level.noBlockCollision(
                        from, seats.setMinY(eyes - EYE_MARGIN).setMaxY(eyes + EYE_MARGIN));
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
                                    && (!state.getFluidState().is(FluidTags.LAVA)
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

    /**
     * Whether the drop below {@code arrival} would hurt {@code from}, judged by the game's fall
     * damage rule (LivingEntity.java:1851-1858) for their own attributes. The fall stops at the
     * first block or standable entity below. Water or a block the game tags as resetting fall
     * damage on the way down resets the fall (Entity.java:768-775, 1684-1689), and so does powder
     * snow, which holds a player who sinks into it stuck (Entity.java:3030-3032). A fall that goes
     * on below such a block counts again from that block's bottom, with the same rule. The landing
     * block's own {@code fallOn} applies ({@link #landingHurts}; Block.java:486-489), and powder
     * snow underfoot deals no damage: it holds a falling player on top and its {@code fallOn} hurts
     * nobody (PowderSnowBlock.java:101-107, 116-131). Slow Falling counts as {@link #countedFall}
     * says. A drop no fall damage applies to still hurts over the void ({@link #overVoid}).
     *
     * <p>A tagged block the player lands on top of does not reset the fall: the game's check casts
     * a ray along the tick's movement (Entity.java:768-775), which ends on that block's top face,
     * and a ray only hits a face strictly before its end (AABB.java:393).
     *
     * <p>{@code level} holds {@code arrival}: a cross-dimension request arrives in the target's
     * level, not the requester's, and reading the requester's level would judge the drop against
     * another world's blocks.
     */
    public static boolean dropHurts(
            final ServerLevel level, final ServerPlayer from, final AABB arrival) {
        final double multiplier = from.getAttributeValue(Attributes.FALL_DAMAGE_MULTIPLIER);
        final MobEffectInstance slowFalling = from.getEffect(MobEffects.SLOW_FALLING);
        // Levitation resets the fall every tick it lasts, as Slow Falling does
        // (LivingEntity.java:3119-3120), so an infinite one never lets the requester fall.
        final MobEffectInstance levitation = from.getEffect(MobEffects.LEVITATION);
        if (levitation != null && levitation.isInfiniteDuration()) {
            return false;
        }
        final double support = support(level, from, arrival);
        if (support == NO_SUPPORT) {
            return true;
        }
        // The rule Player.isInvulnerableTo applies to fall damage (Player.java:662-663). Calling it
        // would also count ServerPlayer's grace while the client loads (ServerPlayer.java:1334),
        // which can end before the requester lands.
        if (from.is(EntityTypeTags.FALL_DAMAGE_IMMUNE)
                || !level.getGameRules().get(GameRules.FALL_DAMAGE)
                || multiplier <= 0.0
                || (slowFalling != null && slowFalling.isInfiniteDuration())) {
            return false;
        }

        final double fallStart = Math.min(arrival.minY, lowestReset(level, arrival, support));
        if (fallStart <= support) {
            return false;
        }
        final BlockState landing =
                supportingBlock(level, from, arrival, support, arrival.getBottomCenter())
                        .map(pos -> pos.atY(Mth.floor(support - LANDING_EFFECT_DEPTH)))
                        .map(level::getBlockState)
                        .orElseGet(Blocks.AIR::defaultBlockState);
        if (landing.getBlock() instanceof PowderSnowBlock) {
            return false;
        }
        // Slow Falling and a resetting block each take away the fall above them, so the lower of
        // the two starts what counts.
        final double counted =
                Math.min(
                        countedFall(from, slowFalling, arrival.minY - support),
                        fallStart - support);
        return landingHurts(
                landing,
                counted,
                from.getAttributeValue(Attributes.SAFE_FALL_DISTANCE),
                multiplier);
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
     * Whether landing on {@code landing} after a counted fall of {@code counted} blocks hurts the
     * requester. Most blocks pass the fall less their own reduction (Block.java:486-489). A few
     * override {@code fallOn} with numbers of their own that no API exposes, copied here with the
     * game's code: a stalagmite tip adds 2.5 blocks and doubles the damage
     * (PointedDripstoneBlock.java:39-40,54-58), hay and honey deal a fifth of it
     * (HayBlock.java:17-19, HoneyBlock.java:45-54), and slime none (SlimeBlock.java:15-19).
     */
    private static boolean landingHurts(
            final BlockState landing,
            final double counted,
            final double safeDistance,
            final double multiplier) {
        final Block block = landing.getBlock();
        double fall = counted * (1.0F - block.getFallDistanceReduction());
        float damageModifier = 1.0F;
        if (block instanceof PointedDripstoneBlock
                && landing.getValue(SpeleothemBlock.TIP_DIRECTION) == Direction.UP
                && landing.getValue(SpeleothemBlock.THICKNESS) == SpeleothemThickness.TIP) {
            fall = counted + STALAGMITE_FALL_DISTANCE_OFFSET;
            damageModifier = STALAGMITE_FALL_DAMAGE_MODIFIER;
        } else if (block instanceof HayBlock || block instanceof HoneyBlock) {
            fall = counted;
            damageModifier = SOFT_BLOCK_FALL_DAMAGE_MODIFIER;
        } else if (block instanceof SlimeBlock) {
            return false;
        }
        // The game floors the damage after applying the multiplier, not the distance before it
        // (LivingEntity.java:1851-1858).
        return Math.floor(
                        (fall + FALL_ROUNDING_EPSILON - safeDistance) * damageModifier * multiplier)
                > 0.0;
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

    /**
     * The bottom of the lowest block between {@code box} and {@code support} that resets a fall
     * through it, or positive infinity when there is none.
     */
    private static double lowestReset(
            final ServerLevel level, final AABB box, final double support) {
        final Vec3 centre = box.getCenter();
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        double bottom = Double.POSITIVE_INFINITY;
        for (double y = box.minY - RESET_SCAN_OFFSET; y > support; y -= 1.0) {
            pos.set(centre.x, y, centre.z);
            final BlockState state = level.getBlockState(pos);
            if (state.getFluidState().is(FluidTags.WATER)
                    || state.is(BlockTags.FALL_DAMAGE_RESETTING)
                    || state.getBlock() instanceof PowderSnowBlock) {
                bottom = pos.getY();
            }
        }
        return bottom;
    }

    /**
     * How much of a fall of {@code drop} blocks from rest still counts as fall distance when it
     * lands. Slow Falling resets the fall distance every tick while it lasts
     * (LivingEntity.java:3119-3120) and caps the pull at 0.01 a tick while falling
     * (LivingEntity.java:2407-2410), so only the part of the fall from the effect's last tick on
     * counts. A tick moves the player by their speed, then gravity is added and the vertical air
     * drag applied (LivingEntity.java:2450-2476); a teleport starts the fall at rest. The effect is
     * taken to end a tick early and its last tick to count in full, so the uncertain tick counts
     * against the requester.
     *
     * <p>Network delay is not covered. The server counts the fall from the client's movement
     * packets (ServerGamePacketListenerImpl.java:1216), and the client keeps the effect until the
     * server's removal reaches it (LivingEntity.java:845-865), so on a slow connection the fall the
     * server counts after the effect ends can be up to about 0.49 blocks longer per tick of round
     * trip. The README states this limit.
     */
    private static double countedFall(
            final ServerPlayer from, final MobEffectInstance slowFalling, final double drop) {
        final double gravity = from.getAttributeValue(Attributes.GRAVITY);
        if (slowFalling == null || gravity <= 0.0) {
            return drop;
        }
        // LivingEntity.computeModifiedFriction (LivingEntity.java:518-520), private there.
        final float drag =
                Mth.clamp(
                        1.0F
                                - (1.0F - LivingEntity.BASE_VERTICAL_AIR_DRAG)
                                        * (float)
                                                from.getAttributeValue(
                                                        Attributes.AIR_DRAG_MODIFIER),
                        0.0F,
                        1.0F);
        final int slowTicks = slowFalling.getDuration() - 1;
        double fallen = 0.0;
        double speed = 0.0;
        for (int tick = 0; tick < slowTicks; tick++) {
            final double step = Math.min(speed, drop - fallen);
            if (tick == slowTicks - 1 || fallen + step >= drop) {
                return drop - fallen;
            }
            fallen += step;
            // The cap from LivingEntity.getEffectiveGravity (LivingEntity.java:2409), which is
            // protected and answers for the motion the player has now, not for this fall.
            speed = (speed + Math.min(gravity, SLOW_FALLING_GRAVITY_CAP)) * drag;
        }
        return drop;
    }
}

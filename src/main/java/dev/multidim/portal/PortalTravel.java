package dev.multidim.portal;

import dev.multidim.chain.Chain;
import dev.multidim.event.AccessGuard;
import dev.multidim.registry.ModRegistries;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;

/** Finds or builds the matching portal on the other side, like the vanilla portal forcer does for the Nether. */
public final class PortalTravel {
    private static final int SEARCH_RADIUS = 64;
    private static final int BUILD_RADIUS = 16;
    private static final List<int[]> BUILD_OFFSETS = new ArrayList<>();

    static {
        for (int dx = -BUILD_RADIUS; dx <= BUILD_RADIUS; dx++) {
            for (int dz = -BUILD_RADIUS; dz <= BUILD_RADIUS; dz++) BUILD_OFFSETS.add(new int[]{dx, dz});
        }
        BUILD_OFFSETS.sort(Comparator.comparingInt(o -> o[0] * o[0] + o[1] * o[1]));
    }

    @Nullable
    static DimensionTransition destination(ServerLevel from, Entity entity, BlockPos pos) {
        if (!(from.getBlockEntity(pos) instanceof PortalBlockEntity be) || be.link() == null) return null;
        ResourceKey<Level> link = be.link();
        ResourceKey<Level> here = from.dimension();
        ResourceKey<Level> targetKey = be.destination(here);
        if (targetKey == null || targetKey.equals(here)) return null;
        ServerLevel target = from.getServer().getLevel(targetKey);
        if (target == null) return null;

        BlockState portalState = from.getBlockState(pos);
        Direction.Axis axis = portalState.hasProperty(PortalBlock.AXIS) ? portalState.getValue(PortalBlock.AXIS) : Direction.Axis.X;
        Block frame = frameBelow(from, pos);

        WorldBorder border = target.getWorldBorder();
        double scale = DimensionType.getTeleportationScale(from.dimensionType(), target.dimensionType());
        int top = topY(target);
        BlockPos approx = border.clampToBounds(entity.getX() * scale, Mth.clamp(entity.getY(), target.getMinBuildHeight() + 2, top), entity.getZ() * scale);

        // The portal on the other side: same key, leading back here.
        Optional<BlockPos> existing = findPortal(target, approx, link, here, border);
        BlockPos portalPos = existing.orElseGet(() -> createPortal(target, approx, axis, 2, 3, frame, link, here).bottomLeft());

        // A portal lit before Immersive Portals was installed: make the pair see-through if both openings match.
        if (SeeThrough.enabled() && from.getBlockEntity(pos) instanceof PortalBlockEntity source && !source.isSeeThrough()) {
            Optional<FrameShape> a = FrameShape.ofPortal(from, pos), b = FrameShape.ofPortal(target, portalPos);
            if (a.isPresent() && b.isPresent() && a.get().sameSize(b.get())) SeeThrough.link(from, a.get(), target, b.get());
        }

        AccessGuard.authorize(entity);
        Vec3 arrival = arrivalPoint(target, portalPos);
        return new DimensionTransition(target, arrival, Vec3.ZERO, entity.getYRot(), entity.getXRot(),
                DimensionTransition.PLAY_PORTAL_SOUND.then(e -> e.placePortalTicket(portalPos)));
    }

    private static int topY(ServerLevel level) {
        return Math.min(level.getMaxBuildHeight(), level.getMinBuildHeight() + level.getLogicalHeight()) - 6;
    }

    /** The frame block under the portal column at {@code pos}: the return portal is built from the same block. */
    private static Block frameBelow(ServerLevel level, BlockPos pos) {
        BlockPos p = pos;
        while (level.getBlockState(p).is(ModRegistries.PORTAL.get()) && p.getY() > level.getMinBuildHeight()) p = p.below();
        Block block = level.getBlockState(p).getBlock();
        return block == Blocks.AIR ? Blocks.OBSIDIAN : block;
    }

    /**
     * Makes a portal that was just lit see-through (when Immersive Portals is installed): finds its twin on the other
     * side, or builds one of the same size, and joins the two openings.
     */
    public static void linkSeeThrough(ServerLevel from, FrameShape shape) {
        if (!SeeThrough.enabled() || !(from.getBlockEntity(shape.bottomLeft()) instanceof PortalBlockEntity be) || be.link() == null) return;
        ResourceKey<Level> link = be.link(), here = from.dimension();
        ResourceKey<Level> targetKey = be.destination(here);
        if (targetKey == null || targetKey.equals(here)) return;
        ServerLevel target = from.getServer().getLevel(targetKey);
        if (target == null) return;

        WorldBorder border = target.getWorldBorder();
        double scale = DimensionType.getTeleportationScale(from.dimensionType(), target.dimensionType());
        Vec3 c = shape.center();
        BlockPos approx = border.clampToBounds(c.x * scale, Mth.clamp(c.y, target.getMinBuildHeight() + 2, topY(target)), c.z * scale);

        FrameShape other = findPortal(target, approx, link, here, border)
                .flatMap(p -> FrameShape.ofPortal(target, p))
                .filter(shape::sameSize)
                .orElseGet(() -> createPortal(target, approx, shape.axis(), shape.width(), shape.height(), frameBelow(from, shape.bottomLeft()), link, here));
        SeeThrough.link(from, shape, target, other);
    }

    private static Optional<BlockPos> findPortal(ServerLevel level, BlockPos approx, ResourceKey<Level> link, ResourceKey<Level> back, WorldBorder border) {
        PoiManager poi = level.getPoiManager();
        poi.ensureLoadedAndValid(level, approx, SEARCH_RADIUS);
        return poi.getInSquare(h -> h.is(ModRegistries.PORTAL_POI.getKey()), approx, SEARCH_RADIUS, PoiManager.Occupancy.ANY)
                .map(PoiRecord::getPos)
                .filter(border::isWithinBounds)
                .filter(p -> level.getBlockEntity(p) instanceof PortalBlockEntity be && link.equals(be.link())
                        && back.equals(be.destination(level.dimension())))
                .min(Comparator.<BlockPos>comparingDouble(p -> p.distSqr(approx)).thenComparingInt(BlockPos::getY));
    }

    private static Vec3 arrivalPoint(ServerLevel level, BlockPos anyPortalBlock) {
        BlockState state = level.getBlockState(anyPortalBlock);
        Direction.Axis axis = state.hasProperty(PortalBlock.AXIS) ? state.getValue(PortalBlock.AXIS) : Direction.Axis.X;
        Direction right = FrameShape.rightOf(axis), left = right.getOpposite();
        BlockPos p = anyPortalBlock;
        while (level.getBlockState(p.below()).is(ModRegistries.PORTAL.get())) p = p.below();
        while (level.getBlockState(p.relative(left)).is(ModRegistries.PORTAL.get())) p = p.relative(left);
        int width = 1;
        while (level.getBlockState(p.relative(right, width)).is(ModRegistries.PORTAL.get())) width++;
        double half = width / 2.0;
        return axis == Direction.Axis.X
                ? new Vec3(p.getX() + half, p.getY(), p.getZ() + 0.5)
                : new Vec3(p.getX() + 0.5, p.getY(), p.getZ() + half);
    }

    /** Builds a portal of the given opening size in a frame of {@code frame}, on open ground near {@code approx} or on a platform. */
    private static FrameShape createPortal(ServerLevel level, BlockPos approx, Direction.Axis axis, int width, int height, Block frame, ResourceKey<Level> link, ResourceKey<Level> back) {
        Direction right = FrameShape.rightOf(axis);
        Direction side = right.getClockWise();
        WorldBorder border = level.getWorldBorder();
        int top = topY(level);
        int bottom = level.getMinBuildHeight() + 2;

        BlockPos base = null;
        search:
        for (int[] o : BUILD_OFFSETS) {
            int x = approx.getX() + o[0], z = approx.getZ() + o[1];
            for (int y = top; y >= bottom; y--) {
                BlockPos candidate = new BlockPos(x, y, z);
                if (border.isWithinBounds(candidate) && fits(level, candidate, right, side, width, height)) {
                    base = candidate;
                    break search;
                }
            }
        }

        BlockState frameState = frame.defaultBlockState();
        if (base == null) {
            // Nowhere natural: carve a space and stand the portal on a small platform.
            base = new BlockPos(approx.getX(), Mth.clamp(approx.getY(), bottom + 1, top), approx.getZ());
            for (int i = -1; i <= width; i++) {
                for (int d = -1; d <= 1; d++) {
                    BlockPos column = base.relative(right, i).relative(side, d);
                    level.setBlockAndUpdate(column.below(), frameState);
                    for (int h = 0; h <= height; h++) level.setBlockAndUpdate(column.above(h), Blocks.AIR.defaultBlockState());
                }
            }
        }

        for (int i = -1; i <= width; i++) {
            level.setBlockAndUpdate(base.relative(right, i).below(), frameState);
            level.setBlockAndUpdate(base.relative(right, i).above(height), frameState);
        }
        for (int h = 0; h < height; h++) {
            level.setBlockAndUpdate(base.relative(right, -1).above(h), frameState);
            level.setBlockAndUpdate(base.relative(right, width).above(h), frameState);
        }
        FrameShape shape = new FrameShape(axis, base, width, height);
        shape.fill(level, link, back);
        return shape;
    }

    /** Solid ground under the bottom frame row, room for the whole frame, and space to step out on both sides. */
    private static boolean fits(ServerLevel level, BlockPos base, Direction right, Direction side, int width, int height) {
        if (!isOpen(level, base) || !level.getBlockState(base.below()).isFaceSturdy(level, base.below(), Direction.UP)) return false;
        for (int i = -1; i <= width; i++) {
            BlockPos floor = base.relative(right, i).below();
            if (!level.getBlockState(floor).isFaceSturdy(level, floor, Direction.UP)) return false;
            for (int h = 0; h <= height; h++) {
                if (!isOpen(level, base.relative(right, i).above(h))) return false;
            }
        }
        for (int i = 0; i < width; i++) {
            for (int d : new int[]{-1, 1}) {
                BlockPos front = base.relative(right, i).relative(side, d);
                if (!isOpen(level, front) || !isOpen(level, front.above())) return false;
            }
        }
        return true;
    }

    private static boolean isOpen(ServerLevel level, BlockPos pos) {
        BlockState s = level.getBlockState(pos);
        return (s.isAir() || s.canBeReplaced()) && s.getFluidState().isEmpty();
    }

    private PortalTravel() {}
}

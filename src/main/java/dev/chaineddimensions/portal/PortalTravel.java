package dev.chaineddimensions.portal;

import dev.chaineddimensions.chain.Chain;
import dev.chaineddimensions.event.AccessGuard;
import dev.chaineddimensions.registry.ModRegistries;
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
import net.minecraft.world.level.levelgen.Heightmap;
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
        Optional<FrameShape> shape = FrameShape.ofPortal(from, pos);
        if (shape.isEmpty()) return null;
        ResourceKey<Level> here = from.dimension();
        ResourceKey<Level> targetKey = be.destination();
        if (targetKey == null || targetKey.equals(here)) return null;
        ServerLevel target = from.getServer().getLevel(targetKey);
        if (target == null) return null;

        double scale = DimensionType.getTeleportationScale(from.dimensionType(), target.dimensionType());
        BlockPos approx = approx(target, scale, entity.position());
        FrameShape twin = twinOf(from, shape.get(), be, target, approx, scale, false);

        // Lit before Immersive Portals was installed, or its see-through twin was broken: make the pair see-through.
        if (SeeThrough.enabled() && !be.isSeeThrough() && twin.sameSize(shape.get())) SeeThrough.link(from, shape.get(), target, twin);

        AccessGuard.authorize(entity);
        Vec3 arrival = arrivalPoint(target, twin.bottomLeft());
        return new DimensionTransition(target, arrival, Vec3.ZERO, entity.getYRot(), entity.getXRot(),
                DimensionTransition.PLAY_PORTAL_SOUND.then(e -> e.placePortalTicket(twin.bottomLeft())));
    }

    /**
     * Makes a portal that was just lit see-through (when Immersive Portals is installed): finds its twin on the other
     * side, or builds one of the same size, and joins the two openings.
     */
    public static void linkSeeThrough(ServerLevel from, FrameShape shape) {
        if (!SeeThrough.enabled() || !(from.getBlockEntity(shape.bottomLeft()) instanceof PortalBlockEntity be) || be.link() == null) return;
        ResourceKey<Level> here = from.dimension();
        ResourceKey<Level> targetKey = be.destination();
        if (targetKey == null || targetKey.equals(here)) return;
        ServerLevel target = from.getServer().getLevel(targetKey);
        if (target == null) return;

        double scale = DimensionType.getTeleportationScale(from.dimensionType(), target.dimensionType());
        FrameShape twin = twinOf(from, shape, be, target, approx(target, scale, shape.center()), scale, true);
        SeeThrough.link(from, shape, target, twin);
    }

    /**
     * The opening on the other side of {@code shape}, in this order: the twin it remembers, still lit; a portal of the
     * same link nearby (one that remembers this opening first, then one of the same size); the remembered twin's frame, relit and repaired where
     * blocks are missing; a new portal of the same size near {@code approx}. Both sides then remember each other.
     *
     * @param sameSize only accept an opening of the same size (a see-through pair needs one)
     */
    private static FrameShape twinOf(ServerLevel from, FrameShape shape, PortalBlockEntity be, ServerLevel target, BlockPos approx, double scale, boolean sameSize) {
        ResourceKey<Level> link = be.link(), here = from.dimension();
        FrameShape remembered = be.twin();
        Block frame = frameBelow(from, shape.bottomLeft());
        FrameShape twin = Optional.ofNullable(remembered)
                .filter(t -> isTwin(target, t.bottomLeft(), link, here))
                .flatMap(t -> FrameShape.ofPortal(target, t.bottomLeft()))
                .filter(t -> !sameSize || t.sameSize(shape))
                .or(() -> findPortal(target, approx, searchRadius(scale), link, here, shape, sameSize))
                .or(() -> Optional.ofNullable(remembered).filter(t -> !sameSize || t.sameSize(shape)).filter(t -> restore(target, t, frame, link, here)))
                .orElseGet(() -> createPortal(target, approx, shape.axis(), shape.width(), shape.height(), frame, link, here));
        remember(from, shape, twin);
        remember(target, twin, shape);
        return twin;
    }

    private static void remember(ServerLevel level, FrameShape shape, FrameShape twin) {
        for (BlockPos p : shape.positions()) {
            if (level.getBlockEntity(p) instanceof PortalBlockEntity be) be.setTwin(twin);
        }
    }

    private static boolean isTwin(ServerLevel level, BlockPos pos, ResourceKey<Level> link, ResourceKey<Level> back) {
        return level.getWorldBorder().isWithinBounds(pos) && level.getBlockEntity(pos) instanceof PortalBlockEntity be
                && link.equals(be.link()) && back.equals(be.destination());
    }

    /** Where to look on the other side: the scaled position, inside the border and the usable height. */
    private static BlockPos approx(ServerLevel target, double scale, Vec3 at) {
        return target.getWorldBorder().clampToBounds(at.x * scale, Mth.clamp(at.y, target.getMinBuildHeight() + 2, topY(target)), at.z * scale);
    }

    /**
     * How far to look for the twin. A twin is built up to {@link #BUILD_RADIUS} from the scaled position; seen from a
     * dimension 8 times smaller (the Nether, the Twilight Forest), that is 8 times further.
     */
    private static int searchRadius(double scale) {
        return (int) Mth.clamp(BUILD_RADIUS * scale + 16, SEARCH_RADIUS, 256);
    }

    /**
     * Relights a remembered twin whose portal went out: puts back missing frame blocks where nothing else stands, and
     * fills the opening. False, changing nothing, if anything else is in the way.
     */
    private static boolean restore(ServerLevel level, FrameShape twin, Block frame, ResourceKey<Level> link, ResourceKey<Level> back) {
        WorldBorder border = level.getWorldBorder();
        Direction right = FrameShape.rightOf(twin.axis());
        List<BlockPos> missing = new ArrayList<>();
        for (int w = -1; w <= twin.width(); w++) {
            for (int h = -1; h <= twin.height(); h++) {
                boolean side = w == -1 || w == twin.width(), end = h == -1 || h == twin.height();
                if (side && end) continue; // corners are optional
                BlockPos p = twin.bottomLeft().above(h).relative(right, w);
                if (!border.isWithinBounds(p) || level.isOutsideBuildHeight(p)) return false;
                boolean edge = side || end;
                BlockState state = level.getBlockState(p);
                if (!edge) {
                    if (!isOpen(level, p)) return false;
                } else if (!state.is(frame)) {
                    if (!isOpen(level, p)) return false;
                    missing.add(p);
                }
            }
        }
        for (BlockPos p : missing) level.setBlockAndUpdate(p, frame.defaultBlockState());
        twin.fill(level, link, back);
        return true;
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

    private static Optional<FrameShape> findPortal(ServerLevel level, BlockPos approx, int radius, ResourceKey<Level> link, ResourceKey<Level> back,
                                                   FrameShape from, boolean sameSize) {
        PoiManager poi = level.getPoiManager();
        poi.ensureLoadedAndValid(level, approx, radius);
        return poi.getInSquare(h -> h.is(ModRegistries.PORTAL_POI.getKey()), approx, radius, PoiManager.Occupancy.ANY)
                .map(PoiRecord::getPos)
                .filter(p -> isTwin(level, p, link, back))
                .flatMap(p -> FrameShape.ofPortal(level, p).stream())
                .distinct()
                .filter(t -> !sameSize || t.sameSize(from))
                // The one that remembers this opening, then one of the same size, then the nearest.
                .min(Comparator.<FrameShape>comparingInt(t -> level.getBlockEntity(t.bottomLeft()) instanceof PortalBlockEntity be
                                && be.twin() != null && be.twin().bottomLeft().equals(from.bottomLeft()) ? 0 : 1)
                        .thenComparingInt(t -> t.sameSize(from) ? 0 : 1)
                        .thenComparingDouble(t -> t.bottomLeft().distSqr(approx))
                        .thenComparingInt(t -> t.bottomLeft().getY()));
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

    /**
     * Builds a portal of the given opening size in a frame of {@code frame} near {@code approx}: on the nearest open
     * ground under the sky (in a dimension without a ceiling), else in the open spot nearest to {@code approx} (a cave,
     * under a ceiling), else on a platform.
     */
    private static FrameShape createPortal(ServerLevel level, BlockPos approx, Direction.Axis axis, int width, int height, Block frame, ResourceKey<Level> link, ResourceKey<Level> back) {
        Direction right = FrameShape.rightOf(axis);
        Direction side = right.getClockWise();
        WorldBorder border = level.getWorldBorder();
        int top = topY(level);
        int bottom = level.getMinBuildHeight() + 2;

        BlockPos base = null;
        if (!level.dimensionType().hasCeiling()) {
            for (int[] o : BUILD_OFFSETS) { // nearest first
                int x = approx.getX() + o[0], z = approx.getZ() + o[1];
                BlockPos candidate = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
                if (candidate.getY() >= bottom && candidate.getY() <= top && border.isWithinBounds(candidate)
                        && fits(level, candidate, right, side, width, height)) {
                    base = candidate;
                    break;
                }
            }
        }
        if (base == null) {
            long best = Long.MAX_VALUE;
            for (int[] o : BUILD_OFFSETS) {
                int x = approx.getX() + o[0], z = approx.getZ() + o[1];
                for (int y = top; y >= bottom; y--) {
                    BlockPos candidate = new BlockPos(x, y, z);
                    long d = (long) o[0] * o[0] + (long) o[1] * o[1] + (long) (y - approx.getY()) * (y - approx.getY());
                    if (d < best && border.isWithinBounds(candidate) && fits(level, candidate, right, side, width, height)) {
                        best = d;
                        base = candidate;
                    }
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

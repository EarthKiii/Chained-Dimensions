package dev.multidim.portal;

import dev.multidim.chain.Chain;
import dev.multidim.profile.DimensionProfile;
import dev.multidim.registry.ModRegistries;
import net.minecraft.resources.ResourceLocation;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** A rectangular portal frame, found the same way as a nether portal: inside 2x3 up to 21x21, corners optional. */
public record FrameShape(Direction.Axis axis, BlockPos bottomLeft, int width, int height) {
    public static final int MIN_WIDTH = 2, MIN_HEIGHT = 3, MAX_SIZE = 21;

    public static Direction rightOf(Direction.Axis axis) {
        return axis == Direction.Axis.X ? Direction.EAST : Direction.SOUTH;
    }

    /** Finds a frame of {@code frame} blocks around the empty position {@code inside}, trying both axes. */
    public static Optional<FrameShape> find(LevelAccessor level, BlockPos inside, Block frame) {
        Predicate<BlockState> isFrame = s -> s.is(frame);
        Optional<FrameShape> x = find(level, inside, Direction.Axis.X, isFrame);
        return x.isPresent() ? x : find(level, inside, Direction.Axis.Z, isFrame);
    }

    private static boolean isEmpty(BlockState s) {
        return s.isAir() || s.is(BlockTags.FIRE) || s.is(ModRegistries.PORTAL.get());
    }

    private static Optional<FrameShape> find(LevelAccessor level, BlockPos inside, Direction.Axis axis, Predicate<BlockState> isFrame) {
        if (!isEmpty(level.getBlockState(inside))) return Optional.empty();
        Direction right = rightOf(axis), left = right.getOpposite();

        // Down to the bottom of the opening.
        BlockPos p = inside;
        for (int i = 0; i < MAX_SIZE && p.getY() > level.getMinBuildHeight() && isEmpty(level.getBlockState(p.below())); i++) p = p.below();
        if (!isFrame.test(level.getBlockState(p.below()))) return Optional.empty();

        // Left to the frame side.
        int l = 0;
        while (l < MAX_SIZE && isEmpty(level.getBlockState(p.relative(left, l + 1))) && isFrame.test(level.getBlockState(p.relative(left, l + 1).below()))) l++;
        if (!isFrame.test(level.getBlockState(p.relative(left, l + 1)))) return Optional.empty();
        BlockPos bottomLeft = p.relative(left, l);

        int width = 0;
        while (width <= MAX_SIZE && isEmpty(level.getBlockState(bottomLeft.relative(right, width)))
                && isFrame.test(level.getBlockState(bottomLeft.relative(right, width).below()))) width++;
        if (width < MIN_WIDTH || width > MAX_SIZE || !isFrame.test(level.getBlockState(bottomLeft.relative(right, width)))) return Optional.empty();

        // Up while every row is open with frame on both sides.
        int height = 0;
        rows:
        while (height <= MAX_SIZE) {
            BlockPos row = bottomLeft.above(height);
            for (int i = 0; i < width; i++) {
                if (!isEmpty(level.getBlockState(row.relative(right, i)))) break rows;
            }
            if (!isFrame.test(level.getBlockState(row.relative(left))) || !isFrame.test(level.getBlockState(row.relative(right, width)))) return Optional.empty();
            height++;
        }
        if (height < MIN_HEIGHT || height > MAX_SIZE) return Optional.empty();
        BlockPos top = bottomLeft.above(height);
        for (int i = 0; i < width; i++) {
            if (!isFrame.test(level.getBlockState(top.relative(right, i)))) return Optional.empty();
        }
        return Optional.of(new FrameShape(axis, bottomLeft, width, height));
    }

    /**
     * Fills the opening with portal blocks of {@code link}'s key (its colours and frame), leading to {@code destination}.
     */
    public void fill(Level level, ResourceKey<Level> link, ResourceKey<Level> destination) {
        BlockState portal = ModRegistries.PORTAL.get().defaultBlockState().setValue(PortalBlock.AXIS, axis);
        DimensionProfile profile = Chain.profile(link);
        ResourceLocation creature = profile == null ? null : profile.creatureDrop();
        ResourceLocation loot = profile == null ? null : profile.rareLoot();
        Direction right = rightOf(axis);
        for (int h = 0; h < height; h++) {
            for (int w = 0; w < width; w++) {
                BlockPos pos = bottomLeft.above(h).relative(right, w);
                level.setBlock(pos, portal, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                if (level.getBlockEntity(pos) instanceof PortalBlockEntity be) be.setLink(link, destination, creature, loot);
            }
        }
    }
}

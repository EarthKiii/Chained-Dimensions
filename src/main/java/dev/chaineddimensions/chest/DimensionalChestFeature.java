package dev.chaineddimensions.chest;

import dev.chaineddimensions.chain.Chain;
import dev.chaineddimensions.registry.ModRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/**
 * Places a dimensional chest on a floor with room above it: the surface, a cave or a room under a ceiling. Added to every
 * biome (they may be shared between dimensions), it does nothing outside the chain's dimensions that have a key. How
 * often it runs is set by its placed feature ({@code chained_dimensions:dimensional_chest}, a datapack can change it).
 */
public class DimensionalChestFeature extends Feature<NoneFeatureConfiguration> {
    private static final int TRIES = 8, SCAN = 32;

    public DimensionalChestFeature() {
        super(NoneFeatureConfiguration.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        WorldGenLevel level = ctx.level();
        ResourceKey<Level> dimension = level.getLevel().dimension();
        if (!Chain.hasKey(dimension)) return false;

        RandomSource random = ctx.random();
        BlockPos origin = ctx.origin();
        int bottom = level.getMinBuildHeight() + 2;
        int top = Math.min(level.getMaxBuildHeight(), level.getMinBuildHeight() + level.dimensionType().logicalHeight()) - 3;
        if (top <= bottom) return false;
        for (int i = 0; i <= TRIES; i++) {
            // The given height first (for /place), then random heights: the first floor below each.
            int y = i == 0 ? origin.getY() : bottom + random.nextInt(top - bottom);
            BlockPos floor = findFloor(level, new BlockPos(origin.getX(), Math.min(y, top), origin.getZ()), bottom);
            if (floor == null) continue;
            BlockState chest = ModRegistries.DIMENSIONAL_CHEST.get().defaultBlockState()
                    .setValue(DimensionalChestBlock.FACING, Direction.Plane.HORIZONTAL.getRandomDirection(random));
            level.setBlock(floor, chest, 2);
            return true;
        }
        return false;
    }

    /** Scanning down from {@code from}: the first open block standing on a sturdy one, with open space above. */
    private static BlockPos findFloor(WorldGenLevel level, BlockPos from, int bottom) {
        BlockPos.MutableBlockPos p = from.mutable();
        for (int i = 0; i < SCAN && p.getY() > bottom; i++, p.move(Direction.DOWN)) {
            if (isOpen(level, p) && isOpen(level, p.above()) && level.getBlockState(p.below()).isFaceSturdy(level, p.below(), Direction.UP)) {
                return p.immutable();
            }
        }
        return null;
    }

    private static boolean isOpen(WorldGenLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.isAir() && state.getFluidState().isEmpty();
    }
}

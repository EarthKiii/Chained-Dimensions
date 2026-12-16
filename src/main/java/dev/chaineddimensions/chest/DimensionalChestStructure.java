package dev.chaineddimensions.chest;

import com.mojang.serialization.MapCodec;
import dev.chaineddimensions.chain.Chain;
import dev.chaineddimensions.registry.ModRegistries;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

/**
 * A dimensional chest as a structure, so {@code /locate structure chained_dimensions:dimensional_chest} finds it. It
 * allows every biome (biomes may be shared between dimensions) and is only placed in the chain's dimensions that have a
 * key. Its structure set ({@code chained_dimensions:dimensional_chests}, a datapack can change it) sets how far apart
 * chests are.
 *
 * <p>The spot is picked from the dimension's base terrain: one of the floors of a random column, on the surface or in
 * a cave, favouring the ones with more room above (up to {@value #ROOM} blocks). The piece settles it on the real
 * terrain once the chunk is decorated.
 */
public class DimensionalChestStructure extends Structure {
    public static final MapCodec<DimensionalChestStructure> CODEC = simpleCodec(DimensionalChestStructure::new);
    private static final int ROOM = 32;

    public DimensionalChestStructure(StructureSettings settings) {
        super(settings);
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext ctx) {
        ServerLevel level = Chain.levelOf(ctx.chunkGenerator());
        if (level == null || !Chain.hasKey(level.dimension())) return Optional.empty();

        RandomSource random = ctx.random();
        int x = ctx.chunkPos().getBlockX(random.nextInt(16));
        int z = ctx.chunkPos().getBlockZ(random.nextInt(16));
        int bottom = level.getMinBuildHeight() + 2;
        int top = Math.min(level.getMaxBuildHeight(), level.getMinBuildHeight() + level.dimensionType().logicalHeight()) - 3;
        if (top <= bottom) return Optional.empty();

        NoiseColumn column = ctx.chunkGenerator().getBaseColumn(x, z, ctx.heightAccessor(), ctx.randomState());
        // Every floor with at least 2 open blocks above it, weighted by its room.
        List<int[]> floors = new ArrayList<>();
        int total = 0;
        for (int y = bottom; y < top; y++) {
            if (!isFloor(column.getBlock(y - 1)) || !isOpen(column.getBlock(y)) || !isOpen(column.getBlock(y + 1))) continue;
            int room = 2;
            while (room < ROOM && y + room <= top && isOpen(column.getBlock(y + room))) room++;
            floors.add(new int[] {y, room});
            total += room;
        }
        if (floors.isEmpty()) return Optional.empty();
        int roll = random.nextInt(total);
        int y = floors.get(0)[0];
        for (int[] floor : floors) {
            if ((roll -= floor[1]) < 0) {
                y = floor[0];
                break;
            }
        }
        BlockPos pos = new BlockPos(x, y, z);
        Direction facing = Direction.Plane.HORIZONTAL.getRandomDirection(random);
        return Optional.of(new GenerationStub(pos, pieces -> pieces.addPiece(new DimensionalChestPiece(pos, facing))));
    }

    private static boolean isOpen(BlockState state) {
        return state.isAir();
    }

    private static boolean isFloor(BlockState state) {
        return !state.isAir() && state.getFluidState().isEmpty();
    }

    @Override
    public StructureType<?> type() {
        return ModRegistries.DIMENSIONAL_CHEST_STRUCTURE.get();
    }
}

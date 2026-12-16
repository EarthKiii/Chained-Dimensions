package dev.chaineddimensions.chest;

import dev.chaineddimensions.registry.ModRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/** The one block of a dimensional chest structure: a locked chest, facing the piece's orientation. */
public class DimensionalChestPiece extends StructurePiece {
    /** How far up or down the chest may move when caves or features changed the planned spot. */
    private static final int SETTLE = 8;

    public DimensionalChestPiece(BlockPos pos, Direction facing) {
        super(ModRegistries.DIMENSIONAL_CHEST_PIECE.get(), 0, new BoundingBox(pos));
        setOrientation(facing);
    }

    public DimensionalChestPiece(StructurePieceSerializationContext context, CompoundTag tag) {
        super(ModRegistries.DIMENSIONAL_CHEST_PIECE.get(), tag);
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {}

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,
                            BoundingBox box, ChunkPos chunkPos, BlockPos pivot) {
        BlockPos planned = new BlockPos(boundingBox.minX(), boundingBox.minY(), boundingBox.minZ());
        if (!box.isInside(planned)) return;
        BlockPos pos = settle(level, planned);
        Direction facing = getOrientation() != null ? getOrientation() : Direction.NORTH;
        level.setBlock(pos, ModRegistries.DIMENSIONAL_CHEST.get().defaultBlockState().setValue(DimensionalChestBlock.FACING, facing), 2);
        // Room for the lid, if nothing better was found.
        if (!isOpen(level, pos.above())) level.setBlock(pos.above(), Blocks.AIR.defaultBlockState(), 2);
    }

    /** The planned spot if it is still a floor with room above, else the nearest such spot in its column, else the plan. */
    private static BlockPos settle(WorldGenLevel level, BlockPos planned) {
        for (int d = 0; d <= SETTLE; d++) {
            BlockPos up = planned.above(d), down = planned.below(d);
            if (fits(level, up)) return up;
            if (d > 0 && fits(level, down)) return down;
        }
        return planned;
    }

    private static boolean fits(WorldGenLevel level, BlockPos pos) {
        if (pos.getY() <= level.getMinBuildHeight() || pos.getY() + 1 >= level.getMaxBuildHeight()) return false;
        return isOpen(level, pos) && isOpen(level, pos.above())
                && level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP);
    }

    private static boolean isOpen(WorldGenLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.isAir() || (state.canBeReplaced() && state.getFluidState().isEmpty());
    }
}

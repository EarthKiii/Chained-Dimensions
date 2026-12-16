package dev.chaineddimensions.portal;

import com.mojang.serialization.MapCodec;
import dev.chaineddimensions.chain.Chain;
import dev.chaineddimensions.profile.DimensionProfile;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import dev.chaineddimensions.registry.ModRegistries;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Portal;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The chain portal: works like a nether portal, between a dimension and the next one in the chain. */
public class PortalBlock extends Block implements EntityBlock, Portal {
    public static final MapCodec<PortalBlock> CODEC = simpleCodec(PortalBlock::new);
    public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.HORIZONTAL_AXIS;
    private static final VoxelShape X_SHAPE = Block.box(0, 0, 6, 16, 16, 10);
    private static final VoxelShape Z_SHAPE = Block.box(6, 0, 0, 10, 16, 16);

    public PortalBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(AXIS, Direction.Axis.X));
    }

    @Override
    public MapCodec<PortalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(AXIS);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(AXIS) == Direction.Axis.Z ? Z_SHAPE : X_SHAPE;
    }

    /** Drawn every frame by the client's PortalRenderer (animated two-colour gradient), not baked into the chunk. */
    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PortalBlockEntity(pos, state);
    }

    /** A see-through portal going away takes its Immersive Portals portals with it (on both sides). */
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (level instanceof ServerLevel server && !newState.is(this) && level.getBlockEntity(pos) instanceof PortalBlockEntity be && be.isSeeThrough()) {
            SeeThrough.unlink(server, pos);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    /** Collapses when a neighbour in the portal's plane is neither portal nor frame. */
    @Override
    protected BlockState updateShape(BlockState state, Direction facing, BlockState facingState, LevelAccessor level, BlockPos pos, BlockPos facingPos) {
        Direction.Axis axis = facing.getAxis();
        boolean inPlane = axis == state.getValue(AXIS) || axis == Direction.Axis.Y;
        if (inPlane && !level.isClientSide() && !facingState.is(this) && !isFrame(level, pos, facingState)) {
            return Blocks.AIR.defaultBlockState();
        }
        return super.updateShape(state, facing, facingState, level, pos, facingPos);
    }

    private static boolean isFrame(LevelAccessor level, BlockPos pos, BlockState neighbour) {
        if (neighbour.isAir() || neighbour.canBeReplaced()) return false;
        if (level.getBlockEntity(pos) instanceof PortalBlockEntity be && be.link() != null) {
            DimensionProfile profile = Chain.profile(be.link());
            if (profile != null && profile.frameBlock() != null) return neighbour.is(profile.frame());
        }
        return true;
    }

    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        // A see-through portal: Immersive Portals carries entities across.
        if (level.getBlockEntity(pos) instanceof PortalBlockEntity be && SeeThrough.isActive(be)) return;
        if (entity.canUsePortal(false)) entity.setAsInsidePortal(this, pos);
    }

    @Override
    public int getPortalTransitionTime(ServerLevel level, Entity entity) {
        if (!(entity instanceof Player player)) return 0;
        return Math.max(1, level.getGameRules().getInt(player.getAbilities().invulnerable
                ? GameRules.RULE_PLAYERS_NETHER_PORTAL_CREATIVE_DELAY
                : GameRules.RULE_PLAYERS_NETHER_PORTAL_DEFAULT_DELAY));
    }

    @Nullable
    @Override
    public DimensionTransition getPortalDestination(ServerLevel level, Entity entity, BlockPos pos) {
        return PortalTravel.destination(level, entity, pos);
    }

    @Override
    public Transition getLocalTransition() {
        return Transition.CONFUSION;
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return switch (rotation) {
            case COUNTERCLOCKWISE_90, CLOCKWISE_90 -> state.setValue(AXIS, state.getValue(AXIS) == Direction.Axis.Z ? Direction.Axis.X : Direction.Axis.Z);
            default -> state;
        };
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        int[] colors = PortalColors.of(level.getBlockEntity(pos));
        if (random.nextInt(100) == 0) {
            // The hum is pitched by the colour: warm hues sound low, cold hues high. Each colour has its own note.
            float hue = PortalColors.hue(colors[random.nextInt(2)]);
            float pitch = hue < 0 ? 1.0F : 0.6F + 0.8F * hue;
            level.playLocalSound(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, SoundEvents.PORTAL_AMBIENT, SoundSource.BLOCKS,
                    0.5F, pitch + (random.nextFloat() - 0.5F) * 0.1F, false);
        }
        boolean alongX = state.getValue(AXIS) == Direction.Axis.X;
        for (int i = 0; i < 4; i++) {
            // Like the Nether portal: particles start beside the portal and drift into it.
            double x = pos.getX() + random.nextDouble(), y = pos.getY() + random.nextDouble(), z = pos.getZ() + random.nextDouble();
            double dx = (random.nextFloat() - 0.5) * 0.5, dy = (random.nextFloat() - 0.5) * 0.5, dz = (random.nextFloat() - 0.5) * 0.5;
            int side = random.nextInt(2) * 2 - 1;
            if (alongX) {
                z = pos.getZ() + 0.5 + 0.25 * side;
                dz = random.nextFloat() * 2.0F * side;
            } else {
                x = pos.getX() + 0.5 + 0.25 * side;
                dx = random.nextFloat() * 2.0F * side;
            }
            int color = PortalColors.lerp(colors[0], colors[1], random.nextFloat());
            level.addParticle(ColorParticleOption.create(ModRegistries.PORTAL_PARTICLE.get(), 0xFF000000 | color), x, y, z, dx, dy, dz);
        }
    }
}

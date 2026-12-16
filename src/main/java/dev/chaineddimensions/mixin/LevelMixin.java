package dev.chaineddimensions.mixin;

import dev.chaineddimensions.portal.SealedPortals;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Refuses to place sealed portal blocks, so other mods' portals into chained dimensions can't be lit. */
@Mixin(Level.class)
public abstract class LevelMixin {
    @Inject(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z", at = @At("HEAD"), cancellable = true)
    private void chained_dimensions$refuseSealedPortals(BlockPos pos, BlockState state, int flags, int recursionLeft, CallbackInfoReturnable<Boolean> cir) {
        Level level = (Level) (Object) this;
        if (!level.isClientSide() && SealedPortals.isSealed(state.getBlock())) {
            SealedPortals.onRefusedPlacement(level, pos);
            cir.setReturnValue(false);
        }
    }
}

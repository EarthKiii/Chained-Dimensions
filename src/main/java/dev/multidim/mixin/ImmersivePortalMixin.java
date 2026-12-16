package dev.multidim.mixin;

import dev.multidim.compat.ImmersivePortals;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Immersive Portals (optional): its portals ask {@code canTeleportEntity} before every crossing, so refuse there the
 * ones that lead into a chained dimension. {@code @Pseudo}: skipped when the mod is not installed, and nothing of it is
 * needed to compile.
 */
@Pseudo
@Mixin(targets = "qouteall.imm_ptl.core.portal.Portal")
public abstract class ImmersivePortalMixin {
    @Shadow
    public abstract ResourceKey<Level> getDestDim();

    @Inject(method = "canTeleportEntity(Lnet/minecraft/world/entity/Entity;)Z", at = @At("HEAD"), cancellable = true)
    private void multidim$keepChainClosed(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (!ImmersivePortals.mayCross((Entity) (Object) this, getDestDim(), entity)) cir.setReturnValue(false);
    }
}

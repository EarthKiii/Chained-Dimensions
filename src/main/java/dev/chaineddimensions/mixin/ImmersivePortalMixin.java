package dev.chaineddimensions.mixin;

import dev.chaineddimensions.compat.ImmersivePortals;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Immersive Portals (optional): its portals ask {@code canTeleportEntity} before every crossing, so refuse there the
 * ones that lead into a chained dimension.
 * <p>
 * This patches the mod's internals, not an API, so it must never break the game: {@code @Pseudo} skips it when the
 * mod is absent, {@code require = 0} skips it if a version no longer has this method, and the portal's destination is
 * looked up at run time ({@link ImmersivePortals#destination}) instead of through a shadow that would fail to apply.
 */
@Pseudo
@Mixin(targets = "qouteall.imm_ptl.core.portal.Portal")
public abstract class ImmersivePortalMixin {
    @Inject(method = "canTeleportEntity(Lnet/minecraft/world/entity/Entity;)Z", at = @At("HEAD"), cancellable = true, require = 0)
    private void chained_dimensions$keepChainClosed(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        Entity portal = (Entity) (Object) this;
        if (!ImmersivePortals.mayCross(portal, ImmersivePortals.destination(portal), entity)) cir.setReturnValue(false);
    }
}

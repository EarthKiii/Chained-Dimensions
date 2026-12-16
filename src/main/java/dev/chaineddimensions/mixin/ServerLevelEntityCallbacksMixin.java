package dev.chaineddimensions.mixin;

import dev.chaineddimensions.portal.SeeThrough;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Each entity coming into play on the server (spawned, or its chunk loaded): a see-through chain portal left over from
 * a link that was broken while it was out of reach is removed. A tag check for every other entity.
 */
@Mixin(targets = "net.minecraft.server.level.ServerLevel$EntityCallbacks")
public abstract class ServerLevelEntityCallbacksMixin {
    @Inject(method = "onTrackingStart(Lnet/minecraft/world/entity/Entity;)V", at = @At("TAIL"))
    private void chained_dimensions$dropStaleSeeThrough(Entity entity, CallbackInfo ci) {
        SeeThrough.checkTracked(entity);
    }
}

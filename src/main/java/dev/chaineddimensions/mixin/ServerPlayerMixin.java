package dev.chaineddimensions.mixin;

import dev.chaineddimensions.guide.PlayerProgress;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Records each dimension a player arrives in, for the progressive atlas. This vanilla method runs once the player is
 * in the new dimension, both for vanilla travel and for mods that move players themselves but still report the trip
 * (Immersive Portals does), which NeoForge's dimension-change event misses.
 */
@Mixin(ServerPlayer.class)
public abstract class ServerPlayerMixin {
    @Inject(method = "triggerDimensionChangeTriggers(Lnet/minecraft/server/level/ServerLevel;)V", at = @At("TAIL"))
    private void chained_dimensions$recordVisit(ServerLevel origin, CallbackInfo ci) {
        ServerPlayer self = (ServerPlayer) (Object) this;
        PlayerProgress.visit(self, self.level().dimension().location());
    }
}

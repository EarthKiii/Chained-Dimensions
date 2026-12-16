package dev.chaineddimensions.mixin;

import net.minecraft.world.entity.PortalProcessor;
import net.minecraft.world.level.block.Portal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Which portal (block or entity) an entity is currently going through. */
@Mixin(PortalProcessor.class)
public interface PortalProcessorAccessor {
    @Accessor("portal")
    Portal chained_dimensions$getPortal();
}

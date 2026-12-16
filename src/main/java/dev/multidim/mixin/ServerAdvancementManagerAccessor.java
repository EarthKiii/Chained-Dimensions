package dev.multidim.mixin;

import java.util.Map;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.ServerAdvancementManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Lets the chain's advancements (made in code, per world) join the ones loaded from data packs. */
@Mixin(ServerAdvancementManager.class)
public interface ServerAdvancementManagerAccessor {
    @Accessor("advancements")
    Map<ResourceLocation, AdvancementHolder> multidim$advancements();

    @Accessor("advancements")
    void multidim$setAdvancements(Map<ResourceLocation, AdvancementHolder> advancements);
}

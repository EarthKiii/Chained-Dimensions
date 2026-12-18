package dev.chaineddimensions.client;

import dev.chaineddimensions.ChainedDimensions;
import dev.chaineddimensions.guide.KnownChain;
import dev.chaineddimensions.item.KeyData;
import dev.chaineddimensions.registry.ModRegistries;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import dev.chaineddimensions.portal.PortalColors;

@EventBusSubscriber(modid = ChainedDimensions.MODID, value = Dist.CLIENT)
public final class ChainedDimensionsClient {
    @SubscribeEvent
    public static void itemColors(RegisterColorHandlersEvent.Item event) {
        // Layer 0 (blade, at the back) takes the second ingredient's colour (the rare loot), layer 1 (guard) the first's.
        event.register((stack, tintIndex) -> {
            KeyData data = stack.get(ModRegistries.KEY_DATA.get());
            if (data == null || tintIndex > 1) return 0xFFFFFFFF;
            var id = tintIndex == 0 ? data.lootItem() : data.creatureItem();
            return 0xFF000000 | DominantColors.of(BuiltInRegistries.ITEM.get(id));
        }, ModRegistries.KEY.get());
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ModRegistries.PORTAL_BE.get(), ctx -> new PortalRenderer());
        event.registerBlockEntityRenderer(ModRegistries.DIMENSIONAL_CHEST_BE.get(), DimensionalChestRenderer::new);
    }

    /** In-game (not mod-loading) client listeners go on the game bus. */
    @SubscribeEvent
    public static void clientSetup(FMLClientSetupEvent event) {
        // Leaving a world forgets its chain, so the creative tab doesn't offer another world's keys.
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> KnownChain.clear());
        PortalColors.itemColor = id -> DominantColors.of(BuiltInRegistries.ITEM.get(id));
    }

    @SubscribeEvent
    public static void particles(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(ModRegistries.PORTAL_PARTICLE.get(), ChainPortalParticle.Provider::new);
    }

    @SubscribeEvent
    public static void reloadListeners(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) manager -> DominantColors.clear());
    }

    private ChainedDimensionsClient() {}
}

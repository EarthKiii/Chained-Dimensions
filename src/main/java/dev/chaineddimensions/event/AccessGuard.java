package dev.chaineddimensions.event;

import dev.chaineddimensions.Config;
import dev.chaineddimensions.chain.Chain;
import dev.chaineddimensions.item.KeyItem;
import dev.chaineddimensions.mixin.PortalProcessorAccessor;
import dev.chaineddimensions.portal.SealedPortals;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PortalProcessor;
import net.minecraft.world.level.block.Portal;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;

/**
 * Blocks every way into a chained modded dimension except the chain portal: the dimension's own mod portal,
 * items, rituals, commands... Anything that moves an entity across dimensions goes through
 * {@code Entity.changeDimension}, which fires {@link EntityTravelToDimensionEvent}.
 */
public final class AccessGuard {
    /** Entities the chain portal is sending, with the server tick it happens on. */
    private static final Map<UUID, Integer> AUTHORIZED = new ConcurrentHashMap<>();

    public static void authorize(Entity entity) {
        if (entity.getServer() != null) AUTHORIZED.put(entity.getUUID(), entity.getServer().getTickCount());
    }

    public static void onTravel(EntityTravelToDimensionEvent event) {
        Entity entity = event.getEntity();
        if (!(entity.level() instanceof ServerLevel level) || !Chain.isGated(event.getDimension())) return;

        Integer tick = AUTHORIZED.remove(entity.getUUID());
        if (tick != null && tick == level.getServer().getTickCount()) return;

        // Going through another mod's portal (block or entity): always refused, whatever the game mode, and that
        // kind of portal gets sealed. (The "inside this tick" flag is already reset when the trip starts, so any
        // portal in progress counts.)
        PortalProcessor process = entity.portalProcess;
        if (process != null) {
            Portal portal = ((PortalProcessorAccessor) process).chained_dimensions$getPortal();
            SealedPortals.sealAndClose(level, portal, process.getEntryPosition(), event.getDimension());
            entity.portalProcess = null;
        } else if (entity instanceof ServerPlayer player && Config.CREATIVE_BYPASS.get() && (player.isCreative() || player.isSpectator())) {
            return; // commands like /tp or /execute in
        }

        if (entity instanceof ServerPlayer player) {
            player.displayClientMessage(Component.translatable("message.chained_dimensions.blocked", KeyItem.dimensionName(event.getDimension().location())), true);
        }
        event.setCanceled(true);
    }

    private AccessGuard() {}
}

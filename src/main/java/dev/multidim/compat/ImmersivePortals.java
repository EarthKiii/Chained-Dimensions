package dev.multidim.compat;

import dev.multidim.chain.Chain;
import dev.multidim.guide.KnownChain;
import dev.multidim.item.KeyItem;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

/**
 * Immersive Portals moves entities through its portals itself, without the dimension-change event the access guard
 * listens to. Its portals call {@link #mayCross} (through a mixin) before every crossing, on the server and, for the
 * player's seamless teleport, on the client.
 */
public final class ImmersivePortals {
    /** Last tick each player was told, so standing in a portal doesn't spam the message. */
    private static final Map<Entity, Long> LAST_MESSAGE = new WeakHashMap<>();

    /**
     * Whether {@code traveller} may go through {@code portal}, which leads to {@code to}. Portals inside one dimension
     * are always fine; portals into a chained dimension are refused, like every portal that is not the chain's own.
     */
    public static boolean mayCross(Entity portal, @Nullable ResourceKey<Level> to, Entity traveller) {
        if (to == null || to.equals(portal.level().dimension()) || !isGated(to, portal.level().isClientSide())) return true;
        if (traveller instanceof ServerPlayer player) {
            long now = player.serverLevel().getGameTime();
            Long last = LAST_MESSAGE.get(player);
            if (last == null || now - last >= 40) {
                LAST_MESSAGE.put(player, now);
                player.displayClientMessage(Component.translatable("message.multidim.blocked", KeyItem.dimensionName(to.location())), true);
            }
        }
        return false;
    }

    /** The server knows the chain; a client knows what the server sent it. */
    private static boolean isGated(ResourceKey<Level> dimension, boolean clientSide) {
        return clientSide ? KnownChain.isGated(dimension.location()) : Chain.isGated(dimension);
    }

    private ImmersivePortals() {}
}

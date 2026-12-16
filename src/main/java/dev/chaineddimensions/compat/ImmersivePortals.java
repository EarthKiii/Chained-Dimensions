package dev.chaineddimensions.compat;

import dev.chaineddimensions.ChainedDimensions;
import dev.chaineddimensions.chain.Chain;
import dev.chaineddimensions.guide.KnownChain;
import dev.chaineddimensions.item.KeyItem;
import dev.chaineddimensions.portal.PortalBlockEntity;
import dev.chaineddimensions.portal.SeeThrough;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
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
    /** How to read the destination of each portal class (empty handle: this version has no known way). */
    private static final Map<Class<?>, MethodHandle> DESTINATION = new ConcurrentHashMap<>();
    private static final MethodHandle NONE = MethodHandles.constant(Object.class, null);
    private static volatile boolean warned;

    /** Last tick each player was told, so standing in a portal doesn't spam the message. */
    private static final Map<Entity, Long> LAST_MESSAGE = new WeakHashMap<>();

    /**
     * Whether {@code traveller} may go through {@code portal}, which leads to {@code to}. Portals inside one dimension
     * are always fine; portals into a chained dimension are refused, like every portal that is not the chain's own.
     */
    public static boolean mayCross(Entity portal, @Nullable ResourceKey<Level> to, Entity traveller) {
        Level level = portal.level();
        // A chain portal made see-through. The server knows its portals by their tags; one left over from a broken
        // link is removed. Tags don't reach the client, which goes by the opening the portal sits in.
        if (!level.isClientSide() && portal.getTags().contains(SeeThrough.TAG)) {
            if (SeeThrough.isCurrent(portal)) return true;
            SeeThrough.discardLater(portal);
            return false;
        }
        if (level.isClientSide() && level.getBlockEntity(portal.blockPosition()) instanceof PortalBlockEntity be && be.isSeeThrough()) return true;
        if (to == null || to.equals(level.dimension()) || !isGated(to, level.isClientSide())) return true;
        if (traveller instanceof ServerPlayer player) {
            long now = player.serverLevel().getGameTime();
            Long last = LAST_MESSAGE.get(player);
            if (last == null || now - last >= 40) {
                LAST_MESSAGE.put(player, now);
                player.displayClientMessage(Component.translatable("message.chained_dimensions.blocked", KeyItem.dimensionName(to.location())), true);
            }
        }
        return false;
    }

    /**
     * The dimension a portal leads to: its {@code getDestDim()} method, else its {@code dimensionTo} field, else null
     * (then the portal is let through, and a warning says the compat no longer recognises this version).
     */
    @Nullable
    @SuppressWarnings("unchecked")
    public static ResourceKey<Level> destination(Entity portal) {
        MethodHandle handle = DESTINATION.computeIfAbsent(portal.getClass(), ImmersivePortals::findDestination);
        try {
            Object value = handle.invoke(portal);
            return value instanceof ResourceKey<?> key ? (ResourceKey<Level>) key : null;
        } catch (Throwable t) {
            return null;
        }
    }

    private static MethodHandle findDestination(Class<?> type) {
        MethodHandles.Lookup lookup = MethodHandles.publicLookup();
        try {
            return lookup.findVirtual(type, "getDestDim", MethodType.methodType(ResourceKey.class)).asType(MethodType.methodType(Object.class, Object.class));
        } catch (ReflectiveOperationException ignored) {
        }
        try {
            return lookup.findGetter(type, "dimensionTo", ResourceKey.class).asType(MethodType.methodType(Object.class, Object.class));
        } catch (ReflectiveOperationException ignored) {
        }
        if (!warned) {
            warned = true;
            ChainedDimensions.LOGGER.warn("Immersive Portals compat: can't read where {} portals lead in this version; they are not checked", type.getName());
        }
        return MethodHandles.dropArguments(NONE, 0, Object.class);
    }

    /** The server knows the chain; a client knows what the server sent it. */
    private static boolean isGated(ResourceKey<Level> dimension, boolean clientSide) {
        return clientSide ? KnownChain.isGated(dimension.location()) : Chain.isGated(dimension);
    }

    private ImmersivePortals() {}
}

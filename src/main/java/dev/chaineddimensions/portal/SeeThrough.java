package dev.chaineddimensions.portal;

import dev.chaineddimensions.Config;
import dev.chaineddimensions.ChainedDimensions;
import dev.chaineddimensions.compat.iportal.IPortalLinks;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.BlockPos;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.neoforged.fml.ModList;

/**
 * See-through chain portals, with Immersive Portals installed. Each lit opening gets Immersive Portals portals (both
 * faces, both sides) that draw the other side and move entities across seamlessly; the portal blocks stay as the
 * frame's filling, for the colours, the particles and breaking.
 * <p>
 * Only this class touches {@link IPortalLinks} (the one class that uses Immersive Portals), and only once the mod is
 * known to be there. Any failure switches the feature off for the session and leaves normal portals.
 */
public final class SeeThrough {
    private static final String MOD_ID = "immersive_portals_core";
    /** Tags the Immersive Portals portals of a chain portal (server side), with a second tag {@code TAG:<link id>}. */
    public static final String TAG = "chained_dimensions_portal";
    private static volatile boolean broken;

    /** New portals are made see-through. */
    public static boolean enabled() {
        return present() && Config.SEE_THROUGH_PORTALS.get();
    }

    /**
     * Portals already marked see-through act as such (Immersive Portals moves entities, the block doesn't). Without
     * the mod they are normal portals again, so removing it never leaves dead portals. Works on both sides.
     */
    public static boolean present() {
        return !broken && ModList.get() != null && ModList.get().isLoaded(MOD_ID);
    }

    /** Whether this block entity's portal is see-through right now. */
    public static boolean isActive(PortalBlockEntity be) {
        return be.isSeeThrough() && present();
    }

    /** Joins two openings of the same size; marks their blocks see-through. False (normal portals) on failure. */
    public static boolean link(ServerLevel a, FrameShape shapeA, ServerLevel b, FrameShape shapeB) {
        if (!enabled()) return false;
        long id = ThreadLocalRandom.current().nextLong();
        if (id == 0) id = 1;
        // Either opening may still be joined to another one (lit again elsewhere): that one becomes a normal portal.
        unlink(a, shapeA.bottomLeft());
        unlink(b, shapeB.bottomLeft());
        // The blocks first: the new portals are checked against them as they spawn.
        mark(a, shapeA, id);
        mark(b, shapeB, id);
        try {
            IPortalLinks.link(a, shapeA, b, shapeB, idTag(id));
        } catch (Throwable t) {
            fail(t);
            mark(a, shapeA, 0);
            mark(b, shapeB, 0);
            return false;
        }
        return true;
    }

    /**
     * A block of a see-through portal is going: removes its Immersive Portals portals (on both sides), and turns the
     * other side back into a normal portal (it stays lit, as with any portal whose twin breaks).
     */
    public static void unlink(ServerLevel level, BlockPos pos) {
        if (!present()) return;
        try {
            for (IPortalLinks.Place other : IPortalLinks.unlink(level, pos)) {
                ServerLevel otherLevel = level.getServer().getLevel(other.dimension());
                if (otherLevel != null) FrameShape.ofPortal(otherLevel, other.pos()).ifPresent(s -> mark(otherLevel, s, 0));
            }
        } catch (Throwable t) {
            fail(t);
        }
    }

    /**
     * Whether a portal tagged {@link #TAG} still belongs to the opening it sits in. One over there can outlive its link:
     * when its chunk's entities aren't loaded, breaking the frame on this side can't reach it. Such a portal is caught
     * when it comes back into play (see {@link #checkTracked}) or when something tries to cross it.
     */
    public static boolean isCurrent(Entity portal) {
        BlockPos pos = portal.blockPosition();
        if (!portal.level().isLoaded(pos)) return true; // can't tell yet
        return portal.level().getBlockEntity(pos) instanceof PortalBlockEntity be && be.isSeeThrough()
                && portal.getTags().contains(idTag(be.seeThroughId()));
    }

    /** An entity came into play on the server: if it's a left-over chain portal, removes it (next tick, not mid-load). */
    public static void checkTracked(Entity entity) {
        if (!entity.getTags().contains(TAG) || isCurrent(entity) || entity.getServer() == null) return;
        discardLater(entity);
    }

    /** Removes a left-over chain portal on the next tick (it may be found while entities are being iterated). */
    public static void discardLater(Entity portal) {
        var server = portal.getServer();
        if (server != null) server.tell(new TickTask(server.getTickCount(), portal::discard));
    }

    private static String idTag(long id) {
        return TAG + ":" + Long.toHexString(id);
    }

    private static void mark(ServerLevel level, FrameShape shape, long id) {
        for (BlockPos p : shape.positions()) {
            if (level.getBlockEntity(p) instanceof PortalBlockEntity be) be.setSeeThrough(id);
        }
    }

    private static void fail(Throwable t) {
        if (!broken) ChainedDimensions.LOGGER.warn("See-through portals are off: this Immersive Portals version doesn't work with them", t);
        broken = true;
    }

    private SeeThrough() {}
}

package dev.chaineddimensions.compat.iportal;

import dev.chaineddimensions.portal.FrameShape;
import dev.chaineddimensions.portal.SeeThrough;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import qouteall.imm_ptl.core.api.PortalAPI;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.portal.PortalManipulation;

/**
 * The Immersive Portals side of see-through chain portals. Loaded only through
 * {@link dev.chaineddimensions.portal.SeeThrough}, when the mod is installed.
 */
public final class IPortalLinks {
    /** A point inside an opening on the other side. */
    public record Place(ResourceKey<Level> dimension, BlockPos pos) {}

    /**
     * Puts portals on both faces of both openings, each showing and leading to the other, tagged with the link's
     * {@code idTag}. Old portals over there may survive when their chunk's entities aren't loaded; their old id gives
     * them away later.
     */
    public static void link(ServerLevel a, FrameShape shapeA, ServerLevel b, FrameShape shapeB, String idTag) {
        removeIn(a, shapeA);
        removeIn(b, shapeB);
        Portal portal = PortalManipulation.createOrthodoxPortal(Portal.ENTITY_TYPE, a, b, facing(shapeA), shapeA.plane(), shapeB.center());
        portal.addTag(SeeThrough.TAG);
        portal.addTag(idTag);
        PortalAPI.spawnServerEntity(portal);
        // The back face here, and both faces over there.
        PortalManipulation.completeBiWayBiFacedPortal(portal, removed -> {}, added -> {
            added.addTag(SeeThrough.TAG);
            added.addTag(idTag);
        }, Portal.ENTITY_TYPE);
    }

    /** Removes the portals covering {@code pos} and their companions; returns where the other sides were. */
    public static List<Place> unlink(ServerLevel level, BlockPos pos) {
        List<Place> others = new ArrayList<>();
        for (Portal portal : ours(level, new AABB(pos).inflate(0.5))) {
            ServerLevel destination = level.getServer().getLevel(portal.getDestDim());
            BlockPos there = BlockPos.containing(portal.getDestPos());
            if (destination != null) others.add(new Place(destination.dimension(), there));
            PortalManipulation.removeConnectedPortals(portal, p -> {});
            portal.remove(Entity.RemovalReason.KILLED);
        }
        return others;
    }

    private static void removeIn(ServerLevel level, FrameShape shape) {
        for (Portal portal : ours(level, shape.plane().inflate(0.5))) {
            PortalManipulation.removeConnectedPortals(portal, p -> {});
            portal.remove(Entity.RemovalReason.KILLED);
        }
    }

    private static List<Portal> ours(ServerLevel level, AABB box) {
        return level.getEntitiesOfClass(Portal.class, box, p -> p.isAlive() && p.getTags().contains(SeeThrough.TAG));
    }

    /** The side the first portal faces; the back face is added by Immersive Portals. */
    private static Direction facing(FrameShape shape) {
        return shape.axis() == Direction.Axis.X ? Direction.SOUTH : Direction.EAST;
    }

    private IPortalLinks() {}
}

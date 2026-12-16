package dev.chaineddimensions.portal;

import dev.chaineddimensions.Config;
import dev.chaineddimensions.ChainedDimensions;
import dev.chaineddimensions.chain.Chain;
import dev.chaineddimensions.registry.ModRegistries;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Portal;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

/**
 * Other mods' portals that lead into chained dimensions, so they can't be lit or opened at all.
 * A portal is either a block or an entity implementing Minecraft's {@link Portal}.
 * <ul>
 *   <li>Up front: portal blocks and portal entity types from the same mod as a chained dimension.</li>
 *   <li>Learned: any other portal someone tries to go through into a chained dimension.</li>
 * </ul>
 * Sealed blocks can't be placed (Level mixin); sealed entities can't join a level. Each refusal is reported to
 * {@link Refunds} so whatever was used to open the portal is given back.
 */
public final class SealedPortals {
    private static volatile Set<Block> blocks = Set.of();
    private static volatile Set<EntityType<?>> entities = Set.of();

    public static boolean isSealed(Block block) {
        return blocks.contains(block);
    }

    /** Called by the Level mixin when it refuses to place a sealed portal block. */
    public static void onRefusedPlacement(Level level, BlockPos pos) {
        if (level instanceof ServerLevel server) Refunds.portalRefused(server, pos);
    }

    public static void rebuild(MinecraftServer server) {
        Set<Block> b = identitySet();
        Set<EntityType<?>> e = identitySet();
        if (Config.SEAL_FOREIGN_PORTALS.get()) {
            Set<String> gated = Chain.order().stream().filter(Chain::isGated).map(k -> k.location().getNamespace()).collect(Collectors.toSet());
            // A mod that also has a dimension outside the chain (blacklisted) keeps its portals: they may lead there.
            Set<String> free = server.levelKeys().stream().filter(k -> !Chain.isVanilla(k) && !Chain.isGated(k))
                    .map(k -> k.location().getNamespace()).collect(Collectors.toSet());
            for (Block block : BuiltInRegistries.BLOCK) {
                String ns = BuiltInRegistries.BLOCK.getKey(block).getNamespace();
                if (block instanceof Portal && isForeign(ns) && block != ModRegistries.PORTAL.get() && gated.contains(ns) && !free.contains(ns)) b.add(block);
            }
            for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
                String ns = BuiltInRegistries.ENTITY_TYPE.getKey(type).getNamespace();
                if (isForeign(ns) && gated.contains(ns) && !free.contains(ns) && isPortalEntity(type, server.overworld())) e.add(type);
            }
            for (String s : Config.EXTRA_SEALED_PORTALS.get()) {
                ResourceLocation id = ResourceLocation.tryParse(s);
                if (id == null) continue;
                if (BuiltInRegistries.BLOCK.containsKey(id)) b.add(BuiltInRegistries.BLOCK.get(id));
                if (BuiltInRegistries.ENTITY_TYPE.containsKey(id)) e.add(BuiltInRegistries.ENTITY_TYPE.get(id));
            }
        }
        blocks = Collections.unmodifiableSet(b);
        entities = Collections.unmodifiableSet(e);
        if (!b.isEmpty() || !e.isEmpty()) {
            ChainedDimensions.LOGGER.info("Sealed portals: blocks {}, entities {}",
                    b.stream().map(x -> BuiltInRegistries.BLOCK.getKey(x).toString()).sorted().toList(),
                    e.stream().map(x -> BuiltInRegistries.ENTITY_TYPE.getKey(x).toString()).sorted().toList());
        }
    }

    /** For the game tests only: seals exactly these (call {@link #rebuild} to go back to the real sets). */
    public static void sealForTesting(Set<Block> testBlocks, Set<EntityType<?>> testEntities) {
        blocks = Set.copyOf(testBlocks);
        entities = Set.copyOf(testEntities);
    }

    public static void clear() {
        blocks = Set.of();
        entities = Set.of();
    }

    /** Sealed portal entities never join a level: new ones are refused, saved ones are dropped on load. */
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.getLevel() instanceof ServerLevel level && entities.contains(event.getEntity().getType())) {
            event.setCanceled(true);
            if (!event.loadedFromDisk()) Refunds.portalRefused(level, event.getEntity().blockPosition());
        }
    }

    /** EntityType doesn't expose its entity class, so look at a throwaway instance (never added to the world). */
    private static boolean isPortalEntity(EntityType<?> type, ServerLevel level) {
        try {
            Entity entity = type.create(level);
            return entity instanceof Portal;
        } catch (Exception | LinkageError ex) {
            return false;
        }
    }

    /** Never seal vanilla portals: overworld, nether and end stay vanilla. */
    private static boolean isForeign(String namespace) {
        return !namespace.equals("minecraft");
    }

    /**
     * Someone tried to go through {@code portal} (at {@code pos}) into {@code target}: seal that kind of portal
     * and close this one.
     */
    public static void sealAndClose(ServerLevel level, Portal portal, BlockPos pos, ResourceKey<Level> target) {
        if (!Config.SEAL_FOREIGN_PORTALS.get()) return;
        if (portal instanceof Block block && block != ModRegistries.PORTAL.get() && isForeign(BuiltInRegistries.BLOCK.getKey(block).getNamespace())) {
            if (!blocks.contains(block)) {
                Set<Block> copy = identitySet();
                copy.addAll(blocks);
                copy.add(block);
                blocks = Collections.unmodifiableSet(copy);
                ChainedDimensions.LOGGER.info("Sealed portal block {} (it leads to {})", BuiltInRegistries.BLOCK.getKey(block), target.location());
            }
            breakConnected(level, pos, block);
        } else if (portal instanceof Entity entity && isForeign(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getNamespace())) {
            if (!entities.contains(entity.getType())) {
                Set<EntityType<?>> copy = identitySet();
                copy.addAll(entities);
                copy.add(entity.getType());
                entities = Collections.unmodifiableSet(copy);
                ChainedDimensions.LOGGER.info("Sealed portal entity {} (it leads to {})", BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()), target.location());
            }
            entity.discard();
        }
    }

    private static void breakConnected(ServerLevel level, BlockPos pos, Block block) {
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        Set<BlockPos> seen = new HashSet<>();
        queue.add(pos);
        while (!queue.isEmpty() && seen.size() < 4096) {
            BlockPos p = queue.poll();
            if (!seen.add(p) || !level.getBlockState(p).is(block)) continue;
            level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            for (Direction d : Direction.values()) queue.add(p.relative(d));
        }
    }

    private static <T> Set<T> identitySet() {
        return Collections.newSetFromMap(new IdentityHashMap<>());
    }

    private SealedPortals() {}
}

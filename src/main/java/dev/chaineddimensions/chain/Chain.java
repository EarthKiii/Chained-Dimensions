package dev.chaineddimensions.chain;

import dev.chaineddimensions.Config;
import dev.chaineddimensions.ChainedDimensions;
import dev.chaineddimensions.item.KeyData;
import dev.chaineddimensions.portal.Refunds;
import dev.chaineddimensions.portal.SealedPortals;
import dev.chaineddimensions.profile.DimensionProfile;
import dev.chaineddimensions.profile.MaterialPools;
import dev.chaineddimensions.profile.PoolStore;
import dev.chaineddimensions.registry.ModRegistries;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import javax.annotation.Nullable;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkGenerator;

/**
 * The live chain of the running server: End, then every modded dimension in the world's random order.
 * Overworld -> Nether -> End stays vanilla and is not part of this list (except the End as its start).
 */
public final class Chain {
    private static volatile List<ResourceKey<Level>> order = List.of();
    private static volatile Map<ResourceKey<Level>, DimensionProfile> profiles = Map.of();
    /** Each dimension's candidate materials: the draw takes one of each, the dimensional chests several. */
    private static volatile Map<ResourceKey<Level>, MaterialPools> pools = Map.of();
    /** Each level by its chunk generator: world generation only knows the generator, not the dimension. */
    private static volatile Map<ChunkGenerator, ServerLevel> generators = Map.of();

    public static void init(MinecraftServer server) {
        Set<ResourceLocation> blacklist = Config.DIMENSION_BLACKLIST.get().stream()
                .map(ResourceLocation::tryParse).filter(id -> id != null).collect(Collectors.toSet());
        List<ResourceLocation> modded = server.levelKeys().stream()
                .filter(k -> !isVanilla(k))
                .map(ResourceKey::location)
                .filter(id -> !blacklist.contains(id))
                .sorted()
                .toList();

        // Order and materials come from the world seed (same seed, same chain), and are saved with the world.
        long seed = server.getWorldData().worldGenOptions().seed();
        ChainData data = ChainData.get(server);
        List<ResourceLocation> saved = data.update(modded, seed);

        List<ResourceKey<Level>> live = new ArrayList<>();
        live.add(Level.END);
        for (ResourceLocation id : saved) {
            if (modded.contains(id)) live.add(ResourceKey.create(Registries.DIMENSION, id));
        }
        order = List.copyOf(live);
        Map<ChunkGenerator, ServerLevel> byGenerator = new IdentityHashMap<>();
        server.getAllLevels().forEach(level -> byGenerator.put(level.getChunkSource().getGenerator(), level));
        generators = Collections.unmodifiableMap(byGenerator);
        // Candidates are shared by the modpack; each world draws its own materials from them and keeps them.
        pools = Map.copyOf(PoolStore.loadAndComplete(server, order));
        profiles = WorldMaterials.get(server).draw(order, pools, seed, Config.FIXED_MATERIALS.get());
        // Write order and materials right away: a crash before the first autosave would draw them again.
        server.overworld().getDataStorage().save();
        SealedPortals.rebuild(server);
        dev.chaineddimensions.advancement.ChainAdvancements.refresh(server);
        dev.chaineddimensions.item.KeyItem.revealAll = Config.REVEAL_CHAIN.get();
        profiles.forEach((key, p) -> {
            if (next(key).isPresent()) {
                ChainedDimensions.LOGGER.info("  {}: creature={}, loot={}, frame={}", key.location(), p.creatureDrop(), p.rareLoot(), p.frameBlock());
            }
            if (next(key).isPresent() && !p.isComplete()) {
                ChainedDimensions.LOGGER.warn("No complete materials for {}: its key can't be made. Check {}", key.location(), PoolStore.file());
            }
        });

        ChainedDimensions.LOGGER.info("Dimension chain: overworld -> the_nether -> {}",
                order.stream().map(k -> k.location().toString()).collect(Collectors.joining(" -> ")));
    }

    public static void clear() {
        order = List.of();
        profiles = Map.of();
        pools = Map.of();
        generators = Map.of();
        SealedPortals.clear();
        Refunds.clear();
    }

    public static boolean isVanilla(ResourceKey<Level> key) {
        return key == Level.OVERWORLD || key == Level.NETHER || key == Level.END;
    }

    public static List<ResourceKey<Level>> order() {
        return order;
    }

    /** True for the modded dimensions of the chain: the ones whose other ways of access are blocked. */
    public static boolean isGated(ResourceKey<Level> key) {
        return !isVanilla(key) && order.contains(key);
    }

    public static boolean contains(ResourceKey<Level> key) {
        return order.contains(key);
    }

    public static Optional<ResourceKey<Level>> next(ResourceKey<Level> key) {
        int i = order.indexOf(key);
        return i >= 0 && i + 1 < order.size() ? Optional.of(order.get(i + 1)) : Optional.empty();
    }

    @Nullable
    public static DimensionProfile profile(ResourceKey<Level> key) {
        return profiles.get(key);
    }

    @Nullable
    public static MaterialPools pools(ResourceKey<Level> key) {
        return pools.get(key);
    }

    /** The level generated by {@code generator}, once the chain is set up. */
    @Nullable
    public static ServerLevel levelOf(ChunkGenerator generator) {
        return generators.get(generator);
    }

    /** Whether {@code key} has a key of its own (it is in the chain and not last): its dimensional chests open with it. */
    public static boolean hasKey(ResourceKey<Level> key) {
        return next(key).isPresent();
    }

    public static Map<ResourceKey<Level>, DimensionProfile> profiles() {
        return new LinkedHashMap<>(profiles);
    }

    /** The dimension whose key is crafted from these two items (in any order), if it has a next dimension. */
    public static Optional<DimensionProfile> findKeyProfile(Item a, Item b) {
        for (ResourceKey<Level> key : order) {
            DimensionProfile p = profiles.get(key);
            if (p == null || !p.isComplete() || next(key).isEmpty()) continue;
            Item c = p.creatureItem(), l = p.lootItem();
            if ((a == c && b == l) || (a == l && b == c)) return Optional.of(p);
        }
        return Optional.empty();
    }

    /** A fresh key made from the given dimension's materials, or empty if that dimension has no next. */
    public static ItemStack makeKey(ResourceKey<Level> source) {
        DimensionProfile p = profiles.get(source);
        Optional<ResourceKey<Level>> target = next(source);
        if (p == null || !p.isComplete() || target.isEmpty()) return ItemStack.EMPTY;
        ItemStack stack = new ItemStack(ModRegistries.KEY.get());
        stack.set(ModRegistries.KEY_DATA.get(), new KeyData(source.location(), target.get().location(), p.creatureDrop(), p.rareLoot(), order.indexOf(source) + 1));
        return stack;
    }

    private Chain() {}
}

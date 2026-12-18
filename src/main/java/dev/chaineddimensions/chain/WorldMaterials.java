package dev.chaineddimensions.chain;

import dev.chaineddimensions.ChainedDimensions;
import dev.chaineddimensions.profile.Candidate;
import dev.chaineddimensions.profile.DimensionProfile;
import dev.chaineddimensions.profile.MaterialPools;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * The materials this world drew for each dimension, saved with the world so they never change for it.
 * A new world draws again, so every world has its own keys and frames.
 */
public class WorldMaterials extends SavedData {
    private static final String NAME = "chained_dimensions_materials";

    private record Pick(Candidate creature, Candidate loot, ResourceLocation frame) {}

    private final Map<ResourceLocation, Pick> picks = new LinkedHashMap<>();
    /** How many times this world's materials were drawn again with /chained_dimensions reroll: part of the draw's seed. */
    private int rerolls;

    public static WorldMaterials get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(WorldMaterials::new, WorldMaterials::load), NAME);
    }

    /** Forgets this world's draw, so the next {@link #draw} picks everything again (differently, but still from the seed). */
    public void reroll() {
        picks.clear();
        rerolls++;
        setDirty();
    }

    /**
     * Keeps every earlier pick that is still a candidate, and draws the rest: frame blocks are unique within the
     * world, and no item is an ingredient of two keys (so every recipe is unambiguous).
     *
     * @param seed  the world seed: the same seed and candidates give the same materials
     * @param fixed take the first available candidate instead of a random one
     */
    public Map<ResourceKey<Level>, DimensionProfile> draw(List<ResourceKey<Level>> order, Map<ResourceKey<Level>, MaterialPools> pools, long seed, boolean fixed) {
        Random random = Seeds.random(seed, "materials", rerolls);
        Set<ResourceLocation> usedFrames = new HashSet<>(), usedItems = new HashSet<>();

        // Keep valid earlier picks first, so new draws avoid them.
        Map<ResourceLocation, Pick> kept = new HashMap<>();
        for (ResourceKey<Level> key : order) {
            Pick p = picks.get(key.location());
            MaterialPools pool = pools.get(key);
            if (p == null || pool == null || !stillValid(p, pool, key.location())) continue;
            if (usedFrames.contains(p.frame) || usedItems.contains(p.creature.item()) || usedItems.contains(p.loot.item())) continue;
            // Same items, but take source and chance from the current pools (they may have been edited).
            Pick fresh = new Pick(current(pool, p.creature), current(pool, p.loot), p.frame);
            if (!fresh.equals(p)) {
                picks.put(key.location(), fresh);
                setDirty();
                p = fresh;
            }
            kept.put(key.location(), p);
            usedFrames.add(p.frame);
            usedItems.add(p.creature.item());
            usedItems.add(p.loot.item());
        }

        Map<ResourceKey<Level>, DimensionProfile> result = new LinkedHashMap<>();
        for (ResourceKey<Level> key : order) {
            MaterialPools pool = pools.get(key);
            Pick p = kept.get(key.location());
            if (p == null && pool != null) {
                ResourceLocation frame = choose(pool.frameBlocks(), id -> !usedFrames.contains(id), random, fixed);
                List<Candidate> drops = ownMod(pool.creatureDrops(), key.location()), chests = ownMod(pool.rareLoot(), key.location());
                Candidate creature = choose(drops, c -> !usedItems.contains(c.item()), random, fixed);
                Candidate first = creature;
                Candidate loot = choose(chests, c -> !usedItems.contains(c.item()) && (first == null || !c.item().equals(first.item())), random, fixed);
                // Without one of the two kinds, the key is made of two items of the other.
                if (creature == null && loot != null) {
                    Candidate second = loot;
                    creature = choose(chests, c -> !usedItems.contains(c.item()) && !c.item().equals(second.item()), random, fixed);
                } else if (loot == null && creature != null) {
                    loot = choose(drops, c -> !usedItems.contains(c.item()) && !c.item().equals(first.item()), random, fixed);
                }
                if (frame != null && creature != null && loot != null) {
                    p = new Pick(creature, loot, frame);
                    usedFrames.add(frame);
                    usedItems.add(creature.item());
                    usedItems.add(loot.item());
                } else {
                    ChainedDimensions.LOGGER.warn("Not enough candidates left for {} in this world (frame={}, creature={}, loot={})",
                            key.location(), frame, creature == null ? null : creature.item(), loot == null ? null : loot.item());
                }
                if (p != null) {
                    picks.put(key.location(), p);
                    setDirty();
                } else if (picks.remove(key.location()) != null) {
                    setDirty();
                }
            }
            result.put(key, p == null
                    ? DimensionProfile.empty(key.location())
                    : new DimensionProfile(key.location(), p.creature.item(), p.loot.item(), p.frame,
                            p.creature.source(), p.loot.source(), p.creature.chance(), p.loot.chance()));
        }
        return result;
    }

    private static boolean stillValid(Pick p, MaterialPools pool, ResourceLocation dimension) {
        return pool.frameBlocks().contains(p.frame) && !p.creature.item().equals(p.loot.item())
                && offered(p.creature, pool, dimension) && offered(p.loot, pool, dimension);
    }

    /** Whether the dimension still offers this item, as a creature drop or a chest item (keys may use two of one kind). */
    private static boolean offered(Candidate c, MaterialPools pool, ResourceLocation dimension) {
        return ownMod(pool.creatureDrops(), dimension).stream().anyMatch(o -> o.item().equals(c.item()))
                || ownMod(pool.rareLoot(), dimension).stream().anyMatch(o -> o.item().equals(c.item()));
    }

    /**
     * Whether a key can be made in this dimension: it has a frame block, and two different items, a creature drop and a
     * chest item, or two of either kind.
     */
    public static boolean canMakeKey(MaterialPools pool, ResourceLocation dimension) {
        if (pool.frameBlocks().isEmpty()) return false;
        Set<ResourceLocation> items = new HashSet<>();
        ownMod(pool.creatureDrops(), dimension).forEach(c -> items.add(c.item()));
        ownMod(pool.rareLoot(), dimension).forEach(c -> items.add(c.item()));
        return items.size() >= 2;
    }

    /**
     * The candidates from the dimension's own mod (same namespace): a key is made of that mod's items. All of them only
     * when the mod has none (a datapack dimension without items of its own), so its key can still be made.
     */
    public static List<Candidate> ownMod(List<Candidate> candidates, ResourceLocation dimension) {
        List<Candidate> own = candidates.stream().filter(c -> c.item().getNamespace().equals(dimension.getNamespace())).toList();
        return own.isEmpty() ? candidates : own;
    }

    /** The pools' entry for the picked item (its source and chance may have been edited), else the pick itself. */
    private static Candidate current(MaterialPools pool, Candidate picked) {
        return java.util.stream.Stream.concat(pool.creatureDrops().stream(), pool.rareLoot().stream())
                .filter(c -> c.item().equals(picked.item())).findFirst().orElse(picked);
    }

    @Nullable
    private static <T> T choose(List<T> candidates, java.util.function.Predicate<T> allowed, Random random, boolean fixed) {
        List<T> ok = new ArrayList<>(candidates.stream().filter(allowed).toList());
        if (ok.isEmpty()) return null;
        return fixed ? ok.get(0) : ok.get(random.nextInt(ok.size()));
    }

    // ---------------------------------------------------------------- save / load

    private static WorldMaterials load(CompoundTag tag, HolderLookup.Provider registries) {
        WorldMaterials data = new WorldMaterials();
        data.rerolls = tag.getInt("rerolls");
        CompoundTag dims = tag.getCompound("dimensions");
        for (String dim : dims.getAllKeys()) {
            CompoundTag t = dims.getCompound(dim);
            ResourceLocation id = ResourceLocation.tryParse(dim);
            ResourceLocation creature = ResourceLocation.tryParse(t.getString("creature"));
            ResourceLocation loot = ResourceLocation.tryParse(t.getString("loot"));
            ResourceLocation frame = ResourceLocation.tryParse(t.getString("frame"));
            if (id == null || creature == null || loot == null || frame == null || t.getString("frame").isEmpty()) continue;
            data.picks.put(id, new Pick(
                    new Candidate(creature, t.getString("creature_source"), t.getDouble("creature_chance")),
                    new Candidate(loot, t.getString("loot_source"), t.getDouble("loot_chance")),
                    frame));
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag dims = new CompoundTag();
        picks.forEach((dim, p) -> {
            CompoundTag t = new CompoundTag();
            t.putString("creature", p.creature.item().toString());
            t.putString("creature_source", p.creature.source());
            t.putString("loot", p.loot.item().toString());
            t.putString("loot_source", p.loot.source());
            t.putDouble("creature_chance", p.creature.chance());
            t.putDouble("loot_chance", p.loot.chance());
            t.putString("frame", p.frame.toString());
            dims.put(dim.toString(), t);
        });
        tag.put("dimensions", dims);
        tag.putInt("rerolls", rerolls);
        return tag;
    }
}

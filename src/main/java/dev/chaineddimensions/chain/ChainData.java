package dev.chaineddimensions.chain;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** The random dimension order of one world, saved with the world so it never changes. */
public class ChainData extends SavedData {
    private static final String NAME = "chained_dimensions_chain";
    private final List<ResourceLocation> order = new ArrayList<>();

    public static ChainData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(ChainData::new, ChainData::load), NAME);
    }

    private static ChainData load(CompoundTag tag, HolderLookup.Provider registries) {
        ChainData data = new ChainData();
        for (Tag t : tag.getList("order", Tag.TAG_STRING)) {
            ResourceLocation id = ResourceLocation.tryParse(t.getAsString());
            if (id != null) data.order.add(id);
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        order.forEach(id -> list.add(StringTag.valueOf(id.toString())));
        tag.put("order", list);
        return tag;
    }

    /**
     * Appends dimensions not yet in the saved order, shuffled from the world seed. On a new world this shuffles everything;
     * dimensions added by mods installed later go at the end, so the existing order never changes.
     * Dimensions that are gone stay in the saved order (in case the mod comes back) and are skipped by {@link Chain}.
     */
    public List<ResourceLocation> update(Collection<ResourceLocation> available, long seed) {
        List<ResourceLocation> missing = new ArrayList<>(available.stream().filter(id -> !order.contains(id)).sorted().toList());
        if (!missing.isEmpty()) {
            Collections.shuffle(missing, Seeds.random(seed, "order", order.size()));
            order.addAll(missing);
            setDirty();
        }
        return List.copyOf(order);
    }
}

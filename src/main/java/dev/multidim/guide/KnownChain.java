package dev.multidim.guide;

import dev.multidim.item.KeyData;
import dev.multidim.registry.ModRegistries;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * The chain of the world the client is in, as last sent by the server. Plain data (no client classes), read by the
 * creative tab when it builds its contents. Empty on a dedicated server and outside a world.
 */
public final class KnownChain {
    private static volatile List<GuidePayload.Entry> entries = List.of();

    public static void set(List<GuidePayload.Entry> chain) {
        entries = List.copyOf(chain);
    }

    public static void clear() {
        entries = List.of();
    }

    /** One key per step of the chain whose materials are set up, in chain order. */
    public static List<ItemStack> keys() {
        List<GuidePayload.Entry> chain = entries;
        List<ItemStack> keys = new ArrayList<>();
        for (int i = 0; i + 1 < chain.size(); i++) {
            GuidePayload.Entry from = chain.get(i), to = chain.get(i + 1);
            ResourceLocation source = ResourceLocation.tryParse(from.dimension()), target = ResourceLocation.tryParse(to.dimension());
            ResourceLocation creature = ResourceLocation.tryParse(from.creatureDrop()), loot = ResourceLocation.tryParse(from.rareLoot());
            if (source == null || target == null || from.creatureDrop().isEmpty() || from.rareLoot().isEmpty() || creature == null || loot == null) continue;
            ItemStack key = new ItemStack(ModRegistries.KEY.get());
            key.set(ModRegistries.KEY_DATA.get(), new KeyData(source, target, creature, loot));
            keys.add(key);
        }
        return keys;
    }

    private KnownChain() {}
}

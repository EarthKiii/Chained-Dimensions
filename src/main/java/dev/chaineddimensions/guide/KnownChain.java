package dev.chaineddimensions.guide;

import dev.chaineddimensions.item.KeyData;
import dev.chaineddimensions.item.KeyItem;
import dev.chaineddimensions.registry.ModRegistries;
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
    private static volatile boolean lightAnywhere;

    public static void set(List<GuidePayload.Entry> chain, boolean anywhere, boolean revealAll) {
        entries = List.copyOf(chain);
        lightAnywhere = anywhere;
        KeyItem.revealAll = revealAll;
    }

    public static void clear() {
        entries = List.of();
        lightAnywhere = false;
        KeyItem.revealAll = false;
    }

    /** Whether {@code dimension} is a chained dimension (after the End), as far as this client knows. */
    public static boolean isGated(ResourceLocation dimension) {
        List<GuidePayload.Entry> chain = entries;
        for (int i = 1; i < chain.size(); i++) {
            if (chain.get(i).dimension().equals(dimension.toString())) return true;
        }
        return false;
    }

    /** The server's lightAnywhere option: portals can be lit in any dimension. */
    public static boolean lightAnywhere() {
        return lightAnywhere;
    }

    /** One step of the chain: the key from {@code from} to {@code to}, and what it is made of. */
    public record Step(GuidePayload.Entry from, GuidePayload.Entry to, ItemStack key, ResourceLocation creature, ResourceLocation loot) {}

    /** The chain's entry for {@code dimension}, or null if it is not in the chain (or not known yet). */
    @javax.annotation.Nullable
    public static GuidePayload.Entry entry(ResourceLocation dimension) {
        for (GuidePayload.Entry e : entries) {
            if (e.dimension().equals(dimension.toString())) return e;
        }
        return null;
    }

    /** Whether this player has been to {@code dimension} (always true with revealChain). */
    public static boolean visited(ResourceLocation dimension) {
        for (GuidePayload.Entry e : entries) {
            if (e.dimension().equals(dimension.toString())) return e.discovered();
        }
        return false;
    }

    /** The tier of the key made in {@code source}: its place in the chain, 1 for the End. */
    public static int tier(ResourceLocation source) {
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i).dimension().equals(source.toString())) return i + 1;
        }
        return 1;
    }

    /** One key per step of the chain whose materials are set up, in chain order. */
    public static List<ItemStack> keys() {
        return steps().stream().map(Step::key).toList();
    }

    /** Every step of the chain whose materials are set up, in chain order. */
    public static List<Step> steps() {
        List<GuidePayload.Entry> chain = entries;
        List<Step> steps = new ArrayList<>();
        for (int i = 0; i + 1 < chain.size(); i++) {
            GuidePayload.Entry from = chain.get(i), to = chain.get(i + 1);
            ResourceLocation source = ResourceLocation.tryParse(from.dimension()), target = ResourceLocation.tryParse(to.dimension());
            ResourceLocation creature = from.creature().itemId(), loot = from.loot().itemId();
            if (source == null || target == null || creature == null || loot == null) continue;
            ItemStack key = new ItemStack(ModRegistries.KEY.get());
            key.set(ModRegistries.KEY_DATA.get(), new KeyData(source, target, creature, loot, i + 1));
            steps.add(new Step(from, to, key, creature, loot));
        }
        return steps;
    }

    private KnownChain() {}
}

package dev.chaineddimensions.chest;

import dev.chaineddimensions.chain.Chain;
import dev.chaineddimensions.chain.WorldMaterials;
import dev.chaineddimensions.profile.Candidate;
import dev.chaineddimensions.profile.DimensionProfile;
import dev.chaineddimensions.profile.MaterialPools;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

/**
 * A dimensional chest's contents: the dimension's best loot, from the same candidates as its key's ingredients (its own
 * mod's items): 2 or 3 rare creature drops and 2 or 3 rare chest items, in random slots. The two items its key is made
 * from are left out; if its own mod has nothing else, the rest of the dimension's candidates are used. A dimension
 * without one of the two kinds gives both shares from the other.
 */
public final class ChestLoot {
    public static final int MIN_EACH = 2, MAX_EACH = 3;

    public static void fill(NonNullList<ItemStack> slots, ResourceKey<Level> dimension, RandomSource random) {
        MaterialPools pools = Chain.pools(dimension);
        if (pools == null) return;
        DimensionProfile profile = Chain.profile(dimension);
        Set<Item> recipe = new HashSet<>();
        if (profile != null) recipe.addAll(List.of(profile.creatureItem(), profile.lootItem()));
        List<ItemStack> loot = new ArrayList<>();
        List<Item> drops = choices(pools.creatureDrops(), dimension, recipe), chests = choices(pools.rareLoot(), dimension, recipe);
        if (drops.isEmpty() || chests.isEmpty()) {
            loot.addAll(pick(drops.isEmpty() ? chests : drops, share(random) + share(random), random));
        } else {
            loot.addAll(pick(drops, share(random), random));
            loot.addAll(pick(chests, share(random), random));
        }

        List<Integer> free = new ArrayList<>();
        for (int i = 0; i < slots.size(); i++) {
            if (slots.get(i).isEmpty()) free.add(i);
        }
        for (ItemStack stack : loot) {
            if (free.isEmpty()) break;
            slots.set(free.remove(random.nextInt(free.size())), stack);
        }
    }

    /** The pool's items from the dimension's own mod that aren't in its key's recipe, else all its other items. */
    private static List<Item> choices(List<Candidate> pool, ResourceKey<Level> dimension, Set<Item> recipe) {
        List<Item> own = items(WorldMaterials.ownMod(pool, dimension.location()), recipe);
        return own.isEmpty() ? items(pool, recipe) : own;
    }

    private static List<Item> items(List<Candidate> candidates, Set<Item> recipe) {
        List<Item> items = new ArrayList<>();
        for (Candidate c : candidates) {
            Item item = BuiltInRegistries.ITEM.get(c.item());
            if (item != Items.AIR && !recipe.contains(item) && !items.contains(item)) items.add(item);
        }
        return items;
    }

    /** How many items one kind gives: 2 or 3. */
    private static int share(RandomSource random) {
        return MIN_EACH + random.nextInt(MAX_EACH - MIN_EACH + 1);
    }

    /** {@code count} of the items, different ones while there are enough. */
    private static List<ItemStack> pick(List<Item> items, int count, RandomSource random) {
        List<ItemStack> picked = new ArrayList<>();
        if (items.isEmpty()) return picked;
        List<Item> bag = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            if (bag.isEmpty()) bag.addAll(items);
            picked.add(new ItemStack(bag.remove(random.nextInt(bag.size()))));
        }
        return picked;
    }

    private ChestLoot() {}
}

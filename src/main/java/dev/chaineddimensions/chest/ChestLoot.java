package dev.chaineddimensions.chest;

import dev.chaineddimensions.chain.Chain;
import dev.chaineddimensions.chain.WorldMaterials;
import dev.chaineddimensions.profile.Candidate;
import dev.chaineddimensions.profile.MaterialPools;
import java.util.ArrayList;
import java.util.List;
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
 * mod's items): 2 or 3 rare creature drops and 2 or 3 rare chest items, in random slots.
 */
public final class ChestLoot {
    public static final int MIN_EACH = 2, MAX_EACH = 3;

    public static void fill(NonNullList<ItemStack> slots, ResourceKey<Level> dimension, RandomSource random) {
        MaterialPools pools = Chain.pools(dimension);
        if (pools == null) return;
        List<ItemStack> loot = new ArrayList<>();
        loot.addAll(pick(WorldMaterials.ownMod(pools.creatureDrops(), dimension.location()), random));
        loot.addAll(pick(WorldMaterials.ownMod(pools.rareLoot(), dimension.location()), random));

        List<Integer> free = new ArrayList<>();
        for (int i = 0; i < slots.size(); i++) {
            if (slots.get(i).isEmpty()) free.add(i);
        }
        for (ItemStack stack : loot) {
            if (free.isEmpty()) break;
            slots.set(free.remove(random.nextInt(free.size())), stack);
        }
    }

    /** 2 or 3 of the candidates, different ones while there are enough. */
    private static List<ItemStack> pick(List<Candidate> candidates, RandomSource random) {
        List<Item> items = new ArrayList<>();
        for (Candidate c : candidates) {
            Item item = BuiltInRegistries.ITEM.get(c.item());
            if (item != Items.AIR && !items.contains(item)) items.add(item);
        }
        List<ItemStack> picked = new ArrayList<>();
        if (items.isEmpty()) return picked;
        int count = MIN_EACH + random.nextInt(MAX_EACH - MIN_EACH + 1);
        List<Item> bag = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            if (bag.isEmpty()) bag.addAll(items);
            picked.add(new ItemStack(bag.remove(random.nextInt(bag.size()))));
        }
        return picked;
    }

    private ChestLoot() {}
}

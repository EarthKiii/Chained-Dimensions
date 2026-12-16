package dev.chaineddimensions.recipe;

import dev.chaineddimensions.chain.Chain;
import dev.chaineddimensions.profile.DimensionProfile;
import dev.chaineddimensions.registry.ModRegistries;
import java.util.Optional;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/** Shapeless: a dimension's creature drop + its rare loot = the key to the next dimension. Resolved from the live chain. */
public class KeyRecipe extends CustomRecipe {
    public KeyRecipe(CraftingBookCategory category) {
        super(category);
    }

    private static Optional<DimensionProfile> find(CraftingInput input) {
        Item a = null, b = null;
        int count = 0;
        for (ItemStack s : input.items()) {
            if (s.isEmpty()) continue;
            count++;
            if (count == 1) a = s.getItem();
            else if (count == 2) b = s.getItem();
            else return Optional.empty();
        }
        return count == 2 ? Chain.findKeyProfile(a, b) : Optional.empty();
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return find(input).isPresent();
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        return find(input).map(p -> Chain.makeKey(ResourceKey.create(Registries.DIMENSION, p.dimension()))).orElse(ItemStack.EMPTY);
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRegistries.KEY_RECIPE.get();
    }
}

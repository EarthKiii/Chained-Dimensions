package dev.chaineddimensions.compat.jei;

import dev.chaineddimensions.ChainedDimensions;
import dev.chaineddimensions.compat.RecipeViewers;
import dev.chaineddimensions.guide.KnownChain;
import dev.chaineddimensions.item.KeyData;
import dev.chaineddimensions.registry.ModRegistries;
import java.util.ArrayList;
import java.util.List;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.ingredients.subtypes.ISubtypeInterpreter;
import mezz.jei.api.ingredients.subtypes.UidContext;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.registration.ISubtypeRegistration;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapelessRecipe;

/** JEI: every key of the world's chain as a shapeless recipe, plus an info page on where to use it. */
@JeiPlugin
public class ChainedDimensionsJeiPlugin implements IModPlugin {
    @Override
    public ResourceLocation getPluginUid() {
        return ResourceLocation.fromNamespaceAndPath(ChainedDimensions.MODID, "jei");
    }

    /** Keys differ by their data, so each one is its own entry. */
    @Override
    public void registerItemSubtypes(ISubtypeRegistration registration) {
        registration.registerSubtypeInterpreter(ModRegistries.KEY.get(), new ISubtypeInterpreter<>() {
            @Override
            public Object getSubtypeData(ItemStack stack, UidContext context) {
                return stack.get(ModRegistries.KEY_DATA.get());
            }

            @Override
            public String getLegacyStringSubtypeInfo(ItemStack stack, UidContext context) {
                KeyData data = stack.get(ModRegistries.KEY_DATA.get());
                return data == null ? "" : data.source() + ">" + data.target();
            }
        });
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        List<RecipeHolder<CraftingRecipe>> recipes = new ArrayList<>();
        for (KnownChain.Step step : KnownChain.steps()) {
            NonNullList<Ingredient> ingredients = NonNullList.of(Ingredient.EMPTY,
                    Ingredient.of(BuiltInRegistries.ITEM.get(step.creature())), Ingredient.of(BuiltInRegistries.ITEM.get(step.loot())));
            recipes.add(new RecipeHolder<>(RecipeViewers.id("key", step),
                    new ShapelessRecipe("", CraftingBookCategory.MISC, step.key(), ingredients)));
            registration.addItemStackInfo(step.key(), RecipeViewers.info(step).toArray(net.minecraft.network.chat.Component[]::new));
        }
        registration.addRecipes(RecipeTypes.CRAFTING, recipes);
    }
}

package dev.chaineddimensions.compat.emi;

import dev.emi.emi.api.EmiEntrypoint;
import dev.emi.emi.api.EmiPlugin;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiCraftingRecipe;
import dev.emi.emi.api.recipe.EmiInfoRecipe;
import dev.emi.emi.api.stack.Comparison;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.chaineddimensions.compat.RecipeViewers;
import dev.chaineddimensions.guide.KnownChain;
import dev.chaineddimensions.registry.ModRegistries;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;

/** EMI: every key of the world's chain as a shapeless recipe, plus an info page on where to use it. */
@EmiEntrypoint
public class ChainedDimensionsEmiPlugin implements EmiPlugin {
    @Override
    public void register(EmiRegistry registry) {
        // Keys differ by their data, so each one is its own entry.
        registry.setDefaultComparison(ModRegistries.KEY.get(), Comparison.compareData(s -> s.getItemStack().get(ModRegistries.KEY_DATA.get())));
        // The index may already hold keys from the creative tab: list each key once, after the atlas.
        registry.removeEmiStacks(s -> s.getItemStack().is(ModRegistries.KEY.get()));
        EmiStack after = EmiStack.of(ModRegistries.GUIDE.get());
        for (KnownChain.Step step : KnownChain.steps()) {
            EmiStack key = EmiStack.of(step.key());
            registry.addEmiStackAfter(key, after);
            after = key;
            List<EmiIngredient> inputs = List.of(EmiStack.of(BuiltInRegistries.ITEM.get(step.creature())), EmiStack.of(BuiltInRegistries.ITEM.get(step.loot())));
            registry.addRecipe(new EmiCraftingRecipe(inputs, key, RecipeViewers.id("key", step), true));
            List<EmiIngredient> shown = RecipeViewers.frameStack(step).isEmpty()
                    ? List.of(key) : List.of(key, EmiStack.of(RecipeViewers.frameStack(step)));
            registry.addRecipe(new EmiInfoRecipe(shown, RecipeViewers.info(step), RecipeViewers.id("info", step)));
        }
    }
}

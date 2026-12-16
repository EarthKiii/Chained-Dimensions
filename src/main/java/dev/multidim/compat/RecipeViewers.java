package dev.multidim.compat;

import dev.multidim.Multidim;
import dev.multidim.guide.KnownChain;
import dev.multidim.item.KeyItem;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** What JEI and EMI show for the current world's chain, shared by both plugins. */
public final class RecipeViewers {
    /** A stable id per step, for the viewers' recipe ids. */
    public static ResourceLocation id(String kind, KnownChain.Step step) {
        ResourceLocation from = step.from().dimensionId();
        return ResourceLocation.fromNamespaceAndPath(Multidim.MODID, "/" + kind + "/" + from.getNamespace() + "/" + from.getPath());
    }

    public static Block frame(KnownChain.Step step) {
        ResourceLocation id = ResourceLocation.tryParse(step.from().frameBlock());
        return id == null ? Blocks.AIR : BuiltInRegistries.BLOCK.get(id);
    }

    /** The info page of a key: which frame to build, and where it leads. */
    public static List<Component> info(KnownChain.Step step) {
        Block frame = frame(step);
        Component frameName = frame == Blocks.AIR ? Component.literal("?") : frame.getName();
        if (!KeyItem.revealAll) {
            // Every key is listed: naming its dimensions would give the chain away.
            return List.of(Component.translatable(KnownChain.lightAnywhere() ? "info.multidim.key_hidden_anywhere" : "info.multidim.key_hidden", frameName));
        }
        Component to = KeyItem.dimensionName(step.to().dimensionId());
        return List.of(KnownChain.lightAnywhere()
                ? Component.translatable("info.multidim.key_anywhere", frameName, to)
                : Component.translatable("info.multidim.key", frameName, KeyItem.dimensionName(step.from().dimensionId()), to));
    }

    public static ItemStack frameStack(KnownChain.Step step) {
        return new ItemStack(frame(step));
    }

    private RecipeViewers() {}
}

package dev.multidim.profile;

import javax.annotation.Nullable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * The materials a dimension gives in this world, drawn from its {@link MaterialPools}.
 *
 * @param creatureDrop   common boss loot, or a rare (<= 3%) regular mob drop
 * @param rareLoot       item found in about 3% of the dimension's chests
 * @param frameBlock     block the portal frame to the next dimension is built from
 * @param creatureSource where the creature drop comes from (guide hint): an entity id, or free text
 * @param lootSource     where the rare loot comes from (guide hint): a loot table id, or free text
 */
public record DimensionProfile(
        ResourceLocation dimension,
        @Nullable ResourceLocation creatureDrop,
        @Nullable ResourceLocation rareLoot,
        @Nullable ResourceLocation frameBlock,
        String creatureSource,
        String lootSource) {

    public Item creatureItem() {
        return creatureDrop == null ? Items.AIR : BuiltInRegistries.ITEM.get(creatureDrop);
    }

    public Item lootItem() {
        return rareLoot == null ? Items.AIR : BuiltInRegistries.ITEM.get(rareLoot);
    }

    public Block frame() {
        return frameBlock == null ? Blocks.AIR : BuiltInRegistries.BLOCK.get(frameBlock);
    }

    public boolean isComplete() {
        return creatureItem() != Items.AIR && lootItem() != Items.AIR && frame() != Blocks.AIR && creatureItem() != lootItem();
    }
}

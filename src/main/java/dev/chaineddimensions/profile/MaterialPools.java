package dev.chaineddimensions.profile;

import java.util.List;
import net.minecraft.resources.ResourceLocation;

/**
 * Everything a dimension could give to reach the next one. Each world draws one of each (see WorldMaterials),
 * so a new world gets new keys and frames.
 *
 * @param creatureDrops common boss loot, or rare (<= 3%) regular mob drops
 * @param rareLoot      items found in about 3% of the dimension's chests
 * @param frameBlocks   natural blocks of the dimension that can build the portal frame
 */
public record MaterialPools(ResourceLocation dimension, List<Candidate> creatureDrops, List<Candidate> rareLoot, List<ResourceLocation> frameBlocks) {}

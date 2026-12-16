package dev.chaineddimensions.profile;

import net.minecraft.resources.ResourceLocation;

/**
 * One possible ingredient.
 *
 * @param item   the item
 * @param source where it comes from, shown in the guide: an entity id, a loot table id, or any text ("" if unknown)
 * @param chance measured chance per kill / per chest (0..1), or -1 if unknown (hand-written entries)
 */
public record Candidate(ResourceLocation item, String source, double chance) {}

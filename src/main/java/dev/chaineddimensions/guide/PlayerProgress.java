package dev.chaineddimensions.guide;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.chaineddimensions.registry.ModRegistries;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

/**
 * What a player has done, kept with the player (and through death).
 *
 * @param receivedGuide the atlas was given on a first join
 * @param visited       every dimension the player has been in, in the order they first got there
 */
public record PlayerProgress(boolean receivedGuide, List<ResourceLocation> visited) {
    public static final PlayerProgress EMPTY = new PlayerProgress(false, List.of());

    public static final Codec<PlayerProgress> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.BOOL.optionalFieldOf("received_guide", false).forGetter(PlayerProgress::receivedGuide),
            ResourceLocation.CODEC.listOf().optionalFieldOf("visited", List.of()).forGetter(PlayerProgress::visited)
    ).apply(i, PlayerProgress::new));

    public static PlayerProgress of(Player player) {
        return player.getData(ModRegistries.PROGRESS);
    }

    public static Set<ResourceLocation> visited(Player player) {
        return new LinkedHashSet<>(of(player).visited());
    }

    /** Records that the player is in {@code dimension}; returns true if it is a first visit. */
    public static boolean visit(Player player, ResourceLocation dimension) {
        PlayerProgress p = of(player);
        if (p.visited.contains(dimension)) return false;
        Set<ResourceLocation> visited = new LinkedHashSet<>(p.visited);
        visited.add(dimension);
        player.setData(ModRegistries.PROGRESS, new PlayerProgress(p.receivedGuide, List.copyOf(visited)));
        return true;
    }

    public static void markGuideReceived(Player player) {
        PlayerProgress p = of(player);
        player.setData(ModRegistries.PROGRESS, new PlayerProgress(true, p.visited));
    }
}

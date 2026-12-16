package dev.chaineddimensions.guide;

import dev.chaineddimensions.Config;
import dev.chaineddimensions.ChainedDimensions;
import dev.chaineddimensions.chain.Chain;
import dev.chaineddimensions.profile.DimensionProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

/**
 * Server -> client: this world's chain and materials, to open the Dimensional Atlas.
 *
 * @param lightAnywhere the server's lightAnywhere option: portals can be lit in any dimension
 */
public record GuidePayload(List<Entry> entries, boolean lightAnywhere) implements CustomPacketPayload {
    public static final Type<GuidePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ChainedDimensions.MODID, "guide"));

    /**
     * One ingredient of a key. Empty strings mean "not configured".
     *
     * @param source an entity id, a loot table id, or free text
     * @param chance measured chance per kill / per chest (0..1), or -1 if unknown
     */
    public record Material(String item, String source, float chance) {
        public static final Material NONE = new Material("", "", -1);
        public static final StreamCodec<RegistryFriendlyByteBuf, Material> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Material::item,
                ByteBufCodecs.STRING_UTF8, Material::source,
                ByteBufCodecs.FLOAT, Material::chance,
                Material::new);

        @Nullable
        public ResourceLocation itemId() {
            return item.isEmpty() ? null : ResourceLocation.tryParse(item);
        }
    }

    /**
     * One dimension of the chain (End first).
     *
     * @param discovered the player has been there (or the server reveals the whole chain): the Atlas shows its name and
     *                   the way onward from it
     */
    public record Entry(String dimension, Material creature, Material loot, String frameBlock, boolean discovered) {
        public static final StreamCodec<RegistryFriendlyByteBuf, Entry> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Entry::dimension,
                Material.STREAM_CODEC, Entry::creature,
                Material.STREAM_CODEC, Entry::loot,
                ByteBufCodecs.STRING_UTF8, Entry::frameBlock,
                ByteBufCodecs.BOOL, Entry::discovered,
                Entry::new);

        public ResourceLocation dimensionId() {
            return ResourceLocation.parse(dimension);
        }
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, GuidePayload> STREAM_CODEC = StreamCodec.composite(
            Entry.STREAM_CODEC.apply(ByteBufCodecs.list()), GuidePayload::entries,
            ByteBufCodecs.BOOL, GuidePayload::lightAnywhere,
            GuidePayload::new);

    /** The whole chain, each dimension marked discovered if in {@code visited} (all of them for null or revealChain). */
    public static List<Entry> chainEntries(@Nullable Set<ResourceLocation> visited) {
        return entries(Config.REVEAL_CHAIN.get() ? null : visited);
    }

    /** The chain as {@code visited} sees it; the revealChain option marks every dimension discovered. */
    public static GuidePayload forPlayer(Set<ResourceLocation> visited) {
        return new GuidePayload(entries(Config.REVEAL_CHAIN.get() ? null : visited), Config.LIGHT_ANYWHERE.get());
    }

    private static List<Entry> entries(@Nullable Set<ResourceLocation> visited) {
        List<Entry> entries = new ArrayList<>();
        for (ResourceKey<Level> key : Chain.order()) {
            DimensionProfile p = Chain.profile(key);
            boolean discovered = visited == null || visited.contains(key.location());
            entries.add(p == null
                    ? new Entry(key.location().toString(), Material.NONE, Material.NONE, "", discovered)
                    : new Entry(key.location().toString(),
                            new Material(str(p.creatureDrop()), p.creatureSource(), (float) p.creatureChance()),
                            new Material(str(p.rareLoot()), p.lootSource(), (float) p.lootChance()),
                            str(p.frameBlock()), discovered));
        }
        return entries;
    }

    private static String str(@Nullable ResourceLocation id) {
        return id == null ? "" : id.toString();
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}

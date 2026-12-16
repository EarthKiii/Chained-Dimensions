package dev.multidim.guide;

import dev.multidim.Config;
import dev.multidim.Multidim;
import dev.multidim.chain.Chain;
import dev.multidim.profile.DimensionProfile;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

/** Server -> client: this world's chain and materials, to open the Dimensional Atlas. */
/**
 * @param lightAnywhere the server's lightAnywhere option: portals can be lit in any dimension
 */
public record GuidePayload(List<Entry> entries, boolean lightAnywhere) implements CustomPacketPayload {
    public static final Type<GuidePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Multidim.MODID, "guide"));

    /** One dimension of the chain (End first). Empty strings mean "not configured". */
    public record Entry(String dimension, String creatureDrop, String rareLoot, String frameBlock, String creatureSource, String lootSource) {
        public static final StreamCodec<RegistryFriendlyByteBuf, Entry> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Entry::dimension,
                ByteBufCodecs.STRING_UTF8, Entry::creatureDrop,
                ByteBufCodecs.STRING_UTF8, Entry::rareLoot,
                ByteBufCodecs.STRING_UTF8, Entry::frameBlock,
                ByteBufCodecs.STRING_UTF8, Entry::creatureSource,
                ByteBufCodecs.STRING_UTF8, Entry::lootSource,
                Entry::new);
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, GuidePayload> STREAM_CODEC = StreamCodec.composite(
            Entry.STREAM_CODEC.apply(ByteBufCodecs.list()), GuidePayload::entries,
            ByteBufCodecs.BOOL, GuidePayload::lightAnywhere,
            GuidePayload::new);

    public static GuidePayload fromChain() {
        List<Entry> entries = new ArrayList<>();
        for (ResourceKey<Level> key : Chain.order()) {
            DimensionProfile p = Chain.profile(key);
            entries.add(p == null
                    ? new Entry(key.location().toString(), "", "", "", "", "")
                    : new Entry(key.location().toString(), str(p.creatureDrop()), str(p.rareLoot()), str(p.frameBlock()), p.creatureSource(), p.lootSource()));
        }
        return new GuidePayload(entries, Config.LIGHT_ANYWHERE.get());
    }

    private static String str(ResourceLocation id) {
        return id == null ? "" : id.toString();
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}

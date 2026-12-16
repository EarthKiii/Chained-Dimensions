package dev.multidim.guide;

import dev.multidim.Multidim;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Server -> client on join: this world's chain and materials, so the creative tab can offer its keys. */
public record ChainSyncPayload(List<GuidePayload.Entry> entries) implements CustomPacketPayload {
    public static final Type<ChainSyncPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Multidim.MODID, "chain_sync"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ChainSyncPayload> STREAM_CODEC =
            GuidePayload.Entry.STREAM_CODEC.apply(ByteBufCodecs.list()).map(ChainSyncPayload::new, ChainSyncPayload::entries);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}

package dev.chaineddimensions.guide;

import dev.chaineddimensions.ChainedDimensions;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Server -> client on join: this world's chain and materials, so the creative tab can offer its keys. */
public record ChainSyncPayload(List<GuidePayload.Entry> entries, boolean lightAnywhere, boolean revealAll) implements CustomPacketPayload {
    public static final Type<ChainSyncPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ChainedDimensions.MODID, "chain_sync"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ChainSyncPayload> STREAM_CODEC = StreamCodec.composite(
            GuidePayload.Entry.STREAM_CODEC.apply(ByteBufCodecs.list()), ChainSyncPayload::entries,
            ByteBufCodecs.BOOL, ChainSyncPayload::lightAnywhere,
            ByteBufCodecs.BOOL, ChainSyncPayload::revealAll,
            ChainSyncPayload::new);

    /** The chain for this player: every step's materials, and which dimensions they have been to (for key tooltips). */
    public static ChainSyncPayload forPlayer(net.minecraft.server.level.ServerPlayer player) {
        return new ChainSyncPayload(GuidePayload.chainEntries(PlayerProgress.visited(player)),
                dev.chaineddimensions.Config.LIGHT_ANYWHERE.get(), dev.chaineddimensions.Config.REVEAL_CHAIN.get());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}

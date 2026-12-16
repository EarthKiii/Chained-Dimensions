package dev.multidim.guide;

import dev.multidim.Config;
import dev.multidim.registry.ModRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class GuideEvents {
    private static final String RECEIVED_TAG = "multidim_received_guide";

    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        // The handler body only runs on clients, so the client-only screen class is never loaded on a server.
        event.registrar("1")
                .playToClient(GuidePayload.TYPE, GuidePayload.STREAM_CODEC,
                        (payload, ctx) -> ctx.enqueueWork(() -> dev.multidim.client.ClientAccess.openGuide(payload)))
                .playToClient(ChainSyncPayload.TYPE, ChainSyncPayload.STREAM_CODEC,
                        (payload, ctx) -> ctx.enqueueWork(() -> KnownChain.set(payload.entries())));
    }

    /** Sends the current chain to every online player (after a reload), for their creative tab. */
    public static void syncAll(net.minecraft.server.MinecraftServer server) {
        ChainSyncPayload payload = new ChainSyncPayload(GuidePayload.fromChain().entries());
        server.getPlayerList().getPlayers().forEach(p -> PacketDistributor.sendToPlayer(p, payload));
    }

    /** Sends the chain (for the creative tab's keys) and gives the atlas once per player, on their first join. */
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        Player player = event.getEntity();
        if (player instanceof ServerPlayer serverPlayer) {
            PacketDistributor.sendToPlayer(serverPlayer, new ChainSyncPayload(GuidePayload.fromChain().entries()));
        }
        if (!Config.GIVE_GUIDE_ON_JOIN.get()) return;
        CompoundTag data = player.getPersistentData();
        if (data.getBoolean(RECEIVED_TAG)) return;
        data.putBoolean(RECEIVED_TAG, true);
        ItemStack guide = new ItemStack(ModRegistries.GUIDE.get());
        if (!player.getInventory().add(guide)) player.drop(guide, false);
    }

    private GuideEvents() {}
}

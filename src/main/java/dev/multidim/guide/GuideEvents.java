package dev.multidim.guide;

import dev.multidim.Config;
import dev.multidim.registry.ModRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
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
                        (payload, ctx) -> ctx.enqueueWork(() -> KnownChain.set(payload.entries(), payload.lightAnywhere(), payload.revealAll())));
    }

    /** Sends the current chain to every online player (after a reload), for their creative tab. */
    public static void syncAll(net.minecraft.server.MinecraftServer server) {
        ChainSyncPayload payload = ChainSyncPayload.current();
        server.getPlayerList().getPlayers().forEach(p -> send(p, payload));
    }

    /**
     * Sends the chain (for the creative tab and recipe viewers) on join and after /reload. This event comes just before
     * the recipes are sent, so JEI and EMI already know the chain when they load them.
     */
    public static void onDatapackSync(OnDatapackSyncEvent event) {
        ChainSyncPayload payload = ChainSyncPayload.current();
        event.getRelevantPlayers().forEach(p -> send(p, payload));
    }

    /** Remembers where the player is, and gives the atlas once per player, on their first join. */
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        Player player = event.getEntity();
        PlayerProgress.visit(player, player.level().dimension().location());
        if (!Config.GIVE_GUIDE_ON_JOIN.get()) return;
        // The old flag lived in the persistent data, which is lost on death: read it once, then keep the attachment.
        CompoundTag data = player.getPersistentData();
        if (PlayerProgress.of(player).receivedGuide() || data.getBoolean(RECEIVED_TAG)) {
            if (!PlayerProgress.of(player).receivedGuide()) PlayerProgress.markGuideReceived(player);
            return;
        }
        PlayerProgress.markGuideReceived(player);
        ItemStack guide = new ItemStack(ModRegistries.GUIDE.get());
        if (!player.getInventory().add(guide)) player.drop(guide, false);
    }

    /** Remembers each dimension a player reaches, for the progressive atlas. */
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        PlayerProgress.visit(event.getEntity(), event.getTo().location());
    }

    /**
     * Also looks where each player is, twice a second: some mods move players between dimensions without the
     * dimension-change event (seamless portals, for one), and the atlas must still learn about the trip.
     */
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (player.level().isClientSide() || player.tickCount % 10 != 0) return;
        PlayerProgress.visit(player, player.level().dimension().location());
    }

    /** Sends {@code payload} if the player's client can receive it (fake players and test players can't). */
    public static void send(net.minecraft.server.level.ServerPlayer player, net.minecraft.network.protocol.common.custom.CustomPacketPayload payload) {
        if (player.connection != null && player.connection.hasChannel(payload)) PacketDistributor.sendToPlayer(player, payload);
    }

    private GuideEvents() {}
}

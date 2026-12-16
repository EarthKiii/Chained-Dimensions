package dev.chaineddimensions.portal;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Gives back what was used to open a sealed portal. Works for any mod, without knowing its items:
 * <ul>
 *   <li>Held items: every right click remembers the held stack as it was before the click. If a sealed portal is
 *       refused during that same click, the stack is put back as it was (count, durability, contents).</li>
 *   <li>Thrown items (e.g. an item tossed into a pool): dropped items next to the refused portal are remembered at
 *       that moment; at the end of the tick any of them that was used up is restored.</li>
 * </ul>
 */
public final class Refunds {
    private static final double PLAYER_RANGE = 24, ITEM_RANGE = 3;

    private record Use(ServerPlayer player, InteractionHand hand, ItemStack before, int tick) {}

    private static final class Refusal {
        final ServerLevel level;
        final BlockPos pos;
        final int tick;
        final Map<ItemEntity, ItemStack> items = new IdentityHashMap<>();

        Refusal(ServerLevel level, BlockPos pos, int tick) {
            this.level = level;
            this.pos = pos;
            this.tick = tick;
        }
    }

    private static final Map<UUID, Use> USES = new HashMap<>();
    private static final List<Refusal> REFUSALS = new ArrayList<>();

    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        remember(event);
    }

    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        remember(event);
    }

    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        remember(event);
    }

    private static void remember(PlayerInteractEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            USES.put(player.getUUID(), new Use(player, event.getHand(), event.getItemStack().copy(), player.server.getTickCount()));
        }
    }

    /** A sealed portal was just refused at {@code pos}. One refusal per place and tick (a portal is many blocks). */
    static void portalRefused(ServerLevel level, BlockPos pos) {
        int tick = level.getServer().getTickCount();
        Refusal refusal = null;
        for (Refusal r : REFUSALS) {
            if (r.level == level && r.tick == tick && r.pos.closerThan(pos, 32)) {
                refusal = r;
                break;
            }
        }
        if (refusal == null) {
            refusal = new Refusal(level, pos.immutable(), tick);
            REFUSALS.add(refusal);
        }
        for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(ITEM_RANGE))) {
            refusal.items.putIfAbsent(item, item.getItem().copy());
        }
    }

    /** End of every server tick: settle the refusals seen so far. */
    public static void onServerTick(ServerTickEvent.Post event) {
        if (REFUSALS.isEmpty()) {
            if (!USES.isEmpty()) USES.values().removeIf(u -> u.tick < event.getServer().getTickCount() - 1);
            return;
        }
        for (Refusal r : REFUSALS) {
            boolean refunded = false;
            for (Use use : USES.values()) {
                if (use.tick != r.tick || use.player.level() != r.level || use.player.isRemoved()) continue;
                if (!use.player.blockPosition().closerThan(r.pos, PLAYER_RANGE)) continue;
                ItemStack now = use.player.getItemInHand(use.hand);
                if (!ItemStack.matches(now, use.before)) {
                    use.player.setItemInHand(use.hand, use.before.copy());
                    refunded = true;
                }
                use.player.displayClientMessage(Component.translatable("message.chained_dimensions.sealed"), true);
            }
            for (Map.Entry<ItemEntity, ItemStack> e : r.items.entrySet()) {
                ItemEntity item = e.getKey();
                ItemStack before = e.getValue();
                if (item.isRemoved()) {
                    // Picked up by a player is not "used up".
                    if (item.getRemovalReason() != null && item.getRemovalReason().shouldDestroy() && !before.isEmpty()) {
                        ItemEntity back = new ItemEntity(r.level, item.getX(), item.getY(), item.getZ(), before.copy());
                        back.setDefaultPickUpDelay();
                        r.level.addFreshEntity(back);
                        refunded = true;
                    }
                } else if (!ItemStack.matches(item.getItem(), before)) {
                    item.setItem(before.copy());
                    refunded = true;
                }
            }
            if (refunded) dev.chaineddimensions.ChainedDimensions.LOGGER.debug("Refunded the item used on a sealed portal at {}", r.pos);
        }
        REFUSALS.clear();
        USES.values().removeIf(u -> u.tick < event.getServer().getTickCount() - 1);
    }

    public static void clear() {
        USES.clear();
        REFUSALS.clear();
    }

    private Refunds() {}
}

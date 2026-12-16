package dev.chaineddimensions.item;

import dev.chaineddimensions.Config;
import dev.chaineddimensions.chain.Chain;
import dev.chaineddimensions.portal.FrameShape;
import dev.chaineddimensions.portal.PortalTravel;
import net.minecraft.server.level.ServerLevel;
import dev.chaineddimensions.profile.DimensionProfile;
import dev.chaineddimensions.registry.ModRegistries;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Unit;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/**
 * Used like flint and steel on a frame of the source dimension's block, in the source dimension (or the next one).
 * <p>
 * A key reads "Key to ???" until it is revealed: crafting it or lighting a portal with it marks that stack, which then
 * keeps its real name wherever it goes. So the creative tab and recipe viewers, which list every key, don't give the
 * chain away.
 * <p>
 * A key is also a sword: a netherite sword's stats, plus {@link #DAMAGE_PER_TIER} attack damage and
 * {@link #SPEED_PER_TIER} attack speed for each step of the chain ({@link KeyData#tier()}, 1 for the End's key).
 */
public class KeyItem extends SwordItem {
    public static final float DAMAGE_PER_TIER = 1.0F;
    public static final float SPEED_PER_TIER = 0.2F;
    /** A netherite sword's modifiers: 3 + the tier's 4 damage (8 shown), and -2.4 speed (1.6 shown). */
    private static final float BASE_DAMAGE = 3.0F, BASE_SPEED = -2.4F;

    private static final Component UNKNOWN = Component.literal("???");

    /**
     * The revealChain option: every key shows its names. Set by the server when the chain is built, and on clients
     * from the server's chain sync (one JVM in single player, where both agree).
     */
    public static volatile boolean revealAll;

    public KeyItem(Properties properties) {
        super(Tiers.NETHERITE, properties.fireResistant());
    }

    /** The stack's stats come from its tier (used while the stack has no attribute modifiers of its own). */
    @Override
    public ItemAttributeModifiers getDefaultAttributeModifiers(ItemStack stack) {
        KeyData data = stack.get(ModRegistries.KEY_DATA.get());
        int tier = data == null ? 0 : Math.max(1, data.tier());
        return createAttributes(Tiers.NETHERITE, BASE_DAMAGE + DAMAGE_PER_TIER * tier, BASE_SPEED + SPEED_PER_TIER * tier);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Level level = ctx.getLevel();
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        Player player = ctx.getPlayer();
        ItemStack stack = ctx.getItemInHand();
        KeyData data = stack.get(ModRegistries.KEY_DATA.get());
        if (data == null) return fail(player, Component.translatable("message.chained_dimensions.key.blank"));

        ResourceKey<Level> source = ResourceKey.create(Registries.DIMENSION, data.source());
        if (!Chain.contains(source)) return fail(player, Component.translatable("message.chained_dimensions.key.unknown", shownName(stack, data.source())));
        Optional<ResourceKey<Level>> next = Chain.next(source);
        if (next.isEmpty()) return fail(player, Component.translatable("message.chained_dimensions.key.last"));
        ResourceKey<Level> here = level.dimension();
        if (!Config.LIGHT_ANYWHERE.get() && !here.equals(source) && !here.equals(next.get())) {
            return fail(player, Component.translatable("message.chained_dimensions.key.wrong_dimension",
                    shownName(stack, source.location()), shownName(stack, next.get().location())));
        }
        DimensionProfile profile = Chain.profile(source);
        if (profile == null || profile.frameBlock() == null) return fail(player, Component.translatable("message.chained_dimensions.key.unknown", shownName(stack, data.source())));

        BlockPos inside = ctx.getClickedPos().relative(ctx.getClickedFace());
        Optional<FrameShape> shape = FrameShape.find(level, inside, profile.frame());
        if (shape.isEmpty()) {
            return fail(player, Component.translatable("message.chained_dimensions.key.no_frame", profile.frame().getName()));
        }
        // Leads to the key's destination, or back to its own dimension when lit at the destination.
        ResourceKey<Level> destination = here.equals(next.get()) ? source : next.get();
        shape.get().fill(level, source, destination);
        PortalTravel.linkSeeThrough((ServerLevel) level, shape.get()); // with Immersive Portals: see-through
        level.playSound(null, inside, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 1.0F, 0.8F);
        level.playSound(null, inside, SoundEvents.END_PORTAL_FRAME_FILL, SoundSource.BLOCKS, 1.0F, 1.0F);
        reveal(stack); // this key's holder has now seen where it goes
        if (player != null) stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(ctx.getHand()));
        return InteractionResult.CONSUME;
    }

    private static InteractionResult fail(Player player, Component message) {
        if (player != null) player.displayClientMessage(message, true);
        return InteractionResult.FAIL;
    }

    /** Crafting a key reveals it: by a player (result slot, shift-click included) or by a Crafter. */
    @Override
    public void onCraftedPostProcess(ItemStack stack, Level level) {
        reveal(stack);
    }

    @Override
    public Component getName(ItemStack stack) {
        KeyData data = stack.get(ModRegistries.KEY_DATA.get());
        return data == null ? super.getName(stack) : Component.translatable("item.chained_dimensions.key.to", shownName(stack, data.target()));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        KeyData data = stack.get(ModRegistries.KEY_DATA.get());
        if (data == null || !isRevealed(stack)) return;
        tooltip.add(Component.translatable("tooltip.chained_dimensions.key.from", dimensionName(data.source())).withStyle(ChatFormatting.GRAY));
    }

    public static boolean isRevealed(ItemStack stack) {
        return revealAll || stack.has(ModRegistries.KEY_REVEALED.get());
    }

    public static void reveal(ItemStack stack) {
        if (stack.has(ModRegistries.KEY_DATA.get())) stack.set(ModRegistries.KEY_REVEALED.get(), Unit.INSTANCE);
    }

    /** The dimension's name, or "???" if this key is not revealed. */
    private static Component shownName(ItemStack stack, ResourceLocation id) {
        return isRevealed(stack) ? dimensionName(id) : UNKNOWN;
    }

    /** "twilightforest:twilight_forest" -> "Twilight Forest", unless a translation exists. */
    public static Component dimensionName(ResourceLocation id) {
        String[] words = id.getPath().replace('/', ' ').split("_");
        StringBuilder sb = new StringBuilder();
        for (String w : words) {
            if (w.isEmpty()) continue;
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(w.substring(0, 1).toUpperCase(Locale.ROOT)).append(w.substring(1));
        }
        return Component.translatableWithFallback("dimension." + id.getNamespace() + "." + id.getPath().replace('/', '.'), sb.toString());
    }
}

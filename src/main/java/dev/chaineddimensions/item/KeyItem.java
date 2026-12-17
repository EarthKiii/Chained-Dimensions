package dev.chaineddimensions.item;

import dev.chaineddimensions.Config;
import dev.chaineddimensions.chain.Chain;
import dev.chaineddimensions.guide.KnownChain;
import dev.chaineddimensions.guide.PlayerProgress;
import dev.chaineddimensions.portal.FrameShape;
import dev.chaineddimensions.portal.PortalTravel;
import net.minecraft.server.level.ServerLevel;
import dev.chaineddimensions.profile.DimensionProfile;
import dev.chaineddimensions.registry.ModRegistries;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.SwordItem;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.common.SimpleTier;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/**
 * Used like flint and steel on a frame of the source dimension's block, in the source dimension (or the next one).
 * <p>
 * A key is named after the dimension it is made in. Where it leads shows in its tooltip once the player has been to
 * that dimension, so the creative tab and recipe viewers, which list every key, don't give the rest of the chain away.
 * <p>
 * A key is also a sword: a netherite sword's stats, plus {@link #DAMAGE_PER_TIER} attack damage and
 * {@link #SPEED_PER_TIER} attack speed for each step of the chain ({@link KeyData#tier()}, 1 for the End's key), but
 * only a golden sword's durability: lighting a portal, unlocking a chest and every hit wear it down.
 */
public class KeyItem extends SwordItem {
    public static final float DAMAGE_PER_TIER = 1.5F;
    public static final float SPEED_PER_TIER = 0.2F;
    /** A netherite sword's modifiers: 3 + the tier's 4 damage (8 shown), and -2.4 speed (1.6 shown). */
    static final float BASE_DAMAGE = 3.0F, BASE_SPEED = -2.4F;
    /** Netherite in all but durability, which is gold's. */
    public static final Tier TIER = new SimpleTier(BlockTags.INCORRECT_FOR_NETHERITE_TOOL, Tiers.GOLD.getUses(), Tiers.NETHERITE.getSpeed(),
            Tiers.NETHERITE.getAttackDamageBonus(), Tiers.NETHERITE.getEnchantmentValue(), () -> Ingredient.of(Items.NETHERITE_INGOT));

    private static final Component UNKNOWN = Component.literal("???");

    /**
     * The revealChain option: every key shows its names. Set by the server when the chain is built, and on clients
     * from the server's chain sync (one JVM in single player, where both agree).
     */
    public static volatile boolean revealAll;

    public KeyItem(Properties properties) {
        super(TIER, properties.fireResistant());
    }

    /** The stack's stats come from its tier (used while the stack has no attribute modifiers of its own). */
    @Override
    public ItemAttributeModifiers getDefaultAttributeModifiers(ItemStack stack) {
        KeyData data = stack.get(ModRegistries.KEY_DATA.get());
        int tier = data == null ? 0 : Math.max(1, data.tier());
        return createAttributes(TIER, BASE_DAMAGE + DAMAGE_PER_TIER * tier, BASE_SPEED + SPEED_PER_TIER * tier);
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
        if (!Chain.contains(source)) return fail(player, Component.translatable("message.chained_dimensions.key.unknown", dimensionName(data.source())));
        Optional<ResourceKey<Level>> next = Chain.next(source);
        if (next.isEmpty()) return fail(player, Component.translatable("message.chained_dimensions.key.last"));
        ResourceKey<Level> here = level.dimension();
        if (!Config.LIGHT_ANYWHERE.get() && !here.equals(source) && !here.equals(next.get())) {
            return fail(player, Component.translatable("message.chained_dimensions.key.wrong_dimension",
                    dimensionName(source.location()),
                    destinationName(data, id -> player != null && PlayerProgress.visited(player).contains(id))));
        }
        DimensionProfile profile = Chain.profile(source);
        if (profile == null || profile.frameBlock() == null) return fail(player, Component.translatable("message.chained_dimensions.key.unknown", dimensionName(data.source())));

        BlockPos inside = ctx.getClickedPos().relative(ctx.getClickedFace());
        Optional<FrameShape> shape = FrameShape.find(level, inside, profile.frame());
        if (shape.isEmpty()) {
            return fail(player, Component.translatable("message.chained_dimensions.key.no_frame", profile.frame().getName()));
        }
        light((ServerLevel) level, inside, shape.get(), source, next.get());
        if (player != null) stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(ctx.getHand()));
        return InteractionResult.CONSUME;
    }

    /**
     * Lights the portal of the link {@code source -> next} in {@code shape}: it leads to {@code next}, or back to
     * {@code source} when lit in {@code next}.
     */
    static void light(ServerLevel level, BlockPos inside, FrameShape shape, ResourceKey<Level> source, ResourceKey<Level> next) {
        ResourceKey<Level> destination = level.dimension().equals(next) ? source : next;
        shape.fill(level, source, destination);
        PortalTravel.linkSeeThrough(level, shape); // with Immersive Portals: see-through
        level.playSound(null, inside, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 1.0F, 0.8F);
        level.playSound(null, inside, SoundEvents.END_PORTAL_FRAME_FILL, SoundSource.BLOCKS, 1.0F, 1.0F);
    }

    static InteractionResult fail(Player player, Component message) {
        if (player != null) player.displayClientMessage(message, true);
        return InteractionResult.FAIL;
    }

    /** Named after the dimension it is made in: "End Key", "Twilight Forest Key". */
    @Override
    public Component getName(ItemStack stack) {
        KeyData data = stack.get(ModRegistries.KEY_DATA.get());
        return data == null ? super.getName(stack) : Component.translatable("item.chained_dimensions.key.of", shortName(data.source()));
    }

    /** Where the key leads, once this player has been to the key's own dimension (client side). */
    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        KeyData data = stack.get(ModRegistries.KEY_DATA.get());
        if (data == null) return;
        tooltip.add(Component.translatable("tooltip.chained_dimensions.key.opens", destinationName(data, KnownChain::visited)).withStyle(ChatFormatting.GRAY));
    }

    /**
     * The name of the dimension {@code data} leads to, or "???" until its own dimension is in {@code visited} (the
     * revealChain option shows them all).
     */
    public static Component destinationName(KeyData data, Predicate<ResourceLocation> visited) {
        return revealAll || visited.test(data.source()) ? dimensionName(data.target()) : UNKNOWN;
    }

    /** A dimension's name for a key: "End" rather than "The End", unless a ".short" translation says otherwise. */
    public static Component shortName(ResourceLocation id) {
        String path = id.getPath();
        String bare = path.startsWith("the_") ? path.substring(4) : path;
        return Component.translatableWithFallback("dimension." + id.getNamespace() + "." + path.replace('/', '.') + ".short", pretty(bare));
    }

    /** "twilightforest:twilight_forest" -> "Twilight Forest", unless a translation exists. */
    public static Component dimensionName(ResourceLocation id) {
        return Component.translatableWithFallback("dimension." + id.getNamespace() + "." + id.getPath().replace('/', '.'), pretty(id.getPath()));
    }

    /** "twilight_forest" -> "Twilight Forest". */
    private static String pretty(String path) {
        StringBuilder sb = new StringBuilder();
        for (String w : path.replace('/', ' ').replace('_', ' ').split(" ")) {
            if (w.isEmpty()) continue;
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(w.substring(0, 1).toUpperCase(Locale.ROOT)).append(w.substring(1));
        }
        return sb.toString();
    }
}

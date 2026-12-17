package dev.chaineddimensions.item;

import dev.chaineddimensions.Config;
import dev.chaineddimensions.chain.Chain;
import dev.chaineddimensions.portal.FrameShape;
import dev.chaineddimensions.profile.DimensionProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.Unbreakable;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/**
 * A creative-only key (no recipe) that lights any of the chain's portals and opens every dimensional chest. It fights
 * like a tier 1 key (the End's) and never wears out.
 * <p>
 * In a frame, it lights the portal whose frame block it is made of, choosing among the chain's links that start or end
 * in the current dimension (all links with the lightAnywhere option), the ones starting here first.
 */
public class MasterKeyItem extends KeyItem {
    public MasterKeyItem(Properties properties) {
        super(properties.rarity(Rarity.EPIC).component(DataComponents.UNBREAKABLE, new Unbreakable(true)));
    }

    @Override
    public ItemAttributeModifiers getDefaultAttributeModifiers(ItemStack stack) {
        return createAttributes(TIER, BASE_DAMAGE + DAMAGE_PER_TIER, BASE_SPEED + SPEED_PER_TIER);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.translatable(getDescriptionId(stack));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.chained_dimensions.master_key").withStyle(ChatFormatting.GRAY));
    }

    /** The sources of the links this key may light in {@code here}: those starting here, then those ending here. */
    public static List<ResourceKey<Level>> links(ResourceKey<Level> here, boolean anywhere) {
        List<ResourceKey<Level>> starting = new ArrayList<>(), ending = new ArrayList<>(), others = new ArrayList<>();
        for (ResourceKey<Level> source : Chain.order()) {
            Optional<ResourceKey<Level>> next = Chain.next(source);
            if (next.isEmpty()) continue;
            if (source.equals(here)) starting.add(source);
            else if (next.get().equals(here)) ending.add(source);
            else if (anywhere) others.add(source);
        }
        starting.addAll(ending);
        starting.addAll(others);
        return starting;
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Level level = ctx.getLevel();
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        BlockPos inside = ctx.getClickedPos().relative(ctx.getClickedFace());
        List<ResourceKey<Level>> links = links(level.dimension(), Config.LIGHT_ANYWHERE.get());
        if (links.isEmpty()) return fail(ctx.getPlayer(), Component.translatable("message.chained_dimensions.master_key.no_link"));

        List<Component> frames = new ArrayList<>();
        for (ResourceKey<Level> source : links) {
            DimensionProfile profile = Chain.profile(source);
            if (profile == null || profile.frameBlock() == null) continue;
            Optional<FrameShape> shape = FrameShape.find(level, inside, profile.frame());
            if (shape.isPresent()) {
                light((ServerLevel) level, inside, shape.get(), source, Chain.next(source).orElseThrow());
                return InteractionResult.CONSUME;
            }
            Component name = profile.frame().getName();
            if (!frames.contains(name)) frames.add(name);
        }
        return fail(ctx.getPlayer(), Component.translatable("message.chained_dimensions.key.no_frame",
                ComponentUtils.formatList(frames, Component.literal(", "))));
    }
}

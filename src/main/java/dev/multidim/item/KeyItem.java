package dev.multidim.item;

import dev.multidim.Config;
import dev.multidim.chain.Chain;
import dev.multidim.portal.FrameShape;
import dev.multidim.profile.DimensionProfile;
import dev.multidim.registry.ModRegistries;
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
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/** Used like flint and steel on a frame of the source dimension's block, in the source dimension (or the next one). */
public class KeyItem extends Item {
    public KeyItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Level level = ctx.getLevel();
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        Player player = ctx.getPlayer();
        ItemStack stack = ctx.getItemInHand();
        KeyData data = stack.get(ModRegistries.KEY_DATA.get());
        if (data == null) return fail(player, Component.translatable("message.multidim.key.blank"));

        ResourceKey<Level> source = ResourceKey.create(Registries.DIMENSION, data.source());
        if (!Chain.contains(source)) return fail(player, Component.translatable("message.multidim.key.unknown", dimensionName(data.source())));
        Optional<ResourceKey<Level>> next = Chain.next(source);
        if (next.isEmpty()) return fail(player, Component.translatable("message.multidim.key.last"));
        ResourceKey<Level> here = level.dimension();
        if (!Config.LIGHT_ANYWHERE.get() && !here.equals(source) && !here.equals(next.get())) {
            return fail(player, Component.translatable("message.multidim.key.wrong_dimension",
                    dimensionName(source.location()), dimensionName(next.get().location())));
        }
        DimensionProfile profile = Chain.profile(source);
        if (profile == null || profile.frameBlock() == null) return fail(player, Component.translatable("message.multidim.key.unknown", dimensionName(data.source())));

        BlockPos inside = ctx.getClickedPos().relative(ctx.getClickedFace());
        Optional<FrameShape> shape = FrameShape.find(level, inside, profile.frame());
        if (shape.isEmpty()) {
            return fail(player, Component.translatable("message.multidim.key.no_frame", profile.frame().getName()));
        }
        // Leads to the key's destination, or back to its own dimension when lit at the destination.
        ResourceKey<Level> destination = here.equals(next.get()) ? source : next.get();
        shape.get().fill(level, source, destination);
        level.playSound(null, inside, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 1.0F, 0.8F);
        level.playSound(null, inside, SoundEvents.END_PORTAL_FRAME_FILL, SoundSource.BLOCKS, 1.0F, 1.0F);
        if (player != null) stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(ctx.getHand()));
        return InteractionResult.CONSUME;
    }

    private static InteractionResult fail(Player player, Component message) {
        if (player != null) player.displayClientMessage(message, true);
        return InteractionResult.FAIL;
    }

    @Override
    public Component getName(ItemStack stack) {
        KeyData data = stack.get(ModRegistries.KEY_DATA.get());
        return data == null ? super.getName(stack) : Component.translatable("item.multidim.key.to", dimensionName(data.target()));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        KeyData data = stack.get(ModRegistries.KEY_DATA.get());
        if (data == null) return;
        tooltip.add(Component.translatable("tooltip.multidim.key.from", dimensionName(data.source())).withStyle(ChatFormatting.GRAY));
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

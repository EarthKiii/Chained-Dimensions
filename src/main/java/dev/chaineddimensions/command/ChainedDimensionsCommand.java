package dev.chaineddimensions.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.chaineddimensions.chain.Chain;
import dev.chaineddimensions.profile.DimensionProfile;
import dev.chaineddimensions.chain.WorldMaterials;
import dev.chaineddimensions.guide.GuideEvents;
import dev.chaineddimensions.profile.PoolStore;
import net.minecraft.server.MinecraftServer;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.DimensionArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * /chained_dimensions chain — show the order and materials; /chained_dimensions key <dimension> — get that dimension's
 * key; /chained_dimensions chest — place a locked dimensional chest here (testing).
 */
public final class ChainedDimensionsCommand {
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("chained_dimensions")
                .requires(src -> src.hasPermission(2))
                .then(Commands.literal("chain").executes(ctx -> showChain(ctx.getSource())))
                .then(Commands.literal("reload").executes(ctx -> reload(ctx.getSource(), false)))
                .then(Commands.literal("reroll").executes(ctx -> reload(ctx.getSource(), true)))
                .then(Commands.literal("key")
                        .then(Commands.argument("dimension", DimensionArgument.dimension())
                                .executes(ctx -> giveKey(ctx.getSource(), DimensionArgument.getDimension(ctx, "dimension")))))
                .then(Commands.literal("chest").executes(ctx -> placeChest(ctx.getSource()))));
    }

    private static int placeChest(CommandSourceStack src) {
        ServerLevel level = src.getLevel();
        if (!Chain.hasKey(level.dimension())) {
            src.sendFailure(Component.literal(level.dimension().location() + " has no key, so no dimensional chests"));
            return 0;
        }
        net.minecraft.core.BlockPos pos = net.minecraft.core.BlockPos.containing(src.getPosition());
        net.minecraft.core.Direction facing = src.getEntity() == null ? net.minecraft.core.Direction.NORTH : src.getEntity().getDirection().getOpposite();
        level.setBlockAndUpdate(pos, dev.chaineddimensions.registry.ModRegistries.DIMENSIONAL_CHEST.get().defaultBlockState()
                .setValue(dev.chaineddimensions.chest.DimensionalChestBlock.FACING, facing));
        src.sendSuccess(() -> Component.literal("Placed a locked " + level.dimension().location() + " chest"), true);
        return 1;
    }

    private static int showChain(CommandSourceStack src) {
        List<ResourceKey<Level>> order = Chain.order();
        src.sendSystemMessage(Component.literal("Overworld -> Nether -> End (vanilla)").withStyle(ChatFormatting.GOLD));
        for (int i = 0; i < order.size(); i++) {
            ResourceKey<Level> key = order.get(i);
            DimensionProfile p = Chain.profile(key);
            String line = (i + 1) + ". " + key.location();
            if (i + 1 < order.size()) {
                line += p == null ? "  [no materials]" : "  key=" + p.creatureDrop() + " + " + p.rareLoot() + "  frame=" + p.frameBlock();
            } else {
                line += "  (last)";
            }
            ChatFormatting color = i + 1 < order.size() && (p == null || !p.isComplete()) ? ChatFormatting.RED : ChatFormatting.WHITE;
            src.sendSystemMessage(Component.literal(line).withStyle(color));
        }
        if (!Chain.excluded().isEmpty()) {
            src.sendSystemMessage(Component.literal("Left out (no key can be made there): "
                    + Chain.excluded().stream().map(Object::toString).collect(java.util.stream.Collectors.joining(", "))).withStyle(ChatFormatting.GRAY));
        }
        src.sendSystemMessage(Component.literal("Materials file: " + PoolStore.file()).withStyle(ChatFormatting.GRAY));
        return order.size();
    }

    /**
     * reload: reads dimensions.json again (keeping this world's materials that are still candidates).
     * reroll: also draws this world's materials again. Portals already lit keep their old frame and colours.
     */
    private static int reload(CommandSourceStack src, boolean reroll) {
        MinecraftServer server = src.getServer();
        if (reroll) WorldMaterials.get(server).reroll();
        Chain.init(server);
        GuideEvents.syncAll(server);
        src.sendSuccess(() -> Component.literal(reroll ? "Materials drawn again for this world." : "Candidates reloaded."), true);
        return showChain(src);
    }

    private static int giveKey(CommandSourceStack src, ServerLevel level) throws CommandSyntaxException {
        ItemStack key = Chain.makeKey(level.dimension());
        if (key.isEmpty()) {
            src.sendFailure(Component.literal("No key for " + level.dimension().location() + " (not in the chain, last, or materials incomplete)"));
            return 0;
        }
        src.getPlayerOrException().getInventory().add(key);
        return 1;
    }

    private ChainedDimensionsCommand() {}
}

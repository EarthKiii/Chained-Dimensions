package dev.multidim.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.multidim.chain.Chain;
import dev.multidim.profile.DimensionProfile;
import dev.multidim.chain.WorldMaterials;
import dev.multidim.guide.GuideEvents;
import dev.multidim.profile.PoolStore;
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

/** /multidim chain — show the order and materials; /multidim key <dimension> — get that dimension's key (testing). */
public final class MultidimCommand {
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("multidim")
                .requires(src -> src.hasPermission(2))
                .then(Commands.literal("chain").executes(ctx -> showChain(ctx.getSource())))
                .then(Commands.literal("reload").executes(ctx -> reload(ctx.getSource(), false)))
                .then(Commands.literal("reroll").executes(ctx -> reload(ctx.getSource(), true)))
                .then(Commands.literal("key")
                        .then(Commands.argument("dimension", DimensionArgument.dimension())
                                .executes(ctx -> giveKey(ctx.getSource(), DimensionArgument.getDimension(ctx, "dimension"))))));
    }

    private static int showChain(CommandSourceStack src) {
        List<ResourceKey<Level>> order = Chain.order();
        src.sendSystemMessage(Component.literal("Overworld -> Nether -> End (vanilla)").withStyle(ChatFormatting.GOLD));
        for (int i = 0; i < order.size(); i++) {
            ResourceKey<Level> key = order.get(i);
            DimensionProfile p = Chain.profile(key);
            String line = (i + 1) + ". " + key.location();
            if (i + 1 < order.size()) {
                line += p == null ? "  [no materials]" : "  creature=" + p.creatureDrop() + "  loot=" + p.rareLoot() + "  frame=" + p.frameBlock();
            } else {
                line += "  (last)";
            }
            ChatFormatting color = i + 1 < order.size() && (p == null || !p.isComplete()) ? ChatFormatting.RED : ChatFormatting.WHITE;
            src.sendSystemMessage(Component.literal(line).withStyle(color));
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
        dev.multidim.item.KeyItem.reveal(key);
        if (key.isEmpty()) {
            src.sendFailure(Component.literal("No key for " + level.dimension().location() + " (not in the chain, last, or materials incomplete)"));
            return 0;
        }
        src.getPlayerOrException().getInventory().add(key);
        return 1;
    }

    private MultidimCommand() {}
}

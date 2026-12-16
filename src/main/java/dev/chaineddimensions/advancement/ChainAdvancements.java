package dev.chaineddimensions.advancement;

import com.google.common.collect.ImmutableMap;
import dev.chaineddimensions.Config;
import dev.chaineddimensions.ChainedDimensions;
import dev.chaineddimensions.chain.Chain;
import dev.chaineddimensions.item.KeyItem;
import dev.chaineddimensions.mixin.ServerAdvancementManagerAccessor;
import dev.chaineddimensions.registry.ModRegistries;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementNode;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.advancements.TreeNodePosition;
import net.minecraft.advancements.critereon.ChangeDimensionTrigger;
import net.minecraft.advancements.critereon.InventoryChangeTrigger;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ServerAdvancementManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * The "Dimensional Chain" advancement tab, made for each world from its chain: reach the End (root), craft a key, then
 * one advancement per chained dimension in world order, the last one a challenge. Dimension advancements are hidden
 * until done, unless the revealChain option is on.
 */
public final class ChainAdvancements {
    private static final String PREFIX = "chain/";
    private static final ResourceLocation ROOT = id("root");
    private static final ResourceLocation BACKGROUND = ResourceLocation.withDefaultNamespace("textures/gui/advancements/backgrounds/end.png");

    /** Replaces the chain advancements in {@code manager} with ones made from the current chain. */
    public static void addTo(ServerAdvancementManager manager) {
        ServerAdvancementManagerAccessor access = (ServerAdvancementManagerAccessor) manager;
        Map<ResourceLocation, AdvancementHolder> current = access.chained_dimensions$advancements();
        if (manager.tree().get(ROOT) != null) manager.tree().remove(Set.of(ROOT)); // and every child

        ImmutableMap.Builder<ResourceLocation, AdvancementHolder> all = ImmutableMap.builder();
        current.forEach((id, holder) -> {
            if (!isOurs(id)) all.put(id, holder);
        });
        List<AdvancementHolder> ours = build();
        ours.forEach(h -> all.put(h.id(), h));
        access.chained_dimensions$setAdvancements(all.buildOrThrow());

        if (ours.isEmpty()) return;
        manager.tree().addAll(ours);
        AdvancementNode root = manager.tree().get(ROOT);
        if (root != null) TreeNodePosition.run(root);
    }

    /** After the chain changed: rebuilds the advancements and resends them to everyone online. */
    public static void refresh(MinecraftServer server) {
        addTo(server.getAdvancements());
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            player.getAdvancements().save(); // reload reads progress back from disk
            player.getAdvancements().reload(server.getAdvancements());
            player.getAdvancements().flushDirty(player);
        }
    }

    private static List<AdvancementHolder> build() {
        List<ResourceKey<Level>> order = Chain.order();
        List<AdvancementHolder> list = new ArrayList<>();
        if (order.size() < 2) return list;
        boolean hidden = !Config.REVEAL_CHAIN.get();
        int steps = order.size() - 1;

        AdvancementHolder root = Advancement.Builder.advancement()
                .display(new ItemStack(ModRegistries.GUIDE.get()),
                        Component.translatable("advancement.chained_dimensions.root.title"),
                        Component.translatable("advancement.chained_dimensions.root.description", steps),
                        BACKGROUND, AdvancementType.TASK, false, false, false)
                .addCriterion("entered_end", ChangeDimensionTrigger.TriggerInstance.changedDimensionTo(Level.END))
                .build(ROOT);
        list.add(root);

        list.add(Advancement.Builder.advancement()
                .parent(root)
                .display(new ItemStack(ModRegistries.KEY.get()),
                        Component.translatable("advancement.chained_dimensions.key.title"),
                        Component.translatable("advancement.chained_dimensions.key.description"),
                        null, AdvancementType.TASK, true, true, false)
                .addCriterion("has_key", InventoryChangeTrigger.TriggerInstance.hasItems(ModRegistries.KEY.get()))
                .build(id("key")));

        AdvancementHolder parent = root;
        for (int i = 1; i < order.size(); i++) {
            ResourceKey<Level> dim = order.get(i);
            boolean last = i == order.size() - 1;
            ItemStack icon = Chain.makeKey(order.get(i - 1));
            if (icon.isEmpty()) icon = new ItemStack(ModRegistries.KEY.get());
            Component name = KeyItem.dimensionName(dim.location());
            Component title = last ? Component.translatable("advancement.chained_dimensions.last.title") : name;
            Component description = last
                    ? Component.translatable("advancement.chained_dimensions.last.description", name)
                    : Component.translatable("advancement.chained_dimensions.enter.description", name, i, steps);
            parent = Advancement.Builder.advancement()
                    .parent(parent)
                    .display(icon, title, description, null,
                            last ? AdvancementType.CHALLENGE : AdvancementType.GOAL, true, true, hidden)
                    .addCriterion("entered", ChangeDimensionTrigger.TriggerInstance.changedDimensionTo(dim))
                    .build(id("enter/" + dim.location().getNamespace() + "/" + dim.location().getPath()));
            list.add(parent);
        }
        return list;
    }

    private static boolean isOurs(ResourceLocation id) {
        return id.getNamespace().equals(ChainedDimensions.MODID) && id.getPath().startsWith(PREFIX);
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(ChainedDimensions.MODID, PREFIX + path);
    }

    private ChainAdvancements() {}
}

package dev.chaineddimensions.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.chaineddimensions.ChainedDimensions;
import dev.chaineddimensions.chest.DimensionalChestBlock;
import dev.chaineddimensions.chest.DimensionalChestBlockEntity;
import dev.chaineddimensions.guide.GuidePayload;
import dev.chaineddimensions.guide.KnownChain;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * Draws the chest model twice: its body in the colour of the dimension's rare loot, then its trim (every edge, and the
 * latch) in the colour of its creature drop, the two colours of that dimension's key. The two textures never overlap.
 */
public class DimensionalChestRenderer implements BlockEntityRenderer<DimensionalChestBlockEntity> {
    private static final ResourceLocation BODY = ResourceLocation.fromNamespaceAndPath(ChainedDimensions.MODID, "textures/entity/dimensional_chest/body.png");
    private static final ResourceLocation TRIM = ResourceLocation.fromNamespaceAndPath(ChainedDimensions.MODID, "textures/entity/dimensional_chest/trim.png");
    private static final int DEFAULT_BODY = 0x6E4F8A, DEFAULT_TRIM = 0xD8B24A;

    private final ModelPart lid, lock, bottom;

    public DimensionalChestRenderer(BlockEntityRendererProvider.Context ctx) {
        ModelPart root = ctx.bakeLayer(ModelLayers.CHEST);
        lid = root.getChild("lid");
        lock = root.getChild("lock");
        bottom = root.getChild("bottom");
    }

    @Override
    public void render(DimensionalChestBlockEntity chest, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        pose.pushPose();
        pose.translate(0.5F, 0.5F, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(-chest.getBlockState().getValue(DimensionalChestBlock.FACING).toYRot()));
        pose.translate(-0.5F, -0.5F, -0.5F);

        float open = 1.0F - chest.getOpenNess(partialTick);
        open = 1.0F - open * open * open;
        lid.xRot = -(open * (float) (Math.PI / 2));
        lock.xRot = lid.xRot;

        GuidePayload.Entry entry = KnownChain.entry(chest.dimension().location());
        int body = entry == null ? DEFAULT_BODY : colour(entry.loot().itemId(), DEFAULT_BODY);
        int trim = entry == null ? DEFAULT_TRIM : colour(entry.creature().itemId(), DEFAULT_TRIM);
        draw(pose, buffers.getBuffer(RenderType.entityCutout(BODY)), light, overlay, body);
        draw(pose, buffers.getBuffer(RenderType.entityCutout(TRIM)), light, overlay, trim);
        pose.popPose();
    }

    private void draw(PoseStack pose, VertexConsumer consumer, int light, int overlay, int rgb) {
        int argb = 0xFF000000 | rgb;
        lid.render(pose, consumer, light, overlay, argb);
        lock.render(pose, consumer, light, overlay, argb);
        bottom.render(pose, consumer, light, overlay, argb);
    }

    private static int colour(ResourceLocation item, int fallback) {
        if (item == null) return fallback;
        Item it = BuiltInRegistries.ITEM.get(item);
        return it == Items.AIR ? fallback : DominantColors.of(it);
    }
}

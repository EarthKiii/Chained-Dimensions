package dev.multidim.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.multidim.Multidim;
import dev.multidim.portal.PortalBlock;
import dev.multidim.portal.PortalBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Draws the portal surface with a gradient between the two key colours (creature drop, rare loot) that waves
 * across the portal over time. Each corner's colour depends on its world position, so the gradient flows
 * seamlessly across the blocks of one portal.
 */
public class PortalRenderer implements BlockEntityRenderer<PortalBlockEntity> {
    public static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(Multidim.MODID, "block/portal");
    /** Colours for portals that have no ingredients stored. */
    private static final int DEFAULT_A = 0x7A3CFF, DEFAULT_B = 0x3CC8FF;
    private static final float NEAR = 6 / 16F, FAR = 10 / 16F;

    /** Wave settings: speed in radians per second, spatial frequency in radians per block. */
    private static final float SPEED = 1.6F, ALONG_FREQ = 0.55F, UP_FREQ = 0.35F;

    @Override
    public void render(PortalBlockEntity be, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay) {
        BlockState state = be.getBlockState();
        if (!state.hasProperty(PortalBlock.AXIS) || be.getLevel() == null) return;
        Direction.Axis axis = state.getValue(PortalBlock.AXIS);

        int colorA = be.creatureItem() == null ? DEFAULT_A : DominantColors.of(BuiltInRegistries.ITEM.get(be.creatureItem()));
        int colorB = be.lootItem() == null ? DEFAULT_B : DominantColors.of(BuiltInRegistries.ITEM.get(be.lootItem()));
        float time = ((be.getLevel().getGameTime() % 72000L) + partialTick) / 20F;

        TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(TEXTURE);
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucent(TextureAtlas.LOCATION_BLOCKS));
        PoseStack.Pose pose = poseStack.last();
        BlockPos pos = be.getBlockPos();
        int along0 = axis == Direction.Axis.X ? pos.getX() : pos.getZ();

        // Corner colours: (along offset, up offset) in {0,1}x{0,1}.
        int c00 = colorAt(colorA, colorB, along0, pos.getY(), time);
        int c10 = colorAt(colorA, colorB, along0 + 1, pos.getY(), time);
        int c01 = colorAt(colorA, colorB, along0, pos.getY() + 1, time);
        int c11 = colorAt(colorA, colorB, along0 + 1, pos.getY() + 1, time);

        float u0 = sprite.getU0(), u1 = sprite.getU1(), v0 = sprite.getV0(), v1 = sprite.getV1();
        // Two faces, one on each side of the thin portal slab.
        for (int side = 0; side < 2; side++) {
            float depth = side == 0 ? NEAR : FAR;
            float normal = side == 0 ? -1 : 1;
            int[] order = side == 0 ? new int[]{0, 1, 2, 3} : new int[]{3, 2, 1, 0};
            for (int i : order) {
                int a = (i == 1 || i == 2) ? 1 : 0;  // along
                int u = (i >= 2) ? 1 : 0;            // up
                int color = a == 0 ? (u == 0 ? c00 : c01) : (u == 0 ? c10 : c11);
                float x, z;
                float nx, nz;
                if (axis == Direction.Axis.X) {
                    x = a; z = depth; nx = 0; nz = normal;
                } else {
                    x = depth; z = a; nx = normal; nz = 0;
                }
                vc.addVertex(pose, x, u, z)
                        .setColor((color >> 16) & 0xFF, (color >> 8) & 0xFF, color & 0xFF, 255)
                        .setUv(a == 0 ? u0 : u1, u == 0 ? v1 : v0)
                        .setOverlay(OverlayTexture.NO_OVERLAY)
                        .setLight(LightTexture.FULL_BRIGHT)
                        .setNormal(pose, nx, 0, nz);
            }
        }
    }

    /** Blend of the two colours at a world corner: a diagonal sine wave travelling across the portal. */
    private static int colorAt(int a, int b, int along, int up, float time) {
        float k = 0.5F + 0.5F * Mth.sin(time * SPEED - along * ALONG_FREQ - up * UP_FREQ);
        int r = (int) Mth.lerp(k, (a >> 16) & 0xFF, (b >> 16) & 0xFF);
        int g = (int) Mth.lerp(k, (a >> 8) & 0xFF, (b >> 8) & 0xFF);
        int bl = (int) Mth.lerp(k, a & 0xFF, b & 0xFF);
        return r << 16 | g << 8 | bl;
    }

    @Override
    public int getViewDistance() {
        return 128;
    }
}

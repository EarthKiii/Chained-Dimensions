package dev.chaineddimensions.client;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The dominant colour of an item's texture (see {@link ColorRegions}), cached until resources reload. */
public final class DominantColors {
    private static final int FALLBACK = 0xFFFFFF;
    private static final Map<Item, Integer> CACHE = new HashMap<>();

    public static int of(Item item) {
        if (item == Items.AIR) return FALLBACK;
        return CACHE.computeIfAbsent(item, DominantColors::compute);
    }

    public static void clear() {
        CACHE.clear();
    }

    private static int compute(Item item) {
        try {
            BakedModel model = Minecraft.getInstance().getItemRenderer().getModel(new ItemStack(item), null, null, 0);
            TextureAtlasSprite sprite = model.getParticleIcon();
            SpriteContents contents = sprite.contents();
            return dominant(contents.getOriginalImage(), contents.width(), contents.height());
        } catch (Exception ex) {
            return FALLBACK;
        }
    }

    /** Reads the sprite's first frame and hands it to {@link ColorRegions}. */
    static int dominant(NativeImage image, int width, int height) {
        int w = Math.min(width, image.getWidth()), h = Math.min(height, image.getHeight());
        int[] argb = new int[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int abgr = image.getPixelRGBA(x, y); // NativeImage stores ABGR
                argb[y * w + x] = (abgr & 0xFF00FF00) | (abgr & 0xFF) << 16 | (abgr >> 16) & 0xFF;
            }
        }
        int color = ColorRegions.dominant(argb, w, h);
        return color == ColorRegions.NONE ? FALLBACK : color;
    }

    private DominantColors() {}
}

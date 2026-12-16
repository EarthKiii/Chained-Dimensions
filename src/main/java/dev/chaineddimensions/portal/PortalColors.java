package dev.chaineddimensions.portal;

import java.util.function.ToIntFunction;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * The two colours of a portal: the dominant colours of its key's ingredients. Common code asks here; the client sets
 * {@link #itemColor} (texture analysis only exists there), so no client class is ever referenced from the block.
 */
public final class PortalColors {
    public static final int DEFAULT_A = 0x7A3CFF, DEFAULT_B = 0x3CC8FF;

    /** Item id -> RGB colour. Set by the client at setup. */
    public static volatile ToIntFunction<ResourceLocation> itemColor = id -> -1;

    /** {colour A, colour B} of the portal block entity, or the default purple/cyan pair. */
    public static int[] of(@Nullable BlockEntity be) {
        int a = DEFAULT_A, b = DEFAULT_B;
        if (be instanceof PortalBlockEntity portal) {
            if (portal.creatureItem() != null) a = orDefault(itemColor.applyAsInt(portal.creatureItem()), DEFAULT_A);
            if (portal.lootItem() != null) b = orDefault(itemColor.applyAsInt(portal.lootItem()), DEFAULT_B);
        }
        return new int[] {a, b};
    }

    /** Hue of an RGB colour, 0..1, or -1 for greys (too little saturation to have one). */
    public static float hue(int rgb) {
        float r = (rgb >> 16 & 0xFF) / 255F, g = (rgb >> 8 & 0xFF) / 255F, b = (rgb & 0xFF) / 255F;
        float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b)), d = max - min;
        if (max <= 0 || d / max < 0.15F) return -1;
        float h;
        if (max == r) h = ((g - b) / d) % 6;
        else if (max == g) h = (b - r) / d + 2;
        else h = (r - g) / d + 4;
        h /= 6;
        return h < 0 ? h + 1 : h;
    }

    public static int lerp(int a, int b, float k) {
        int r = (int) ((a >> 16 & 0xFF) + ((b >> 16 & 0xFF) - (a >> 16 & 0xFF)) * k);
        int g = (int) ((a >> 8 & 0xFF) + ((b >> 8 & 0xFF) - (a >> 8 & 0xFF)) * k);
        int bl = (int) ((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * k);
        return r << 16 | g << 8 | bl;
    }

    private static int orDefault(int color, int fallback) {
        return color < 0 ? fallback : color & 0xFFFFFF;
    }

    private PortalColors() {}
}

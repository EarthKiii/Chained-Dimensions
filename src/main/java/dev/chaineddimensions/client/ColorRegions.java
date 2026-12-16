package dev.chaineddimensions.client;

import java.util.ArrayDeque;
import java.util.Arrays;

/**
 * Finds the dominant colour of a texture as the biggest group of connected pixels of the same colour.
 * <p>
 * Neighbouring pixels (4-connected) join the same region when their hue is close to the region's average hue, so
 * the light, mid and dark shades of one colour count together. Pixels with almost no colour (greys, white,
 * near-black) have no meaningful hue: they group with each other by brightness instead, and never with coloured
 * pixels. The biggest region wins; its colour is the average of its brighter half, so dark outline shades don't
 * muddy it.
 * <p>
 * No Minecraft classes here, so it can be tested on its own.
 */
public final class ColorRegions {
    /** Max hue distance (degrees) between a pixel and its region's average hue. */
    static final float HUE_TOLERANCE = 22F;
    /** Below this saturation, or this brightness, a pixel counts as colourless. */
    static final float MIN_SATURATION = 0.18F, MIN_BRIGHTNESS = 0.12F;
    /** Max brightness difference within a colourless region. */
    static final float GREY_TOLERANCE = 0.22F;
    /** Colourless regions weigh a bit less, so a real colour wins a near tie against grey. */
    static final float GREY_WEIGHT = 0.75F;

    public static final int NONE = -1;

    /**
     * @param argb pixels row by row, 0xAARRGGBB
     * @return the dominant colour as 0xRRGGBB, or {@link #NONE} if the image has no opaque pixel
     */
    public static int dominant(int[] argb, int width, int height) {
        int n = width * height;
        float[] hue = new float[n], sat = new float[n], val = new float[n];
        boolean[] opaque = new boolean[n];
        for (int i = 0; i < n; i++) {
            int c = argb[i];
            opaque[i] = (c >>> 24) >= 128;
            if (!opaque[i]) continue;
            float r = ((c >> 16) & 0xFF) / 255F, g = ((c >> 8) & 0xFF) / 255F, b = (c & 0xFF) / 255F;
            float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b)), d = max - min;
            val[i] = max;
            sat[i] = max == 0 ? 0 : d / max;
            float h;
            if (d == 0) h = 0;
            else if (max == r) h = 60 * (((g - b) / d) % 6);
            else if (max == g) h = 60 * ((b - r) / d + 2);
            else h = 60 * ((r - g) / d + 4);
            hue[i] = h < 0 ? h + 360 : h;
        }

        int[] region = new int[n];
        Arrays.fill(region, -1);
        int bestRegion = -1;
        float bestScore = 0;
        int regions = 0;
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        int[] members = new int[n];

        int bestCount = 0;
        int[] bestMembers = new int[0];
        for (int seed = 0; seed < n; seed++) {
            if (!opaque[seed] || region[seed] >= 0) continue;
            int id = regions++;
            boolean chroma = isChromatic(sat[seed], val[seed]);
            // Running average hue as a vector (weighted by saturation), and running average brightness.
            double hx = 0, hy = 0, vSum = 0;
            int count = 0;
            region[seed] = id;
            queue.add(seed);
            while (!queue.isEmpty()) {
                int p = queue.poll();
                members[count++] = p;
                double rad = Math.toRadians(hue[p]);
                hx += Math.cos(rad) * sat[p];
                hy += Math.sin(rad) * sat[p];
                vSum += val[p];
                int px = p % width, py = p / width;
                int[] neighbours = {px > 0 ? p - 1 : -1, px < width - 1 ? p + 1 : -1, py > 0 ? p - width : -1, py < height - 1 ? p + width : -1};
                for (int q : neighbours) {
                    if (q < 0 || !opaque[q] || region[q] >= 0) continue;
                    if (isChromatic(sat[q], val[q]) != chroma) continue;
                    boolean joins = chroma
                            ? hueDistance(hue[q], (float) Math.toDegrees(Math.atan2(hy, hx))) <= HUE_TOLERANCE
                            : Math.abs(val[q] - vSum / count) <= GREY_TOLERANCE;
                    if (joins) {
                        region[q] = id;
                        queue.add(q);
                    }
                }
            }
            float score = count * (chroma ? 1F : GREY_WEIGHT);
            if (score > bestScore) {
                bestScore = score;
                bestRegion = id;
                bestCount = count;
                bestMembers = Arrays.copyOf(members, count);
            }
        }
        if (bestRegion < 0) return NONE;
        return brightHalfAverage(argb, val, bestMembers, bestCount);
    }

    private static boolean isChromatic(float saturation, float brightness) {
        return saturation >= MIN_SATURATION && brightness >= MIN_BRIGHTNESS;
    }

    private static float hueDistance(float a, float b) {
        float d = Math.abs(a - b) % 360;
        return d > 180 ? 360 - d : d;
    }

    /** Average colour of the region's pixels at or above its median brightness. */
    private static int brightHalfAverage(int[] argb, float[] val, int[] members, int count) {
        float[] v = new float[count];
        for (int i = 0; i < count; i++) v[i] = val[members[i]];
        Arrays.sort(v);
        float median = v[count / 2];
        long r = 0, g = 0, b = 0;
        int k = 0;
        for (int i = 0; i < count; i++) {
            int p = members[i];
            if (val[p] < median) continue;
            r += (argb[p] >> 16) & 0xFF;
            g += (argb[p] >> 8) & 0xFF;
            b += argb[p] & 0xFF;
            k++;
        }
        return (int) (r / k) << 16 | (int) (g / k) << 8 | (int) (b / k);
    }

    private ColorRegions() {}
}

package dev.chaineddimensions.chain;

import java.util.Random;

/** Seeded randomness derived from the world seed. */
final class Seeds {
    /**
     * A generator for one purpose of one world. The seed and purpose are run through a strong 64-bit mix first:
     * java.util.Random alone gives similar first numbers for similar seeds, which made different worlds share orders.
     */
    static Random random(long worldSeed, String purpose, long variant) {
        long h = worldSeed;
        h = mix(h ^ purpose.hashCode() * 0x9E3779B97F4A7C15L);
        h = mix(h ^ variant * 0xC2B2AE3D27D4EB4FL);
        return new Random(h);
    }

    /** SplitMix64 finaliser. */
    private static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    private Seeds() {}
}

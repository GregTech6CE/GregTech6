package gregtech.content.worldgen;

import java.util.SplittableRandom;

/** Stateless coordinate and domain seeding backed solely by JDK {@link SplittableRandom}. */
public final class WorldgenRandom {
    private WorldgenRandom() {}

    /** Stable 64-bit domain fingerprint derived from a readable tag. */
    public static long domain(String tag) {
        return named(0L, tag);
    }

    /** Derives a child seed for a readable domain or registry name from an enclosing seed. */
    public static long named(long seed, String name) {
        long value = new SplittableRandom(seed ^ name.length()).nextLong();
        for (int i = 0; i < name.length(); i++) {
            value = new SplittableRandom(value ^ name.charAt(i)).nextLong();
        }
        return value;
    }

    /** Bijective 2D coordinate seed preserving all 64 bits of {@code seed}. */
    public static long at(long seed, int x, int z) {
        long xz = ((long) x << 32) | Integer.toUnsignedLong(z);
        return new SplittableRandom(seed ^ xz).nextLong();
    }

    /** 3D coordinate seed preserving all 64 bits of {@code seed}. */
    public static long at(long seed, int x, int y, int z) {
        return step(at(seed, x, z), y);
    }

    /** Derives an independent child seed for an integer index (band, Y level, ring, etc.). */
    public static long step(long seed, int index) {
        return new SplittableRandom(seed ^ Integer.toUnsignedLong(index)).nextLong();
    }

    public static SplittableRandom of(long seed) {
        return new SplittableRandom(seed);
    }

    public static SplittableRandom of(long seed, int x, int z) {
        return new SplittableRandom(at(seed, x, z));
    }

    public static SplittableRandom of(long seed, int x, int y, int z) {
        return new SplittableRandom(at(seed, x, y, z));
    }
}

package gregtech.content.worldgen;

import java.util.SplittableRandom;

/** Stateless coordinate and domain seeding backed solely by JDK {@link SplittableRandom}. */
public final class WorldgenRandom {
    private static final long Y_TAG = named(0L, "coord.y");

    private WorldgenRandom() {}

    /** Opaque 64-bit domain fingerprint derived once via {@link #domain(String)}. */
    public record Domain(long tag) {
        public long seed(long parentSeed) {
            return parentSeed + tag;
        }

        public SplittableRandom rng(long parentSeed) {
            return new SplittableRandom(seed(parentSeed));
        }
    }

    public static Domain domain(String tag) {
        return new Domain(named(0L, tag));
    }

    public static long named(long seed, String name) {
        long value = new SplittableRandom(seed + name.length()).nextLong();
        for (int i = 0; i < name.length(); i++) {
            value = new SplittableRandom(value + name.charAt(i)).nextLong();
        }
        return value;
    }

    public static long at(long seed, int x, int z) {
        return new SplittableRandom(seed + pack(x, z)).nextLong();
    }

    /** Matches {@link #at(long, int, int, int)} from a column seed produced by {@link #at(long, int, int)}. */
    public static long atY(long columnSeed, int y) {
        return columnSeed + Y_TAG + Integer.toUnsignedLong(y);
    }

    public static long at(long seed, int x, int y, int z) {
        return atY(at(seed, x, z), y);
    }

    public static long step(long seed, int index) {
        return new SplittableRandom(seed + Integer.toUnsignedLong(index)).nextLong();
    }

    public static SplittableRandom of(long seed) {
        return new SplittableRandom(seed);
    }

    public static SplittableRandom of(long seed, int x, int z) {
        return new SplittableRandom(seed + pack(x, z));
    }

    /** Deterministic unit double in {@code [0, 1)} for lattice-noise corners via JDK {@link SplittableRandom}. */
    public static double unitDouble(long seed) {
        return new SplittableRandom(seed).nextDouble();
    }

    private static long pack(int x, int z) {
        return ((long) x << 32) | Integer.toUnsignedLong(z);
    }
}

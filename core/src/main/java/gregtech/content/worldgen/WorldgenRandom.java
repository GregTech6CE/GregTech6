package gregtech.content.worldgen;

import java.util.SplittableRandom;
import java.util.concurrent.ConcurrentHashMap;

/** Stateless coordinate and domain seeding backed solely by JDK {@link SplittableRandom}. */
public final class WorldgenRandom {
    private static final int MAX_CACHED_DOMAINS = 4096;
    private static final ConcurrentHashMap<String, Domain> DOMAINS = new ConcurrentHashMap<>();
    private static final long Y_TAG = domain("coord.y").tag();

    private WorldgenRandom() {}

    /** Opaque 64-bit domain fingerprint derived once from a readable tag via {@link #domain(String)}. */
    public record Domain(long tag) {
        /** Derives a child seed within this domain from {@code parentSeed} in O(1). */
        public long seed(long parentSeed) {
            return parentSeed + tag;
        }

        /** Derives a named child seed within this domain from {@code parentSeed}. */
        public long named(long parentSeed, String name) {
            return WorldgenRandom.named(seed(parentSeed), name);
        }

        /** Derives a 2D coordinate seed within this domain from {@code parentSeed}. */
        public long at(long parentSeed, int x, int z) {
            return WorldgenRandom.at(seed(parentSeed), x, z);
        }

        /** Derives a named 2D coordinate seed within this domain from {@code parentSeed}. */
        public long at(long parentSeed, String name, int x, int z) {
            return WorldgenRandom.at(named(parentSeed, name), x, z);
        }

        /** Opens a {@link SplittableRandom} stream within this domain from {@code parentSeed}. */
        public SplittableRandom rng(long parentSeed) {
            return WorldgenRandom.of(seed(parentSeed));
        }

        /** Opens a 2D coordinate {@link SplittableRandom} stream within this domain from {@code parentSeed}. */
        public SplittableRandom rng(long parentSeed, int x, int z) {
            return WorldgenRandom.of(seed(parentSeed), x, z);
        }
    }

    /** Stable domain fingerprint derived from a readable tag. */
    public static Domain domain(String tag) {
        Domain cached = DOMAINS.get(tag);
        if (cached != null) return cached;
        Domain created = new Domain(fingerprint(tag));
        if (DOMAINS.size() < MAX_CACHED_DOMAINS) DOMAINS.putIfAbsent(tag, created);
        return created;
    }

    private static long fingerprint(String tag) {
        long value = new SplittableRandom(tag.length()).nextLong();
        for (int i = 0; i < tag.length(); i++) {
            value = new SplittableRandom(value + tag.charAt(i)).nextLong();
        }
        return value;
    }

    /** Derives a child seed for a readable domain or registry name from an enclosing seed. */
    public static long named(long seed, String name) {
        return new SplittableRandom(domain(name).seed(seed)).nextLong();
    }

    /** Bijective 2D coordinate seed preserving all 64 bits of {@code seed}. */
    public static long at(long seed, int x, int z) {
        return new SplittableRandom(seed + pack(x, z)).nextLong();
    }

    /**
     * Derives a 3D position seed from a column seed produced by {@link #at(long, int, int)}.
     * Matches {@link #at(long, int, int, int)} bit-for-bit without re-seeding {@code (x, z)} per Y.
     */
    public static long atY(long columnSeed, int y) {
        return columnSeed + Y_TAG + Integer.toUnsignedLong(y);
    }

    /** 3D coordinate seed preserving all 64 bits of {@code seed}. */
    public static long at(long seed, int x, int y, int z) {
        return atY(at(seed, x, z), y);
    }

    /** Derives an independent child seed for an integer index (band, Y level, ring, etc.). */
    public static long step(long seed, int index) {
        return new SplittableRandom(seed + Integer.toUnsignedLong(index)).nextLong();
    }

    public static SplittableRandom of(long seed) {
        return new SplittableRandom(seed);
    }

    /** Stream for an integer index (band, Y level, etc.) derived from an already-mixed parent seed. */
    public static SplittableRandom of(long seed, int index) {
        return new SplittableRandom(seed + Integer.toUnsignedLong(index));
    }

    public static SplittableRandom of(long seed, int x, int z) {
        return new SplittableRandom(seed + pack(x, z));
    }

    /** Stream for a named 2D coordinate derived from an already-mixed parent seed. */
    public static SplittableRandom ofNamed(long seed, String name, int x, int z) {
        return domain(name).rng(seed, x, z);
    }

    public static SplittableRandom of(long seed, int x, int y, int z) {
        return new SplittableRandom(at(seed, x, y, z));
    }

    private static long pack(int x, int z) {
        return ((long) x << 32) | Integer.toUnsignedLong(z);
    }
}

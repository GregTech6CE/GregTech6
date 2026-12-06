package gregtech.content.worldgen;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import org.junit.jupiter.api.Test;

class WorldgenRandomTest {
    @Test
    void seedsAreDeterministicAndDistinguishDomainsAndCoordinates() {
        long base = 1234567890123456789L;
        var fold = WorldgenRandom.domain("strata.fold");
        var stretch = WorldgenRandom.domain("strata.stretch");
        assertEquals(WorldgenRandom.at(base, -17, 42), WorldgenRandom.at(base, -17, 42));
        assertEquals(fold, WorldgenRandom.domain("strata.fold"));
        assertNotEquals(fold, stretch);
        assertNotEquals(fold.seed(base), stretch.seed(base));
        assertNotEquals(fold.at(base, 3, -5), stretch.at(base, 3, -5));
        assertNotEquals(fold.rng(base).nextLong(), stretch.rng(base).nextLong());
        assertNotEquals(WorldgenRandom.at(base, 1, 0), WorldgenRandom.at(base, 0, 31));
        assertNotEquals(WorldgenRandom.at(base, 5, 10, -3), WorldgenRandom.at(base, 5, 11, -3));
        assertEquals(WorldgenRandom.at(base, 5, 10, -3), WorldgenRandom.atY(WorldgenRandom.at(base, 5, -3), 10));
        assertNotEquals(WorldgenRandom.at(base, 5, -3), WorldgenRandom.at(base, 5, 0, -3));
        // High-bit world seed differences must not be dropped (unlike 32-bit Objects.hash).
        assertNotEquals(WorldgenRandom.at(1L << 48, 0, 0), WorldgenRandom.at(2L << 48, 0, 0));
        assertNotEquals(WorldgenRandom.named(1L << 48, "iron"), WorldgenRandom.named(2L << 48, "iron"));
        assertNotEquals(
                WorldgenRandom.ofNamed(base, "iron", 1, 2).nextLong(),
                WorldgenRandom.ofNamed(base, "copper", 1, 2).nextLong());
    }

    @Test
    void coordinateGridProducesDistinctStreams() {
        var seen = new HashSet<Long>();
        var draws = new HashSet<Long>();
        long seed = WorldgenRandom.named(42L, "test.grid");
        for (int x = -8; x < 8; x++) {
            for (int z = -8; z < 8; z++) {
                assertTrue(seen.add(WorldgenRandom.at(seed, x, z)));
                assertTrue(draws.add(WorldgenRandom.of(seed, x, z).nextLong()));
            }
        }
        var yDraws = new HashSet<Long>();
        long col = WorldgenRandom.at(seed, 3, -7);
        for (int y = -64; y < 128; y++) {
            assertTrue(yDraws.add(WorldgenRandom.of(WorldgenRandom.atY(col, y)).nextLong()));
        }
    }
}

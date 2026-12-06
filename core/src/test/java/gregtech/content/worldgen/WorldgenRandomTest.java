package gregtech.content.worldgen;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import org.junit.jupiter.api.Test;

class WorldgenRandomTest {
    @Test
    void seedsAreDeterministicAndDistinguishDomainsAndCoordinates() {
        long base = 1234567890123456789L;
        assertEquals(WorldgenRandom.at(base, -17, 42), WorldgenRandom.at(base, -17, 42));
        assertNotEquals(WorldgenRandom.domain("strata.fold"), WorldgenRandom.domain("strata.stretch"));
        assertNotEquals(WorldgenRandom.at(base, 1, 0), WorldgenRandom.at(base, 0, 31));
        assertNotEquals(WorldgenRandom.at(base, 5, 10, -3), WorldgenRandom.at(base, 5, 11, -3));
        // High-bit world seed differences must not be dropped (unlike 32-bit Objects.hash).
        assertNotEquals(WorldgenRandom.at(1L << 48, 0, 0), WorldgenRandom.at(2L << 48, 0, 0));
    }

    @Test
    void coordinateGridProducesDistinctStreams() {
        var seen = new HashSet<Long>();
        long seed = WorldgenRandom.named(42L, "test.grid");
        for (int x = -8; x < 8; x++) {
            for (int z = -8; z < 8; z++) {
                assertTrue(seen.add(WorldgenRandom.at(seed, x, z)));
            }
        }
    }
}

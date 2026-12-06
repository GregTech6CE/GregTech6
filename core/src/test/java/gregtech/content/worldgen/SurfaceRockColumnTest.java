package gregtech.content.worldgen;

import static org.junit.jupiter.api.Assertions.*;

import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Test;

/** Verifies {@link SurfaceRockColumn} cross-layer reset, trace-depth cap and indicator rolls. */
class SurfaceRockColumnTest {
    private static final UnaryOperator<String> TARGET = name -> "crushed-" + name;
    private static final SurfaceIndicatorSettings ALWAYS_ROLL =
            new SurfaceIndicatorSettings(1, 16, true, 1, 3, 25, 10, 100, 75);

    @Test
    void switchingStoneLayersClearsTrackedCompanionOre() {
        var column = new SurfaceRockColumn();
        assertEquals(SurfaceRockColumn.INITIAL_ROCK, column.lastRock());
        assertFalse(column.canPlaceRocks());

        column.replaced("Basalt");
        column.ore("Chromite", true, 20);
        assertEquals("Chromite", column.lastOre());

        // Same rock keeps the tracked ore; a different rock layer clears it so deep ores cannot leak.
        column.replaced("Basalt");
        assertEquals("Chromite", column.lastOre());
        column.replaced("GraniteRed");
        assertNull(column.lastOre());
        assertEquals("GraniteRed", column.lastRock());
        assertTrue(column.canPlaceRocks());
    }

    @Test
    void oreTraceDepthCapsIndicatorProjectionToSurface() {
        var column = new SurfaceRockColumn();
        column.replaced("GraniteRed");
        column.ore("Pitchblende", true, 10);

        int indicatorsWithin = 0;
        int indicatorsBeyond = 0;
        for (int i = 0; i < 64; i++) {
            var near = column.trySample(26, WorldgenRandom.step(7L, i), ALWAYS_ROLL, TARGET);
            var far = column.trySample(27, WorldgenRandom.step(7L, i), ALWAYS_ROLL, TARGET);
            assertNotNull(near);
            assertNotNull(far);
            if (near.indicator()) {
                assertEquals("crushed-Pitchblende", near.material());
                indicatorsWithin++;
            } else {
                assertEquals("GraniteRed", near.material());
            }
            if (far.indicator()) indicatorsBeyond++;
            assertEquals("GraniteRed", far.material());
        }
        assertTrue(indicatorsWithin > 10 && indicatorsWithin < 54, "expected ~50% indicator split");
        assertEquals(0, indicatorsBeyond, "ore deeper than stratumMaxOreTraceDepth must not emit indicator");
    }

    @Test
    void zeroDivisorDisablesRollingAndNonIndicatorOreStaysIgnored() {
        var disabled = new SurfaceIndicatorSettings(0, 16, true, 1, 3, 25, 10, 100, 75);
        var column = new SurfaceRockColumn();
        column.replaced("Basalt");
        column.ore("Diamond", false, 40);
        assertNull(column.lastOre());
        assertNull(column.trySample(41, 123L, disabled, TARGET));

        var pebble = column.trySample(41, 123L, ALWAYS_ROLL, TARGET);
        assertEquals(new SurfaceRockColumn.Pebble("Basalt", false), pebble);
    }

    @Test
    void disablingOrdinaryPebblesStillKeepsStratumIndicators() {
        var rock = new SurfaceRockColumn.Pebble("Granite", false);
        var indicator = new SurfaceRockColumn.Pebble("Chromite", true);
        assertTrue(rock.shouldPlace(true));
        assertFalse(rock.shouldPlace(false));
        assertTrue(indicator.shouldPlace(true));
        assertTrue(indicator.shouldPlace(false));
    }
}

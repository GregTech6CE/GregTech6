package gregtech.content.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import gregtech.api.material.GTMaterial;
import org.junit.jupiter.api.Test;

/** Per-function unit tests for {@link WorldgenHeights}, {@link GTOreVeins.SmallOre} heights, and coltan math. */
class WorldgenHeightsTest {
    @Test
    void legacyHeightRemapsOverworldAndPreservesOtherDimensions() {
        assertEquals(-48, WorldgenHeights.legacyHeight("minecraft:overworld", 0));
        assertEquals(40, WorldgenHeights.legacyHeight("minecraft:overworld", 40));
        assertEquals(64, WorldgenHeights.legacyHeight("minecraft:overworld", 64));
        assertEquals(0, WorldgenHeights.legacyHeight("minecraft:the_nether", 0));
    }

    @Test
    void overworldHeightProjectsZeroToExplicitFloor() {
        assertEquals(-64, WorldgenHeights.overworldHeight(0, WorldgenHeights.STRATUM_ORE_FLOOR));
        assertEquals(-48, WorldgenHeights.overworldHeight(0, WorldgenHeights.LEGACY_ORE_FLOOR));
        assertEquals(40, WorldgenHeights.overworldHeight(40, WorldgenHeights.STRATUM_ORE_FLOOR));
    }

    @Test
    void stratumOreRangeUsesStratumFloorForBothBounds() {
        var ore = new GTStoneLayersGen.OreDef("Alunite", true, 16, 0, 40);
        assertEquals(new GTOreVeins.HeightRange(-64, 40), WorldgenHeights.stratumOreRange(ore));
    }

    @Test
    void smallOreHeightsEndBeforeLegacyUpperBound() {
        GTMaterial material = mock(GTMaterial.class);
        var ore = new GTOreVeins.SmallOre("sample", 40, 41, 2, material, GTOreVeins.Distribution.LEGACY);
        assertEquals(new GTOreVeins.HeightRange(40, 40), ore.heights("minecraft:the_nether", 0, 127));
        assertTrue(ore.heights("minecraft:the_nether", 41, 127).isEmpty());
    }

    @Test
    void legacyDistributionSamplesWithinInclusiveBounds() {
        assertEquals(40, GTOreVeins.Distribution.LEGACY.sample(40, 40, bound -> bound - 1));
        assertEquals(40, GTOreVeins.Distribution.LEGACY.sample(40, 50, bound -> 0));
        assertEquals(50, GTOreVeins.Distribution.LEGACY.sample(40, 50, bound -> bound - 1));
    }

    @Test
    void coltanCenterDistanceSquaredAvoidsIntOverflow() {
        var center = new SpecialOreDeposits.ColtanCenter(0, 0);
        assertEquals(1_800_000_000_000_000L, center.distanceSquaredTo(-30_000_000, 30_000_000));
    }

    @Test
    void coltanCenterIsDeterministicForSameSeed() {
        assertEquals(SpecialOreDeposits.coltanCenter(42L), SpecialOreDeposits.coltanCenter(42L));
    }
}

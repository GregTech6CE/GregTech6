package gregtech.content.worldgen;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import gregtech.GregTechConfig;
import gregtech.content.material.MaterialCatalogSupport;
import gregtech.content.material.Materials;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Verifies default worldgen config binding and {@link GTRockPlacement} vertical proximity bounds. */
class WorldgenIndicatorConfigTest {
    @BeforeAll
    static void initMaterials() {
        MaterialCatalogSupport.ensureInitialized();
    }

    @Test
    void configExposesGt6AlignedIndicatorAndVeinDefaultsBeforeFileLoad() {
        assertEquals(SurfaceIndicatorSettings.DEFAULTS, GregTechConfig.surfaceIndicators());
        assertEquals(OreVeinSettings.DEFAULTS, GregTechConfig.oreVeins());
    }

    @Test
    void veinMarkerRejectsTerrainBelowVeinWindowUsingOceanFloorMinusOne() {
        var level = mock(WorldGenLevel.class);
        var chunk = mock(ChunkAccess.class);
        when(level.getMinBuildHeight()).thenReturn(-64);
        // OCEAN_FLOOR returns the first fluid/air block above ground: 50 -> solid floor y = 49.
        // With vein [60, 80] and maxDepthBelow = 10, minY = 50 > maxY = 49 -> immediate false.
        when(chunk.getHeight(Heightmap.Types.OCEAN_FLOOR, 3, 7)).thenReturn(50);

        boolean placed = GTRockPlacement.placeVeinMarker(
                level, chunk, 19, 23, Materials.Iron, 60, 80, SurfaceIndicatorSettings.DEFAULTS);
        assertFalse(placed);
        verify(chunk, never()).getBlockState(any());
    }
}

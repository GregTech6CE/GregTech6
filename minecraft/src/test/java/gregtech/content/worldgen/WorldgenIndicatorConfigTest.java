package gregtech.content.worldgen;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import gregtech.GregTechConfig;
import gregtech.api.material.GTMaterial;
import gregtech.content.worldgen.GTRockPlacement.GroundKind;
import gregtech.content.worldgen.GTRockPlacement.MarkerColumn;
import gregtech.content.worldgen.GTRockPlacement.SpaceKind;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import org.junit.jupiter.api.Test;

/** Per-function unit tests for worldgen config defaults and {@link GTRockPlacement#placeVeinMarker}. */
class WorldgenIndicatorConfigTest {
    @Test
    void surfaceIndicatorsDefaultMatchesGt6Policy() {
        assertEquals(SurfaceIndicatorSettings.DEFAULTS, GregTechConfig.surfaceIndicators());
    }

    @Test
    void oreVeinsDefaultMatchesGt6Policy() {
        assertEquals(OreVeinSettings.DEFAULTS, GregTechConfig.oreVeins());
    }

    @Test
    void placeVeinMarkerRejectsTerrainBelowVeinWindow() {
        var level = mock(WorldGenLevel.class);
        var chunk = mock(ChunkAccess.class);
        var material = mock(GTMaterial.class);
        when(material.resolve()).thenReturn(material);
        when(material.getName()).thenReturn("Iron");
        when(level.getMinBuildHeight()).thenReturn(-64);
        // ChunkAccess#getHeight(OCEAN_FLOOR) returns the top solid block Y itself.
        when(chunk.getHeight(Heightmap.Types.OCEAN_FLOOR, 3, 7)).thenReturn(49);

        boolean placed = GTRockPlacement.placeVeinMarker(
                level, chunk, 19, 23, material, 60, 80, SurfaceIndicatorSettings.DEFAULTS);
        assertFalse(placed);
        verify(chunk, never()).getBlockState(any());
    }

    @Test
    void placeVeinMarkerPlacesDryMarkerOnOpenAirGrass() {
        var level = mock(WorldGenLevel.class);
        var chunk = mock(ChunkAccess.class);
        when(level.getMinBuildHeight()).thenReturn(-64);
        when(chunk.getHeight(Heightmap.Types.OCEAN_FLOOR, 3, 7)).thenReturn(63);

        var column = mock(MarkerColumn.class);
        when(column.groundAt(63)).thenReturn(GroundKind.STURDY_NATURAL);
        when(column.spaceAbove(63)).thenReturn(SpaceKind.REPLACEABLE);
        when(column.place(64, false)).thenReturn(true);

        assertTrue(GTRockPlacement.placeVeinMarker(
                level, chunk, 19, 23, 40, 55, SurfaceIndicatorSettings.DEFAULTS, column));
        verify(column).place(64, false);
        verify(column, never()).groundAt(62);
    }

    @Test
    void placeVeinMarkerPlacesWaterloggedMarkerOnSeaFloor() {
        var level = mock(WorldGenLevel.class);
        var chunk = mock(ChunkAccess.class);
        when(level.getMinBuildHeight()).thenReturn(-64);
        when(chunk.getHeight(Heightmap.Types.OCEAN_FLOOR, 5, 9)).thenReturn(48);

        var column = mock(MarkerColumn.class);
        when(column.groundAt(48)).thenReturn(GroundKind.STURDY_NATURAL);
        when(column.spaceAbove(48)).thenReturn(SpaceKind.WATER);
        when(column.place(49, true)).thenReturn(true);

        assertTrue(GTRockPlacement.placeVeinMarker(
                level, chunk, 21, 25, 30, 45, SurfaceIndicatorSettings.DEFAULTS, column));
        verify(column).place(49, true);
    }

    @Test
    void placeVeinMarkerStopsImmediatelyWhenTopSurfaceIsBlocked() {
        var level = mock(WorldGenLevel.class);
        var chunk = mock(ChunkAccess.class);
        when(level.getMinBuildHeight()).thenReturn(-64);
        when(chunk.getHeight(Heightmap.Types.OCEAN_FLOOR, 3, 7)).thenReturn(63);

        var column = mock(MarkerColumn.class);
        when(column.groundAt(63)).thenReturn(GroundKind.STURDY_NATURAL);
        when(column.spaceAbove(63)).thenReturn(SpaceKind.BLOCKED);

        assertFalse(GTRockPlacement.placeVeinMarker(
                level, chunk, 19, 23, 40, 55, SurfaceIndicatorSettings.DEFAULTS, column));
        verify(column, never()).groundAt(62);
        verify(column, never()).place(anyInt(), anyBoolean());
    }
}

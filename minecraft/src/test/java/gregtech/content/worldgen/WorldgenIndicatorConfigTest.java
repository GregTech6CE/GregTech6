package gregtech.content.worldgen;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import gregtech.GregTechConfig;
import gregtech.api.material.GTMaterial;
import gregtech.content.block.DenseOreBlock;
import gregtech.content.block.RockOreBlock;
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
        assertTrue(GregTechConfig.Rule.INDICATORS_ENABLED.enabled());
        var active = WorldgenDatapackConfig.current().indicators();
        assertTrue(active.surfaceEnabled());
        assertTrue(active.layerEnabled());
        assertTrue(active.veinEnabled());
        assertTrue(active.bedrockEnabled());
        assertTrue(active.fluidSpringEnabled());
    }

    @Test
    void oreVeinsDefaultMatchesGt6Policy() {
        assertEquals(OreVeinSettings.DEFAULTS, GregTechConfig.oreVeins());
    }

    @Test
    void intrusiveOreRejectsForeignHostStrataAndAcceptsBaseOrMatchingHost() {
        var andesite = gregtech.content.block.OreHostStone.ANDESITE;
        var basalt = gregtech.content.block.OreHostStone.BASALT;
        assertTrue(
                GTOreBlockResolver.canHostIntrusiveOre(true, gregtech.content.block.OreHostStone.DEEPSLATE, andesite));
        assertTrue(GTOreBlockResolver.canHostIntrusiveOre(false, andesite, andesite));
        assertFalse(GTOreBlockResolver.canHostIntrusiveOre(false, basalt, andesite));
        assertFalse(GTOreBlockResolver.canHostIntrusiveOre(false, null, andesite));
    }

    @Test
    void placeVeinMarkerRejectsTerrainBelowPositiveMaxDepthBelow() {
        var level = mock(WorldGenLevel.class);
        var chunk = mock(ChunkAccess.class);
        var material = mock(GTMaterial.class);
        when(material.resolve()).thenReturn(material);
        when(material.getName()).thenReturn("Iron");
        when(level.getMinBuildHeight()).thenReturn(-64);
        // ChunkAccess#getHeight(OCEAN_FLOOR) returns the top solid block Y itself.
        when(chunk.getHeight(eq(Heightmap.Types.OCEAN_FLOOR), anyInt(), anyInt()))
                .thenReturn(49);

        var capped = new SurfaceIndicatorSettings(
                true, true, 100, true, 100, 25, true, 100, 0, 10, true, 100, 75, true, 100);
        boolean placed = GTRockPlacement.placeVeinMarker(level, chunk, 19, 23, material, 60, 80, capped);
        assertFalse(placed);
        verify(chunk, never()).getBlockState(any());
    }

    @Test
    void placeVeinMarkerScansUpwardAndPlacesDryMarkerOnOpenAirGrass() {
        var level = mock(WorldGenLevel.class);
        var chunk = mock(ChunkAccess.class);
        when(level.getMinBuildHeight()).thenReturn(-64);
        when(chunk.getHeight(Heightmap.Types.OCEAN_FLOOR, 3, 7)).thenReturn(63);

        var column = mock(MarkerColumn.class);
        when(column.groundAt(anyInt())).thenReturn(GroundKind.STURDY_NATURAL);
        when(column.spaceAbove(anyInt())).thenReturn(SpaceKind.BLOCKED);
        when(column.spaceAbove(63)).thenReturn(SpaceKind.REPLACEABLE);
        when(column.place(64, false)).thenReturn(true);

        assertTrue(GTRockPlacement.placeVeinMarker(
                level, chunk, 19, 23, 40, 55, SurfaceIndicatorSettings.DEFAULTS, column));
        verify(column).place(64, false);
        verify(column, never()).groundAt(39);
    }

    @Test
    void placeVeinMarkerPrefersCaveFloorAboveDeepVeinBeforeReachingSurface() {
        var level = mock(WorldGenLevel.class);
        var chunk = mock(ChunkAccess.class);
        when(level.getMinBuildHeight()).thenReturn(-64);
        when(chunk.getHeight(Heightmap.Types.OCEAN_FLOOR, 3, 7)).thenReturn(68);

        var column = mock(MarkerColumn.class);
        when(column.groundAt(anyInt())).thenReturn(GroundKind.STURDY_NATURAL);
        when(column.spaceAbove(anyInt())).thenReturn(SpaceKind.BLOCKED);
        when(column.spaceAbove(-10)).thenReturn(SpaceKind.REPLACEABLE);
        when(column.spaceAbove(68)).thenReturn(SpaceKind.REPLACEABLE);
        when(column.place(-9, false)).thenReturn(true);

        assertTrue(GTRockPlacement.placeVeinMarker(
                level, chunk, 19, 23, -45, -30, SurfaceIndicatorSettings.DEFAULTS, column));
        verify(column).place(-9, false);
        verify(column, never()).groundAt(68);
    }

    @Test
    void placeVeinMarkerReachesSurfaceFromDeepVeinWhenNoCaveIntercepts() {
        var level = mock(WorldGenLevel.class);
        var chunk = mock(ChunkAccess.class);
        when(level.getMinBuildHeight()).thenReturn(-64);
        when(chunk.getHeight(Heightmap.Types.OCEAN_FLOOR, 3, 7)).thenReturn(68);

        var column = mock(MarkerColumn.class);
        when(column.groundAt(anyInt())).thenReturn(GroundKind.STURDY_NATURAL);
        when(column.spaceAbove(anyInt())).thenReturn(SpaceKind.BLOCKED);
        when(column.spaceAbove(68)).thenReturn(SpaceKind.REPLACEABLE);
        when(column.place(69, false)).thenReturn(true);

        assertTrue(GTRockPlacement.placeVeinMarker(
                level, chunk, 19, 23, -45, -30, SurfaceIndicatorSettings.DEFAULTS, column));
        verify(column).place(69, false);
    }

    @Test
    void placeVeinMarkerPlacesWaterloggedMarkerOnSeaFloor() {
        var level = mock(WorldGenLevel.class);
        var chunk = mock(ChunkAccess.class);
        when(level.getMinBuildHeight()).thenReturn(-64);
        when(chunk.getHeight(Heightmap.Types.OCEAN_FLOOR, 5, 9)).thenReturn(48);

        var column = mock(MarkerColumn.class);
        when(column.groundAt(anyInt())).thenReturn(GroundKind.STURDY_NATURAL);
        when(column.spaceAbove(anyInt())).thenReturn(SpaceKind.BLOCKED);
        when(column.spaceAbove(48)).thenReturn(SpaceKind.WATER);
        when(column.place(49, true)).thenReturn(true);

        assertTrue(GTRockPlacement.placeVeinMarker(
                level, chunk, 21, 25, 30, 45, SurfaceIndicatorSettings.DEFAULTS, column));
        verify(column).place(49, true);
    }

    @Test
    void placeVeinMarkerStopsWhenTopSurfaceIsBlocked() {
        var level = mock(WorldGenLevel.class);
        var chunk = mock(ChunkAccess.class);
        when(level.getMinBuildHeight()).thenReturn(-64);
        when(chunk.getHeight(Heightmap.Types.OCEAN_FLOOR, 3, 7)).thenReturn(63);

        var column = mock(MarkerColumn.class);
        when(column.groundAt(anyInt())).thenReturn(GroundKind.STURDY_NATURAL);
        when(column.spaceAbove(anyInt())).thenReturn(SpaceKind.BLOCKED);

        assertFalse(GTRockPlacement.placeVeinMarker(
                level, chunk, 19, 23, 40, 55, SurfaceIndicatorSettings.DEFAULTS, column));
        verify(column, never()).place(anyInt(), anyBoolean());
    }

    @Test
    void placeMarkerRespectsPositiveUpperSearchLimitForLayerPebbles() {
        var level = mock(WorldGenLevel.class);
        var chunk = mock(ChunkAccess.class);
        when(level.getMinBuildHeight()).thenReturn(-64);
        when(chunk.getHeight(Heightmap.Types.OCEAN_FLOOR, 3, 7)).thenReturn(68);

        var column = mock(MarkerColumn.class);
        when(column.groundAt(anyInt())).thenReturn(GroundKind.STURDY_NATURAL);
        when(column.spaceAbove(anyInt())).thenReturn(SpaceKind.BLOCKED);
        when(column.spaceAbove(68)).thenReturn(SpaceKind.REPLACEABLE);

        // Deep rock pocket [-45..-30] with layerMaxHeightAbove=25 stops scanning at -5 and does not reach Y=68.
        assertFalse(GTRockPlacement.placeMarker(level, chunk, 19, 23, -45, -30, 25, 10, column));
        verify(column, never()).groundAt(-4);
        verify(column, never()).place(anyInt(), anyBoolean());
    }

    @Test
    void smallVeinMarkerCapsAt25OnLowlandsAndLiftsCapOnWoodedOrHighlandColumns() {
        var level = mock(WorldGenLevel.class);
        var chunk = mock(ChunkAccess.class);
        when(level.getMinBuildHeight()).thenReturn(-64);
        when(chunk.getHeight(Heightmap.Types.OCEAN_FLOOR, 3, 7)).thenReturn(68);

        // On open lowlands (uncappedSmall=false), a mid-depth SMALL vein [10..30] stops at Y=55 (30 + 25) and does not
        // reach Y=68.
        var lowlandSmall = mock(MarkerColumn.class);
        when(lowlandSmall.groundAt(anyInt())).thenReturn(GroundKind.STURDY_NATURAL);
        when(lowlandSmall.spaceAbove(anyInt())).thenReturn(SpaceKind.BLOCKED);
        when(lowlandSmall.spaceAbove(68)).thenReturn(SpaceKind.REPLACEABLE);

        assertFalse(GTRockPlacement.placeVeinMarker(
                level,
                chunk,
                19,
                23,
                10,
                30,
                OreVeinLayout.Scale.SMALL,
                false,
                SurfaceIndicatorSettings.DEFAULTS,
                lowlandSmall));
        verify(lowlandSmall, never()).groundAt(56);
        verify(lowlandSmall, never()).place(anyInt(), anyBoolean());

        // On wooded or high-elevation Overworld columns (uncappedSmall=true), a deep SMALL vein [-45..-30] reaches
        // Y=105 without a 25-block cap.
        when(chunk.getHeight(Heightmap.Types.OCEAN_FLOOR, 4, 7)).thenReturn(105);
        var highlandSmall = mock(MarkerColumn.class);
        when(highlandSmall.groundAt(anyInt())).thenReturn(GroundKind.STURDY_NATURAL);
        when(highlandSmall.spaceAbove(anyInt())).thenReturn(SpaceKind.BLOCKED);
        when(highlandSmall.spaceAbove(105)).thenReturn(SpaceKind.REPLACEABLE);
        when(highlandSmall.place(106, false)).thenReturn(true);

        assertTrue(GTRockPlacement.placeVeinMarker(
                level,
                chunk,
                20,
                23,
                -45,
                -30,
                OreVeinLayout.Scale.SMALL,
                true,
                SurfaceIndicatorSettings.DEFAULTS,
                highlandSmall));
        verify(highlandSmall).place(106, false);

        var mediumColumn = mock(MarkerColumn.class);
        when(mediumColumn.groundAt(anyInt())).thenReturn(GroundKind.STURDY_NATURAL);
        when(mediumColumn.spaceAbove(anyInt())).thenReturn(SpaceKind.BLOCKED);
        when(mediumColumn.spaceAbove(68)).thenReturn(SpaceKind.REPLACEABLE);
        when(mediumColumn.place(69, false)).thenReturn(true);

        assertTrue(GTRockPlacement.placeVeinMarker(
                level,
                chunk,
                19,
                23,
                -45,
                -30,
                OreVeinLayout.Scale.MEDIUM,
                SurfaceIndicatorSettings.DEFAULTS,
                mediumColumn));
        verify(mediumColumn).place(69, false);
    }

    @Test
    void placeVeinMarkerFallsBackDownwardToCavernFloorWhenUpwardBlocked() {
        var level = mock(WorldGenLevel.class);
        var chunk = mock(ChunkAccess.class);
        when(level.getMinBuildHeight()).thenReturn(0);
        // Nether ceiling vein [85..105] under solid roof up to Y=127 bedrock, open cavern floor at Y=38.
        when(chunk.getHeight(Heightmap.Types.OCEAN_FLOOR, 3, 7)).thenReturn(127);

        var column = mock(MarkerColumn.class);
        when(column.groundAt(anyInt())).thenAnswer(inv -> {
            int y = inv.getArgument(0);
            if (y == 127) return GroundKind.STURDY_OTHER;
            if (y >= 39 && y <= 74) return GroundKind.REPLACEABLE;
            return GroundKind.STURDY_NATURAL;
        });
        when(column.spaceAbove(anyInt())).thenAnswer(inv -> {
            int y = inv.getArgument(0);
            return y == 38 ? SpaceKind.REPLACEABLE : SpaceKind.BLOCKED;
        });
        when(column.place(39, false)).thenReturn(true);

        assertTrue(GTRockPlacement.placeVeinMarker(
                level, chunk, 19, 23, 85, 105, SurfaceIndicatorSettings.DEFAULTS, column));
        verify(column).place(39, false);
    }

    @Test
    void placeMarkerWithFallbackUsesChunkLocal3x3AndPrefersUpwardOverDownward() {
        var level = mock(WorldGenLevel.class);
        var chunk = mock(ChunkAccess.class);
        when(level.getMinBuildHeight()).thenReturn(-64);
        when(chunk.getHeight(eq(Heightmap.Types.OCEAN_FLOOR), anyInt(), anyInt()))
                .thenReturn(68);

        // Center (16, 16) sits on the chunk corner: upward is blocked at (16, 16) while a cave floor exists below at
        // Y=20;
        // cardinal neighbor (17, 16) has open surface at Y=68. Upward 3x3 must win over downward at (16, 16),
        // and out-of-chunk coordinates (x=15 or z=15) must never be queried.
        var placedAt = new java.util.ArrayList<String>();
        var queried = new java.util.HashSet<String>();
        boolean ok = GTRockPlacement.placeMarkerWithFallback(level, chunk, 16, 16, 40, 55, 0, 0, (cx, cz) -> {
            assertTrue(cx >= 16 && cx <= 31 && cz >= 16 && cz <= 31, () -> "Cross-chunk access at " + cx + "," + cz);
            queried.add(cx + "," + cz);
            return new MarkerColumn() {
                @Override
                public GroundKind groundAt(int y) {
                    return GroundKind.STURDY_NATURAL;
                }

                @Override
                public SpaceKind spaceAbove(int y) {
                    if (cx == 17 && cz == 16 && y == 68) return SpaceKind.REPLACEABLE;
                    if (cx == 16 && cz == 16 && y == 20) return SpaceKind.REPLACEABLE;
                    return SpaceKind.BLOCKED;
                }

                @Override
                public boolean place(int y, boolean waterlogged) {
                    placedAt.add(cx + "," + y + "," + cz);
                    return true;
                }
            };
        });
        assertTrue(ok);
        assertEquals(java.util.List.of("17,69,16"), placedAt);
        assertFalse(queried.contains("15,16"));
        assertFalse(queried.contains("16,15"));

        // When upward fails everywhere in 3x3, downward fallback triggers on (16, 16) first.
        placedAt.clear();
        boolean fellBackDown = GTRockPlacement.placeMarkerWithFallback(level, chunk, 16, 16, 40, 55, 0, 0, (cx, cz) -> {
            assertTrue(cx >= 16 && cx <= 31 && cz >= 16 && cz <= 31);
            return new MarkerColumn() {
                @Override
                public GroundKind groundAt(int y) {
                    return GroundKind.STURDY_NATURAL;
                }

                @Override
                public SpaceKind spaceAbove(int y) {
                    return cx == 16 && cz == 16 && y == 20 ? SpaceKind.REPLACEABLE : SpaceKind.BLOCKED;
                }

                @Override
                public boolean place(int y, boolean waterlogged) {
                    placedAt.add(cx + "," + y + "," + cz);
                    return true;
                }
            };
        });
        assertTrue(fellBackDown);
        assertEquals(java.util.List.of("16,21,16"), placedAt);
    }

    @Test
    void denseOreBlockOutcropCountsAsNaturalGroundForIndicators() {
        assertTrue(DenseOreBlock.class.isAssignableFrom(RockOreBlock.class));
        assertTrue(GTRockPlacement.isNaturalOreBlock(mock(DenseOreBlock.class)));
        assertFalse(GTRockPlacement.isNaturalOreBlock(new Object()));
    }
}

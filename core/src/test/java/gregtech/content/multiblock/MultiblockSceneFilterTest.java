package gregtech.content.multiblock;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.content.multiblock.MultiblockSceneFilter.Cell;
import gregtech.content.multiblock.MultiblockSceneFilter.LayerMode;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

final class MultiblockSceneFilterTest {
    @Test
    void layerModesFilterSingleAndCumulative() {
        List<Cell> cells = List.of(
                new Cell(-1, "gt6ce:base"),
                new Cell(-1, "gt6ce:base"),
                new Cell(0, "gt6ce:controller"),
                new Cell(0, "gt6ce:wall"),
                new Cell(2, "gt6ce:cap"));
        MultiblockSceneFilter filter = MultiblockSceneFilter.of(cells);

        assertArrayEquals(new boolean[] {true, true, true, true, true}, filter.visibility(LayerMode.CUMULATIVE, 2));
        assertArrayEquals(new boolean[] {false, false, false, false, true}, filter.visibility(LayerMode.SINGLE, 2));
        assertArrayEquals(new boolean[] {false, false, true, true, false}, filter.visibility(LayerMode.SINGLE, 0));
        assertArrayEquals(new boolean[] {false, false, false, false, false}, filter.visibility(LayerMode.SINGLE, 1));
        assertArrayEquals(new boolean[] {true, true, true, true, false}, filter.visibility(LayerMode.CUMULATIVE, 0));
        assertArrayEquals(new boolean[] {true, true, false, false, false}, filter.visibility(LayerMode.CUMULATIVE, -1));
        assertEquals(0, MultiblockSceneFilter.of(List.of()).visibility(LayerMode.CUMULATIVE, 0).length);
    }

    @Test
    void allMaterialsStaysFullAndSortedWhileVisibleFollowsSlice() {
        List<Cell> cells = List.of(
                new Cell(-1, "gt6ce:wall"),
                new Cell(-1, "gt6ce:wall"),
                new Cell(0, "gt6ce:wall"),
                new Cell(0, "gt6ce:coil"),
                new Cell(0, "gt6ce:coil"),
                new Cell(1, "gt6ce:controller"),
                new Cell(1, "gt6ce:anchor"));
        MultiblockSceneFilter filter = MultiblockSceneFilter.of(cells);

        boolean[] topOnly = filter.visibility(LayerMode.SINGLE, 1);
        assertEquals(Map.of("gt6ce:anchor", 1, "gt6ce:controller", 1), filter.visibleMaterials(topOnly));
        assertEquals(
                List.of("gt6ce:anchor", "gt6ce:controller"),
                List.copyOf(filter.visibleMaterials(topOnly).keySet()));

        boolean[] upToZero = filter.visibility(LayerMode.CUMULATIVE, 0);
        assertEquals(Map.of("gt6ce:wall", 3, "gt6ce:coil", 2), filter.visibleMaterials(upToZero));

        Map<String, Integer> total = filter.allMaterials();
        assertEquals(Map.of("gt6ce:wall", 3, "gt6ce:coil", 2, "gt6ce:anchor", 1, "gt6ce:controller", 1), total);
        assertEquals(
                List.of("gt6ce:wall", "gt6ce:coil", "gt6ce:anchor", "gt6ce:controller"), List.copyOf(total.keySet()));
    }

    @Test
    void skipsNullAndBlankMaterialKeysForNonBuildablePredicates() {
        List<Cell> cells = List.of(
                new Cell(-1, null),
                new Cell(-1, ""),
                new Cell(0, "gt6ce:controller"),
                new Cell(0, null),
                new Cell(1, "gt6ce:casing"));
        MultiblockSceneFilter filter = MultiblockSceneFilter.of(cells);

        assertEquals(Map.of("gt6ce:casing", 1, "gt6ce:controller", 1), filter.allMaterials());

        boolean[] bottomOnly = filter.visibility(LayerMode.SINGLE, -1);
        assertArrayEquals(new boolean[] {true, true, false, false, false}, bottomOnly);
        assertTrue(filter.visibleMaterials(bottomOnly).isEmpty());

        boolean[] middleOnly = filter.visibility(LayerMode.SINGLE, 0);
        assertEquals(Map.of("gt6ce:controller", 1), filter.visibleMaterials(middleOnly));
    }
}

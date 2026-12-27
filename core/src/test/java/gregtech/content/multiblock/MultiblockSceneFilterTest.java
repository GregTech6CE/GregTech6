package gregtech.content.multiblock;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.content.multiblock.MultiblockSceneFilter.Cell;
import gregtech.content.multiblock.MultiblockSceneFilter.LayerMode;
import gregtech.content.multiblock.MultiblockSceneFilter.MaterialSummary;
import gregtech.content.multiblock.MultiblockSceneFilter.OptionalGroup;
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

        MaterialSummary topOnly = filter.visibleMaterialSummary(filter.visibility(LayerMode.SINGLE, 1));
        assertEquals(Map.of("gt6ce:anchor", 1, "gt6ce:controller", 1), topOnly.fixedMaterials());
        assertEquals(
                List.of("gt6ce:anchor", "gt6ce:controller"),
                List.copyOf(topOnly.fixedMaterials().keySet()));
        assertTrue(topOnly.optionalGroups().isEmpty());

        MaterialSummary upToZero = filter.visibleMaterialSummary(filter.visibility(LayerMode.CUMULATIVE, 0));
        assertEquals(Map.of("gt6ce:wall", 3, "gt6ce:coil", 2), upToZero.fixedMaterials());

        MaterialSummary total = filter.allMaterialSummary();
        assertEquals(
                Map.of("gt6ce:wall", 3, "gt6ce:coil", 2, "gt6ce:anchor", 1, "gt6ce:controller", 1),
                total.fixedMaterials());
        assertEquals(
                List.of("gt6ce:wall", "gt6ce:coil", "gt6ce:anchor", "gt6ce:controller"),
                List.copyOf(total.fixedMaterials().keySet()));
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

        assertEquals(
                Map.of("gt6ce:casing", 1, "gt6ce:controller", 1),
                filter.allMaterialSummary().fixedMaterials());

        boolean[] bottomOnly = filter.visibility(LayerMode.SINGLE, -1);
        assertArrayEquals(new boolean[] {true, true, false, false, false}, bottomOnly);
        assertTrue(filter.visibleMaterialSummary(bottomOnly).isEmpty());

        boolean[] middleOnly = filter.visibility(LayerMode.SINGLE, 0);
        assertEquals(
                Map.of("gt6ce:controller", 1),
                filter.visibleMaterialSummary(middleOnly).fixedMaterials());
    }

    @Test
    void separatesDynamicOptionalGroupsMergesReorderedChoicesAndTracksLayerSlices() {
        List<Cell> cells = List.of(
                new Cell(0, "gt6ce:controller"),
                new Cell(0, "gt6ce:wall"),
                Cell.optional(0, List.of("gt6ce:proc_a", "gt6ce:proc_b", "gt6ce:proc_c")),
                Cell.optional(1, List.of("gt6ce:proc_b", "gt6ce:proc_a", "gt6ce:proc_c")),
                Cell.optional(1, List.of("gt6ce:proc_c", "gt6ce:proc_a", "gt6ce:proc_b")),
                Cell.optional(2, List.of("gt6ce:coil_a", "gt6ce:coil_b")));
        MultiblockSceneFilter filter = MultiblockSceneFilter.of(cells);

        MaterialSummary full = filter.allMaterialSummary();
        assertEquals(Map.of("gt6ce:controller", 1, "gt6ce:wall", 1), full.fixedMaterials());
        assertEquals(
                List.of(
                        new OptionalGroup(List.of("gt6ce:proc_a", "gt6ce:proc_b", "gt6ce:proc_c"), 3),
                        new OptionalGroup(List.of("gt6ce:coil_a", "gt6ce:coil_b"), 1)),
                full.optionalGroups());

        // Layer y=1 contains only reordered proc_b/proc_c cells, yet preserves the first-seen display order.
        MaterialSummary layer1 = filter.visibleMaterialSummary(filter.visibility(LayerMode.SINGLE, 1));
        assertTrue(layer1.fixedMaterials().isEmpty());
        assertEquals(
                List.of(new OptionalGroup(List.of("gt6ce:proc_a", "gt6ce:proc_b", "gt6ce:proc_c"), 2)),
                layer1.optionalGroups());

        MaterialSummary layer2 = filter.visibleMaterialSummary(filter.visibility(LayerMode.SINGLE, 2));
        assertEquals(List.of(new OptionalGroup(List.of("gt6ce:coil_a", "gt6ce:coil_b"), 1)), layer2.optionalGroups());
    }
}

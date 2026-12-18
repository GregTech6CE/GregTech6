package gregtech.content.multiblock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.api.multiblock.StructureRole;
import gregtech.content.multiblock.MultiblockSceneFilter.Cell;
import gregtech.content.multiblock.MultiblockSceneFilter.LayerMode;
import gregtech.content.multiblock.MultiblockSceneFilter.State;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

final class MultiblockSceneFilterTest {
    private static List<Cell> cube3x3x3(boolean includeCenter) {
        List<Cell> cells = new ArrayList<>();
        for (int x = -1; x <= 1; x++) {
            for (int y = -1; y <= 1; y++) {
                for (int z = 0; z <= 2; z++) {
                    boolean center = x == 0 && y == 0 && z == 1;
                    if (center && !includeCenter) continue;
                    boolean controller = x == 0 && y == 0 && z == 0;
                    StructureRole role = controller
                            ? StructureRole.CASING
                            : (center ? StructureRole.ENERGY_INPUT : StructureRole.FLUID_IO);
                    String part = controller ? "controller" : (center ? "large_coil" : "wall");
                    cells.add(new Cell(x, y, z, controller, role, part, "gt6ce:" + part, false));
                }
            }
        }
        return cells;
    }

    @Test
    void solidCubeWithInteriorHidesOuterShellOnly() {
        List<Cell> cells = cube3x3x3(true);
        MultiblockSceneFilter filter = MultiblockSceneFilter.analyze(cells);
        assertTrue(filter.hasCutaway());

        boolean[] visible = filter.visibility(new State(LayerMode.ALL, 0, -1, true), new int[cells.size()]);
        assertEquals(Map.of("gt6ce:controller", 1, "gt6ce:large_coil", 1), filter.visibleMaterials(visible));
    }

    @Test
    void hollowCubeHidesCameraFacingFacesKeepingController() {
        List<Cell> cells = cube3x3x3(false);
        MultiblockSceneFilter filter = MultiblockSceneFilter.analyze(cells);
        assertTrue(filter.hasCutaway());

        boolean[] visible = filter.visibility(new State(LayerMode.ALL, 0, -1, true), new int[cells.size()]);
        for (int i = 0; i < cells.size(); i++) {
            Cell cell = cells.get(i);
            boolean expected = cell.controller() || (cell.x() < 1 && cell.y() < 1 && cell.z() > 0);
            assertEquals(expected, visible[i], "Cell " + cell);
        }
    }

    @Test
    void flatStructureHasNoCutaway() {
        List<Cell> cells = List.of(
                new Cell(0, 0, 0, true, StructureRole.CASING, "ctrl", "gt6ce:ctrl", false),
                new Cell(1, 0, 0, false, StructureRole.CASING, "wall", "gt6ce:wall", false),
                new Cell(0, 0, 1, false, StructureRole.CASING, "wall", null, false));
        MultiblockSceneFilter filter = MultiblockSceneFilter.analyze(cells);
        assertFalse(filter.hasCutaway());
        boolean[] visible = filter.visibility(new State(LayerMode.ALL, 0, -1, true), new int[cells.size()]);
        assertEquals(Map.of("gt6ce:ctrl", 1, "gt6ce:wall", 1), filter.visibleMaterials(visible));
    }

    @Test
    void singleAndCumulativeLayerModesAndAutoStagesWork() {
        List<Cell> cells = new ArrayList<>(cube3x3x3(true));
        cells.add(new Cell(0, 2, 1, false, StructureRole.ENERGY_OUTPUT, "rod", "gt6ce:rod", true));
        MultiblockSceneFilter filter = MultiblockSceneFilter.analyze(cells);
        MultiblockStagePlanner.Plan plan = MultiblockStagePlanner.auto(cells, filter.outerShell());

        assertEquals(
                List.of("foundation", "core", "shell", "cap", "extension"),
                plan.stages().stream().map(MultiblockStagePlanner.Stage::key).toList());

        assertEquals(9, countTrue(filter.visibility(new State(LayerMode.SINGLE, -1, -1, false), plan.cellStage())));
        assertEquals(18, countTrue(filter.visibility(new State(LayerMode.CUMULATIVE, 0, -1, false), plan.cellStage())));
        // Stage 0 = foundation (9), stage 1 = +core (10), stage 4 = all (28).
        assertEquals(9, countTrue(filter.visibility(new State(LayerMode.ALL, 0, 0, false), plan.cellStage())));
        assertEquals(10, countTrue(filter.visibility(new State(LayerMode.ALL, 0, 1, false), plan.cellStage())));
        assertEquals(28, countTrue(filter.visibility(new State(LayerMode.ALL, 0, 4, false), plan.cellStage())));
        assertTrue(filter.hasCutaway());
        assertEquals(
                Map.of("gt6ce:controller", 1, "gt6ce:large_coil", 1),
                filter.visibleMaterials(filter.visibility(new State(LayerMode.ALL, 0, -1, true), plan.cellStage())));
    }

    @Test
    void manualStagesOverrideAndRejectInvalidSpec() {
        List<Cell> cells = List.of(
                new Cell(0, -2, 0, false, StructureRole.HEAT_INPUT, "base", "gt6ce:base", false),
                new Cell(0, -1, 0, false, StructureRole.ENERGY_INPUT, "large_coil", "gt6ce:coil", false),
                new Cell(0, 0, 0, true, StructureRole.CASING, "ctrl", "gt6ce:ctrl", false),
                new Cell(0, 1, 0, false, StructureRole.FLUID_OUTPUT, "vent", "gt6ce:vent", false));
        boolean[] outer = MultiblockSceneFilter.analyze(cells).outerShell();
        MultiblockStagePlanner.Plan plan = MultiblockStagePlanner.parse("y=-2;part=coil;role=CASING", cells, outer);
        assertEquals(4, plan.stages().size());
        assertEquals("rest", plan.stages().get(3).key());
        assertEquals(0, plan.cellStage()[0]);
        assertEquals(1, plan.cellStage()[1]);
        assertEquals(2, plan.cellStage()[2]);
        assertEquals(3, plan.cellStage()[3]);

        assertThrows(IllegalArgumentException.class, () -> MultiblockStagePlanner.parse("bogus=1", cells, outer));
    }

    private static int countTrue(boolean[] flags) {
        int n = 0;
        for (boolean flag : flags) {
            if (flag) n++;
        }
        return n;
    }
}

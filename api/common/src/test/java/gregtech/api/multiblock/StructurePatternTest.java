package gregtech.api.multiblock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.api.machine.MachineFace;
import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.Test;

class StructurePatternTest {
    @Test
    void characterPatternMatchesExplicitBuilderCoordinatesAndRoles() {
        StructureLayout pattern = oven().count('B', 25, 25).count(' ', 1, 1).build();
        assertEquals(26, pattern.cells().size());

        StructureLayout.Builder expected = StructureLayout.builder("oven");
        for (int x = -1; x <= 1; x++) {
            for (int y = -1; y <= 1; y++) {
                for (int z = 0; z <= 2; z++) {
                    if (x == 0 && y == 0 && z == 0) continue;
                    boolean air = x == 0 && y == 0 && z == 1;
                    expected.cell(
                            x,
                            y,
                            z,
                            air ? CellMatch.air() : CellMatch.part("fire_bricks"),
                            air ? StructureRole.AIR : StructureRole.ITEM_FLUID_ENERGY);
                }
            }
        }
        assertEquals(new HashSet<>(expected.build().cells()), new HashSet<>(pattern.cells()));
    }

    @Test
    void repeatAnchorDesignPortsConstraintsAndIgnoredCellsArePreserved() {
        StructureLayout tower = StructureLayout.pattern("tower")
                .layer(0, "S")
                .where('B', CellMatch.block("minecraft:stone"), StructureRole.CASING)
                .repeat("shaft", 1, 2, 4, "B")
                .count('B', 2, 4)
                .build();
        assertEquals(4, tower.repeats().get(0).absoluteUp(tower.repeats().get(0).cells().get(0), 3));

        CellMatch wall = CellMatch.part("wall");
        StructureLayout designed = StructureLayout.pattern("designed")
                .layer(0, "SW")
                .where('W', wall, StructureRole.CASING, 7)
                .build();
        assertEquals(7, designed.cells().get(0).design());
        assertThrows(
                IllegalArgumentException.class,
                () -> StructureLayout.pattern("bad").where('W', wall, StructureRole.CASING, 256));
        assertThrows(
                IllegalArgumentException.class,
                () -> StructureLayout.pattern("bad").where('W', wall, StructureRole.CASING, -2));

        LayoutCell portCell = LayoutCell.at(1, 0, 0, wall, StructureRole.FLUID_IO)
                .withPorts(StructurePorts.builder()
                        .fluidInput(PortRule.faces(MachineFace.TOP).slots(0))
                        .build());
        assertFalse(portCell.ports().rule(PortChannel.FLUID_INPUT).allowsFace(null));

        CellMatch selection = CellMatch.oneOf(wall, CellMatch.part("alternative_wall"));
        StructureLayout constrained = StructureLayout.pattern("constrained")
                .layer(0, "SAA")
                .where('A', selection, StructureRole.CASING)
                .require(StructureConstraint.exactly(wall, 2))
                .require(StructureConstraint.sameBlock(selection))
                .build();
        assertEquals(2, constrained.constraints().size());
        assertTrue(new StructureLayout(
                        constrained.name(), constrained.cells(), constrained.repeats(), List.of())
                .constraints()
                .isEmpty());

        StructureLayout open = StructureLayout.pattern("open")
                .layer(0, "S.B")
                .ignore('.')
                .where('B', wall, StructureRole.CASING)
                .repeat("optional", 1, 0, 3, "..B")
                .build();
        assertEquals(1, open.cells().size());
        assertEquals(2, open.cells().get(0).right());
        assertEquals(0, open.repeats().get(0).min());
        assertEquals(1, open.repeats().get(0).cells().size());
    }

    @Test
    void rejectsMalformedIgnoredSymbolsRepeatsCountsAndLayers() {
        assertThrows(IllegalArgumentException.class, () -> oven().ignore('S').build());
        assertThrows(IllegalArgumentException.class, () -> oven().ignore('B').build());
        assertThrows(
                IllegalArgumentException.class,
                () -> oven().ignore('.').count('.', 0, 0).build());
        assertThrows(
                IllegalArgumentException.class,
                () -> StructureLayout.pattern("bad")
                        .layer(0, "S")
                        .ignore('.')
                        .where('B', CellMatch.part("wall"), StructureRole.CASING)
                        .repeat("shaft", 1, 1, 2, 1, List.of(List.of("B"), List.of(".")))
                        .build());
        assertThrows(
                IllegalArgumentException.class,
                () -> LayoutRepeat.builder("bad", 1, 0, 0)
                        .cell(0, 0, 0, CellMatch.part("wall"), StructureRole.CASING)
                        .build());
        assertThrows(
                IllegalArgumentException.class, () -> oven().count('B', 26, 26).build());
        assertThrows(
                IllegalArgumentException.class,
                () -> StructureLayout.pattern("bad").layer(0, "SX").build());
        assertThrows(
                IllegalArgumentException.class,
                () -> StructureLayout.pattern("bad").layer(0, "SS").build());
        assertThrows(
                IllegalArgumentException.class,
                () -> StructureLayout.pattern("bad").layer(0, "S", "BB"));
        assertThrows(
                IllegalArgumentException.class,
                () -> StructureLayout.pattern("bad").layer(0, "S").layer(1, "B", "B"));
        assertThrows(
                IllegalArgumentException.class,
                () -> StructureLayout.pattern("bad")
                        .layer(0, "S")
                        .repeat("shaft", 1, 1, 2, "S")
                        .build());
        assertThrows(
                IllegalArgumentException.class,
                () -> StructureLayout.pattern("bad")
                        .layer(0, "SB")
                        .layer(0, "BB")
                        .where('B', CellMatch.air(), StructureRole.AIR)
                        .build());
    }

    private static StructurePattern oven() {
        return StructureLayout.pattern("oven")
                .layer(-1, "BBB", "BBB", "BBB")
                .layer(0, "BSB", "B B", "BBB")
                .layer(1, "BBB", "BBB", "BBB")
                .where('B', CellMatch.part("fire_bricks"), StructureRole.ITEM_FLUID_ENERGY)
                .where(' ', CellMatch.air(), StructureRole.AIR);
    }
}

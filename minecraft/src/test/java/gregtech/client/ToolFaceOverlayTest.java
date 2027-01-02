package gregtech.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import gregtech.client.ToolFaceOverlay.Cell;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ToolFaceOverlayTest {
    @ParameterizedTest
    @CsvSource({
        "0.5, 0.5, NORTH, NORTH, true, 1",
        "0.5, 0.5, NORTH, SOUTH, false, 1",
        "0.1, 0.5, WEST, WEST, true, 1",
        "0.1, 0.5, WEST, NORTH, false, 1",
        "0.9, 0.1, SOUTH, SOUTH, true, 4",
        "0.9, 0.1, SOUTH, NORTH, false, 4"
    })
    void highlightsOnlyTheSelectedCoverFace(
            double x, double y, Direction expectedSelected, Direction covered, boolean green, int expectedCellCount) {
        var hit = new BlockHitResult(new Vec3(x, y, 0), Direction.NORTH, BlockPos.ZERO, false);

        var highlight = ToolFaceOverlay.attachedCoverSelection(hit, 1 << covered.ordinal());

        assertEquals(expectedSelected, highlight.selected());
        assertEquals(green, highlight.valid());
        assertEquals(green ? .2F : 1F, highlight.r());
        assertEquals(green ? 1F : .2F, highlight.g());
        assertEquals(.2F, highlight.b());
        assertEquals(1F, highlight.a());
        assertEquals(expectedCellCount, highlight.cells().size());
        assertEquals(expectedCellsForNorthFace(expectedSelected), highlight.cells());
    }

    private static List<Cell> expectedCellsForNorthFace(Direction selected) {
        return switch (selected) {
            case NORTH -> List.of(new Cell(1, 1));
            case WEST -> List.of(new Cell(0, 1));
            case SOUTH -> List.of(new Cell(0, 0), new Cell(0, 2), new Cell(2, 0), new Cell(2, 2));
            default -> throw new IllegalArgumentException("Unexpected direction: " + selected);
        };
    }
}

package gregtech.compat.common.dynamic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

final class GridShapeTest {
    @Test
    void shapedFitChecksCoverStandardDimensionsAndForceFullGrid() {
        var oneByOne = new GridShape.Shaped(1, 1, false, false);
        assertFalse(oneByOne.shapeless());
        assertTrue(oneByOne.canFit(1, 1));
        assertTrue(oneByOne.canFit(2, 2));
        assertTrue(oneByOne.canFit(3, 3));
        assertFalse(oneByOne.canFit(0, 1));

        var twoByTwo = new GridShape.Shaped(2, 2, false, false);
        assertFalse(twoByTwo.canFit(1, 2));
        assertTrue(twoByTwo.canFit(2, 2));
        assertTrue(twoByTwo.canFit(3, 3));

        var threeByTwo = new GridShape.Shaped(3, 2, false, false);
        assertFalse(threeByTwo.canFit(2, 2));
        assertFalse(threeByTwo.canFit(2, 3));
        assertTrue(threeByTwo.canFit(3, 2));
        assertTrue(threeByTwo.canFit(3, 3));

        var threeByThree = new GridShape.Shaped(3, 3, false, false);
        assertFalse(threeByThree.canFit(2, 2));
        assertFalse(threeByThree.canFit(3, 2));
        assertTrue(threeByThree.canFit(3, 3));

        var pinned1x1 = new GridShape.Shaped(1, 1, false, true);
        assertEquals(3, pinned1x1.effectiveWidth());
        assertEquals(3, pinned1x1.effectiveHeight());
        assertFalse(pinned1x1.canFit(2, 2));
        assertFalse(pinned1x1.canFit(3, 2));
        assertTrue(pinned1x1.canFit(3, 3));
    }

    @Test
    void shapelessFitChecksRespectSlotCountAndForce3x3() {
        var twoSlots = new GridShape.Shapeless(2, false);
        assertTrue(twoSlots.shapeless());
        assertTrue(twoSlots.canFit(2, 2));
        assertTrue(twoSlots.canFit(3, 3));
        assertFalse(twoSlots.canFit(1, 1));

        var fourSlots = new GridShape.Shapeless(4, false);
        assertTrue(fourSlots.canFit(2, 2));
        assertTrue(fourSlots.canFit(3, 3));

        var fiveSlots = new GridShape.Shapeless(5, false);
        assertFalse(fiveSlots.canFit(2, 2));
        assertTrue(fiveSlots.canFit(3, 3));

        var forced3x3 = new GridShape.Shapeless(2, true);
        assertFalse(forced3x3.canFit(2, 2));
        assertTrue(forced3x3.canFit(3, 3));
    }

    @Test
    void toNineGridAlignsCompactShapesAtTopLeft() {
        assertEquals(
                List.of("A", ".", ".", ".", ".", ".", ".", ".", "."), GridShape.toNineGrid(1, 1, List.of("A"), "."));

        assertEquals(
                List.of("A", "B", ".", "C", "D", ".", ".", ".", "."),
                GridShape.toNineGrid(2, 2, List.of("A", "B", "C", "D"), "."));

        assertEquals(
                List.of("A", "B", "C", "D", "E", "F", ".", ".", "."),
                GridShape.toNineGrid(3, 2, List.of("A", "B", "C", "D", "E", "F"), "."));

        assertEquals(
                List.of("1", "2", "3", "4", "5", "6", "7", "8", "9"),
                GridShape.toNineGrid(3, 3, List.of("1", "2", "3", "4", "5", "6", "7", "8", "9"), "."));
    }

    @Test
    void padToNineGridAndBoundsValidationRejectInvalidDimensions() {
        assertEquals(
                List.of("A", "B", ".", ".", ".", ".", ".", ".", "."), GridShape.padToNineGrid(List.of("A", "B"), "."));

        assertThrows(IllegalArgumentException.class, () -> new GridShape.Shaped(0, 2, false, false));
        assertThrows(IllegalArgumentException.class, () -> new GridShape.Shaped(4, 2, false, false));
        assertThrows(IllegalArgumentException.class, () -> new GridShape.Shapeless(0, false));
        assertThrows(IllegalArgumentException.class, () -> new GridShape.Shapeless(10, false));
        assertThrows(IllegalArgumentException.class, () -> GridShape.toNineGrid(2, 2, List.of("A", "B"), "."));
        assertThrows(
                IllegalArgumentException.class,
                () -> GridShape.padToNineGrid(List.of("0", "1", "2", "3", "4", "5", "6", "7", "8", "9"), "."));
    }
}

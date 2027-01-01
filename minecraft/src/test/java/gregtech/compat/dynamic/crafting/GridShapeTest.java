package gregtech.compat.dynamic.crafting;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

final class GridShapeTest {
    @Test
    void shapedFitChecksCoverStandardDimensionsAndForceFullGrid() {
        var oneByOne = GridShape.shaped(1, 1);
        assertFalse(oneByOne.shapeless());
        assertTrue(oneByOne.canFit(1, 1));
        assertTrue(oneByOne.canFit(2, 2));
        assertTrue(oneByOne.canFit(3, 3));
        assertFalse(oneByOne.canFit(0, 1));

        var twoByTwo = GridShape.shaped(2, 2);
        assertFalse(twoByTwo.canFit(1, 2));
        assertTrue(twoByTwo.canFit(2, 2));
        assertTrue(twoByTwo.canFit(3, 3));

        var threeByTwo = GridShape.shaped(3, 2);
        assertFalse(threeByTwo.canFit(2, 2));
        assertFalse(threeByTwo.canFit(2, 3));
        assertTrue(threeByTwo.canFit(3, 2));
        assertTrue(threeByTwo.canFit(3, 3));

        var threeByThree = GridShape.shaped(3, 3);
        assertFalse(threeByThree.canFit(2, 2));
        assertFalse(threeByThree.canFit(3, 2));
        assertTrue(threeByThree.canFit(3, 3));

        var pinned1x1 = new GridShape.Shaped(1, 1, true);
        assertFalse(pinned1x1.canFit(2, 2));
        assertFalse(pinned1x1.canFit(3, 2));
        assertTrue(pinned1x1.canFit(3, 3));
    }

    @Test
    void shapelessFitChecksRespectSlotCount() {
        var twoSlots = GridShape.shapeless(2);
        assertTrue(twoSlots.shapeless());
        assertTrue(twoSlots.canFit(2, 2));
        assertTrue(twoSlots.canFit(3, 3));
        assertFalse(twoSlots.canFit(1, 1));

        var fourSlots = GridShape.shapeless(4);
        assertTrue(fourSlots.canFit(2, 2));
        assertTrue(fourSlots.canFit(3, 3));

        var fiveSlots = GridShape.shapeless(5);
        assertFalse(fiveSlots.canFit(2, 2));
        assertTrue(fiveSlots.canFit(3, 3));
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
    void boundsValidationRejectsInvalidDimensions() {
        assertEquals(List.of(".", ".", ".", ".", ".", ".", ".", ".", "."), GridShape.emptyNineGrid("."));

        assertThrows(IllegalArgumentException.class, () -> new GridShape.Shaped(0, 2, false));
        assertThrows(IllegalArgumentException.class, () -> new GridShape.Shaped(4, 2, false));
        assertThrows(IllegalArgumentException.class, () -> new GridShape.Shapeless(0));
        assertThrows(IllegalArgumentException.class, () -> new GridShape.Shapeless(10));
        assertThrows(IllegalArgumentException.class, () -> GridShape.toNineGrid(2, 2, List.of("A", "B"), "."));
    }
}

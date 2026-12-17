package gregtech.content.tool;

import static gregtech.content.tool.AnvilDomainRules.surface;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class AnvilDomainRulesTest {
    private static final int DOWN = 0, UP = 1, NORTH = 2, SOUTH = 3, WEST = 4, EAST = 5;
    private static final int TOP = 0, SMALL = 1, BIG = 2;

    @Test
    void endsRotateWithTheAnvilOnVerticalFacesAndSteps() {
        int[] clockwise = {NORTH, EAST, SOUTH, WEST};
        for (int i = 0; i < clockwise.length; i++) {
            int facing = clockwise[i];
            int big = clockwise[(i + 1) % 4];
            int small = clockwise[(i + 3) % 4];
            boolean smallFirst = small == WEST || small == NORTH;
            for (int side : new int[] {facing, clockwise[(i + 2) % 4], UP}) {
                assertEquals(SMALL, surface(facing, side, smallFirst ? 1 / 16d : 15 / 16d, false));
                assertEquals(BIG, surface(facing, side, smallFirst ? 15 / 16d : 1 / 16d, false));
            }
            for (boolean powered : new boolean[] {false, true}) {
                assertEquals(SMALL, surface(facing, small, .5, powered));
                assertEquals(BIG, surface(facing, big, .5, powered));
                assertEquals(BIG, surface(facing, facing, .5, powered));
            }
            for (double half : new double[] {2 / 16d, .5, 14 / 16d}) {
                assertEquals(TOP, surface(facing, UP, half, false));
            }
            assertEquals(TOP, surface(facing, UP, .5, true));
            assertEquals(TOP, surface(facing, DOWN, .5, true));
            assertEquals(TOP, surface(facing, UP, 1 / 16d, true));
        }
    }

    @Test
    void bothSlotsAndTheStoredHammerFitTheRaisedTable() {
        int[] table = OriginalToolShapes.bounds("anvil")[2];
        for (int shape = 0; shape <= 9; shape++) {
            for (int slot = 0; slot <= 1; slot++) {
                var bounds = AnvilWorkpieceBounds.bounds(shape, slot, true);
                assertTrue(bounds.minX() >= table[0] / 16d && bounds.maxX() <= table[3] / 16d);
                assertTrue(bounds.minZ() >= table[2] / 16d && bounds.maxZ() <= table[5] / 16d);
                assertTrue(bounds.minY() >= table[4] / 16d);
            }
        }
    }
}

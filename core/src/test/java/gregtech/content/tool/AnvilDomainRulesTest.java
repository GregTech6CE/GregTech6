package gregtech.content.tool;

import static gregtech.content.tool.AnvilDomainRules.BalancedSplit;
import static gregtech.content.tool.AnvilDomainRules.IoRole;
import static gregtech.content.tool.AnvilDomainRules.balancedInsertBatch;
import static gregtech.content.tool.AnvilDomainRules.ioRole;
import static gregtech.content.tool.AnvilDomainRules.surface;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.content.tool.AutoHammerControl.ReadinessMode;
import gregtech.content.tool.AutoHammerControl.StrikeMode;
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
    void sixFaceIoRolesRotateWithFacing() {
        int[] clockwise = {NORTH, EAST, SOUTH, WEST};
        for (int i = 0; i < clockwise.length; i++) {
            int facing = clockwise[i];
            int big = clockwise[(i + 1) % 4];
            int opposite = clockwise[(i + 2) % 4];
            int small = clockwise[(i + 3) % 4];
            assertEquals(IoRole.BOTTOM_OUTPUT, ioRole(facing, DOWN));
            assertEquals(IoRole.SMALL_END_SLOT0, ioRole(facing, small));
            assertEquals(IoRole.BIG_END_SLOT1, ioRole(facing, big));
            assertEquals(IoRole.BALANCED_INPUT, ioRole(facing, UP));
            assertEquals(IoRole.BALANCED_INPUT, ioRole(facing, facing));
            assertEquals(IoRole.BALANCED_INPUT, ioRole(facing, opposite));
        }
    }

    @Test
    void balancedInputAlternatesAndSplitsBatchesConsistently() {
        assertEquals(new BalancedSplit(0, 0), balancedInsertBatch(2, 64, 0, 64, 0));
        assertEquals(new BalancedSplit(1, 0), balancedInsertBatch(1, 0, 64, 0, 64));
        assertEquals(new BalancedSplit(0, 1), balancedInsertBatch(1, 1, 63, 0, 64));
        assertEquals(new BalancedSplit(1, 1), balancedInsertBatch(2, 0, 64, 0, 64));
        assertEquals(new BalancedSplit(2, 1), balancedInsertBatch(3, 0, 64, 0, 64));
        assertEquals(new BalancedSplit(1, 2), balancedInsertBatch(3, 2, 62, 1, 63));
        assertEquals(new BalancedSplit(5, 1), balancedInsertBatch(6, 0, 64, 4, 60));
        assertEquals(new BalancedSplit(2, 2), balancedInsertBatch(4, 0, 2, 5, 10));
        assertEquals(new BalancedSplit(1, 1), balancedInsertBatch(2, 63, 1, 62, 2));
        assertEquals(new BalancedSplit(1, 0), balancedInsertBatch(2, 63, 1, 64, 0));
        assertEquals(new BalancedSplit(0, 5), balancedInsertBatch(5, 64, 0, 5, 59));
        assertEquals(new BalancedSplit(5, 0), balancedInsertBatch(5, 5, 59, 64, 0));
    }

    @Test
    void autoHammerModesCycleAndGateAnvilSlots() {
        StrikeMode s = StrikeMode.CONTACT_FACE;
        assertEquals(StrikeMode.FORCE_TOP, s = s.cycle(false));
        assertEquals(StrikeMode.FORCE_SMALL, s = s.cycle(false));
        assertEquals(StrikeMode.FORCE_BIG, s = s.cycle(false));
        assertEquals(StrikeMode.CONTACT_FACE, s = s.cycle(false));
        assertEquals(StrikeMode.FORCE_BIG, s.cycle(true));
        assertEquals(StrikeMode.FORCE_TOP, StrikeMode.fromId("force_top"));
        assertEquals(StrikeMode.CONTACT_FACE, StrikeMode.fromId("unknown"));

        ReadinessMode r = ReadinessMode.NON_EMPTY;
        assertEquals(ReadinessMode.SINGLE_SLOT, r = r.cycle(false));
        assertEquals(ReadinessMode.BOTH_SLOTS, r = r.cycle(false));
        assertEquals(ReadinessMode.NON_EMPTY, r = r.cycle(false));
        assertEquals(ReadinessMode.BOTH_SLOTS, r.cycle(true));
        assertEquals(ReadinessMode.SINGLE_SLOT, ReadinessMode.fromId("single_slot"));
        assertEquals(ReadinessMode.NON_EMPTY, ReadinessMode.fromId("unknown"));

        assertTrue(ReadinessMode.NON_EMPTY.allowsAnvil(true, false));
        assertTrue(ReadinessMode.NON_EMPTY.allowsAnvil(true, true));
        assertFalse(ReadinessMode.NON_EMPTY.allowsAnvil(false, false));
        assertTrue(ReadinessMode.NON_EMPTY.allowsNonAnvil());

        assertTrue(ReadinessMode.SINGLE_SLOT.allowsAnvil(true, false));
        assertTrue(ReadinessMode.SINGLE_SLOT.allowsAnvil(false, true));
        assertFalse(ReadinessMode.SINGLE_SLOT.allowsAnvil(true, true));
        assertFalse(ReadinessMode.SINGLE_SLOT.allowsNonAnvil());

        assertFalse(ReadinessMode.BOTH_SLOTS.allowsAnvil(true, false));
        assertFalse(ReadinessMode.BOTH_SLOTS.allowsAnvil(false, true));
        assertTrue(ReadinessMode.BOTH_SLOTS.allowsAnvil(true, true));
        assertFalse(ReadinessMode.BOTH_SLOTS.allowsNonAnvil());
    }

    @Test
    void selfForgingWhitelistIncludesWroughtIronAndAnnealedCopperButExcludesGalvanizedSteel() {
        assertTrue(AnvilMaterialCatalog.SELF_FORGING.contains("WroughtIron"));
        assertTrue(AnvilMaterialCatalog.SELF_FORGING.contains("AnnealedCopper"));
        assertFalse(AnvilMaterialCatalog.SELF_FORGING.contains("SteelGalvanized"));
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

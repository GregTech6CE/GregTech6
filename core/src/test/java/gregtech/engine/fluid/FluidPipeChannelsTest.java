package gregtech.engine.fluid;

import static gregtech.engine.fluid.FluidPipeChannels.cauldronCost;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class FluidPipeChannelsTest {
    @Test
    void emptyCauldronRoundsTheWholeTransferUpOnce() {
        assertEquals(0, cauldronCost(0, 333));
        assertEquals(334, cauldronCost(0, 334));
        assertEquals(334, cauldronCost(0, 666));
        assertEquals(667, cauldronCost(0, 667));
        assertEquals(667, cauldronCost(0, 999));
        assertEquals(1000, cauldronCost(0, 1000));
    }

    @Test
    void partiallyFilledCauldronChargesOnlyForRemainingWholeLevels() {
        assertEquals(0, cauldronCost(1, 333));
        assertEquals(334, cauldronCost(1, 334));
        assertEquals(334, cauldronCost(1, 666));
        assertEquals(667, cauldronCost(1, 667));
        assertEquals(667, cauldronCost(1, 1000));
        assertEquals(0, cauldronCost(2, 333));
        assertEquals(334, cauldronCost(2, 334));
        assertEquals(334, cauldronCost(2, 1000));
        assertEquals(0, cauldronCost(3, 1000));
    }
}

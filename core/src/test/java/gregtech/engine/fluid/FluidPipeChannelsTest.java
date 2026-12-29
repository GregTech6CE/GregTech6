package gregtech.engine.fluid;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class FluidPipeChannelsTest {
    @Test
    void localLevelIncludesTheSourceAndCountsMachinesAsEmptyTargets() {
        assertEquals(34, FluidPipeChannels.distributionLevel(80, new long[] {21}, 1));
        long full = Long.MAX_VALUE;
        assertEquals(full, FluidPipeChannels.distributionLevel(full, new long[] {full}, 0));
    }

    @Test
    void localPressureOnlySharesTheExcessAboveHalfCapacityWithPipes() {
        assertEquals(0, FluidPipeChannels.pressureShare(600, 1200, 2));
        assertEquals(100, FluidPipeChannels.pressureShare(801, 1200, 2));
        assertEquals(0, FluidPipeChannels.pressureShare(801, 1200, 0));
    }
}

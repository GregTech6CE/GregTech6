package gregtech.engine.fluid;

import static gregtech.engine.fluid.FluidPipeSafety.emptyTemperature;
import static gregtech.engine.fluid.FluidPipeSafety.observeTemperature;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class FluidPipeSafetyTest {
    @Test
    void elapsedTicksMatchOneKelvinStepsFromEitherSideOfAmbient() {
        for (long anchor : new long[] {77, 293, 373}) {
            long temperature = anchor;
            for (int tick = 0; tick <= 300; tick++) {
                assertEquals(temperature, emptyTemperature(anchor, 293, tick));
                temperature += Long.compare(293, temperature);
            }
            assertEquals(293, emptyTemperature(anchor, 293, Long.MAX_VALUE));
        }
    }

    @Test
    void firstChannelReplacesResidualHeatAndLaterChannelsCanOnlyRaiseTemperature() {
        long first = observeTemperature(2046, 77, true);
        assertEquals(77, first);
        long second = observeTemperature(first, 373, false);
        assertEquals(373, second);
        assertEquals(373, observeTemperature(second, 300, false));
    }
}

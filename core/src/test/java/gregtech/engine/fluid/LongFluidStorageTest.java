package gregtech.engine.fluid;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Objects;
import org.junit.jupiter.api.Test;

class LongFluidStorageTest {
    private record Fluid(String type, String component) {}

    private static final Fluid WATER = new Fluid("water", "");
    private static final Fluid OTHER_WATER = new Fluid("water", "other");

    private final LongFluidStorage<Fluid> tank = new LongFluidStorage<>(100, Objects::equals, Fluid::type);

    @Test
    void settlesEachOutputOnceAndLeavesUnreservedContentsAvailable() {
        assertTrue(tank.replace(WATER, 100));
        var outer = tank.reserveOutput(WATER, 60);
        assertNotNull(outer);
        assertFalse(tank.replace(null, 0));
        assertFalse(tank.resize(50, false));
        assertNull(tank.reserveOutput(OTHER_WATER, 15));
        assertNull(tank.reserveInput(WATER, 100));

        var inner = tank.reserveOutput(WATER, 15);
        assertEquals(25, tank.remove(40));
        tank.settle(inner, 15);
        tank.settle(outer, 25);
        assertEquals(35, tank.amount());
        assertEquals(WATER, tank.fluid());
        assertFalse(tank.hasPendingTransfer());
        assertThrows(IllegalStateException.class, () -> tank.settle(outer, 25));
    }
}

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

    @Test
    void pendingInputFixesIdentityAndFitsAlongsideOrdinaryWrites() {
        var delivery = tank.reserveInput(WATER, 25);
        assertNotNull(delivery);
        assertEquals(0, tank.fill(OTHER_WATER, 25));
        assertFalse(tank.restore(OTHER_WATER, 100, 100L));
        assertEquals(75, tank.fill(WATER, 100));
        assertFalse(tank.resize(99, true));

        tank.settle(delivery, 10);
        assertEquals(WATER, tank.fluid());
        assertEquals(85, tank.amount());
        assertEquals(15, tank.fillable(WATER, 100));
    }

    @Test
    void clearingCapacityOverrideUsesBaseLimitAndHonorsPendingInput() {
        assertTrue(tank.adjustableCapacity(key -> key.equals("water") ? 200 : 0, 1));
        assertEquals(200, tank.capacity("water"));
        assertEquals(100, tank.capacity("lava"));
        var delivery = tank.reserveInput(WATER, 150);
        assertNotNull(delivery);
        assertFalse(tank.adjustableCapacity(null, 1));
        assertEquals(200, tank.capacity("water"));
        tank.settle(delivery, 125);

        assertTrue(tank.adjustableCapacity(null, 1));
        assertEquals(125, tank.amount());
        assertEquals(0, tank.fill(WATER, 1));
        assertEquals(75, tank.remove(75));
        assertEquals(100, tank.capacity("water"));
        assertEquals(50, tank.fill(WATER, 100));

        var empty = new LongFluidStorage<>(100, Objects::equals, Fluid::type);
        assertTrue(empty.adjustableCapacity(null, 1));
        assertEquals(100, empty.fill(WATER, 200));
    }

    @Test
    void cancellingReleasesOnlyThatReservationAndPreservesLegacyContents() {
        assertTrue(tank.restore(WATER, 120, 100L));
        assertEquals(120, tank.capacity());
        assertEquals(0, tank.fill(WATER, 1));
        assertEquals(30, tank.remove(30));
        assertTrue(tank.adjustableCapacity(key -> 120, 1));

        var first = tank.reserveInput(WATER, 20);
        var second = tank.reserveInput(WATER, 20);
        assertFalse(tank.adjustableCapacity(key -> 0, 1));
        tank.settle(first, 0);
        assertTrue(tank.hasPendingTransfer());
        assertEquals(20, tank.fillable(WATER, 100));
        tank.settle(second, 10);
        assertEquals(100, tank.amount());
        assertFalse(tank.hasPendingTransfer());
    }
}

package gregtech.engine.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.junit.jupiter.api.Test;

class MachineWorkCostTest {
    @Test
    void sharedAccountingKeepsMinimumPowerAndTotalWork() {
        MachineWorkCost.Cost cost = MachineWorkCost.calculate(8, 20, 1, false, 10_000, 8, 32, false);
        assertNotNull(cost, "the shared work accounting refused a valid calculation");
        assertEquals(8L, cost.minimumPower());
        assertEquals(160L, cost.totalWork());
    }
}

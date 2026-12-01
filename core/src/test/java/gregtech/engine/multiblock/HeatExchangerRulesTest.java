package gregtech.engine.multiblock;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class HeatExchangerRulesTest {
    @Test
    void heatChangeDoesNotOverflowForAnInvalidNegativeBuffer() {
        assertEquals(1, HeatExchangerRules.heatChange(-1, 1));
        assertEquals(0, HeatExchangerRules.heatChange(Long.MIN_VALUE, -1));
    }
}

package gregtech.engine.energy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.engine.energy.MachineEnvironmentalRules.Hazard;
import gregtech.engine.energy.MachineEnvironmentalRules.RuleState;
import org.junit.jupiter.api.Test;

final class MachineEnvironmentalRulesTest {
    @Test
    void explosionRuleAlwaysDealsDamageEvenWithoutBreakingRule() {
        RuleState explodingOnly = new RuleState(true, false, true, false, true, false, true, false);
        for (Hazard hazard : Hazard.values()) {
            assertTrue(explodingOnly.active(hazard));
            assertEquals(4.0F, explodingOnly.power(hazard, true));
            assertEquals(0.1F, explodingOnly.power(hazard, false));
        }
    }

    @Test
    void breakingRuleAloneOnlyRemovesTheBlockWithSound() {
        RuleState breakingOnly = new RuleState(false, true, false, true, false, true, false, true);
        for (Hazard hazard : Hazard.values()) {
            assertTrue(breakingOnly.active(hazard));
            assertEquals(0.1F, breakingOnly.power(hazard, true));
            assertEquals(0.1F, breakingOnly.power(hazard, false));
        }
    }

    @Test
    void disabledRulesStayInactiveAndProduceZeroPower() {
        RuleState disabled = new RuleState(false, false, false, false, false, false, false, false);
        assertFalse(disabled.anyEnabled());
        for (Hazard hazard : Hazard.values()) {
            assertFalse(disabled.active(hazard));
            assertEquals(0.0F, disabled.power(hazard, true));
            assertEquals(0.0F, disabled.power(hazard, false));
        }

        RuleState thunderOnly = new RuleState(false, false, false, false, false, false, false, true);
        assertTrue(thunderOnly.anyEnabled());
        assertFalse(thunderOnly.active(Hazard.FIRE));
        assertEquals(0.0F, thunderOnly.power(Hazard.FIRE, true));
        assertTrue(thunderOnly.active(Hazard.THUNDER));
        assertEquals(0.1F, thunderOnly.power(Hazard.THUNDER, true));
    }

    @Test
    void checkPhaseMatchesUpstreamSixHundredTickCadence() {
        assertEquals(600, MachineEnvironmentalRules.CHECK_PERIOD_TICKS);
        assertTrue(MachineEnvironmentalRules.onCheckPhase(5));
        assertTrue(MachineEnvironmentalRules.onCheckPhase(605));
        assertTrue(MachineEnvironmentalRules.onCheckPhase(1205));
        assertFalse(MachineEnvironmentalRules.onCheckPhase(0));
        assertFalse(MachineEnvironmentalRules.onCheckPhase(1));
        assertFalse(MachineEnvironmentalRules.onCheckPhase(4));
        assertFalse(MachineEnvironmentalRules.onCheckPhase(6));
        assertFalse(MachineEnvironmentalRules.onCheckPhase(604));
    }

    @Test
    void testOverrideRestoresConfiguredValueWhenCleared() {
        assertFalse(MachineEnvironmentalRules.effectiveRule(false, null));
        assertTrue(MachineEnvironmentalRules.effectiveRule(true, null));
        assertTrue(MachineEnvironmentalRules.effectiveRule(false, true));
        assertFalse(MachineEnvironmentalRules.effectiveRule(true, false));
    }
}

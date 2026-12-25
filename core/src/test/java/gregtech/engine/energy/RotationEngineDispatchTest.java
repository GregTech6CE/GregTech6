package gregtech.engine.energy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.content.tool.AutoHammerControl;
import gregtech.content.tool.AutomaticToolRules;
import org.junit.jupiter.api.Test;

class RotationEngineDispatchTest {
    @Test
    void singleConnectedLoadGetsFullEfficiencyWithoutExceedingPacketRate() {
        // Bronze rotation engine: 32 RU/t input, 16 KU/t rated per end; bronze hammer overvoltage > 16 KU.
        var plan = RotationEngineDispatch.plan(32, 32, 16, true, false);
        assertEquals(16, plan.size());
        assertEquals(2, plan.positivePackets());
        assertEquals(0, plan.negativePackets());
        assertFalse(AutomaticToolRules.overvoltage(plan.size(), 8));
        assertTrue(RotationEngineDispatch.canRun(32, 32, 16));

        // Full 2x buffer must still cap packet size at outputRate = 16 KU.
        var fullBufferPlan = RotationEngineDispatch.plan(64, 32, 16, false, true);
        assertEquals(16, fullBufferPlan.size());
        assertEquals(0, fullBufferPlan.positivePackets());
        assertEquals(2, fullBufferPlan.negativePackets());
        assertFalse(AutomaticToolRules.overvoltage(fullBufferPlan.size(), 8));
    }

    @Test
    void dualConnectedLoadsSplitFiftyFifty() {
        var full = RotationEngineDispatch.plan(32, 32, 16, true, true);
        assertEquals(16, full.size());
        assertEquals(1, full.positivePackets());
        assertEquals(1, full.negativePackets());

        var half = RotationEngineDispatch.plan(16, 32, 16, true, true);
        assertEquals(8, half.size());
        assertEquals(1, half.positivePackets());
        assertEquals(1, half.negativePackets());
    }

    @Test
    void disconnectedEngineStillReportsCanRunWhenSupplied() {
        var disconnected = RotationEngineDispatch.plan(32, 32, 16, false, false);
        assertFalse(disconnected.hasEmission());
        assertTrue(RotationEngineDispatch.canRun(32, 32, 16));
        assertFalse(RotationEngineDispatch.canRun(0, 32, 16));
    }

    @Test
    void autoHammerConsumesUnreadyKuWithoutStrikingAndPreservesMultiCycleCharge() {
        long bronzeInput = AutomaticToolRules.profile("auto_hammer_bronze").input();
        long minInput = Math.max(1, bronzeInput / 8);

        // Per GT6 WASTE_ENERGY: unready hammer consumes valid KU without charging or triggering pullback.
        var idlePos = AutoHammerControl.inject(0, false, bronzeInput, minInput, 16, 2, 0);
        assertEquals(2, idlePos.accepted());
        assertEquals(0, idlePos.nextEnergy());
        assertFalse(idlePos.nextPullingBack());
        var idleNeg = AutoHammerControl.inject(0, false, bronzeInput, minInput, -16, 2, 0);
        assertEquals(2, idleNeg.accepted());
        assertEquals(0, idleNeg.nextEnergy());
        assertFalse(idleNeg.nextPullingBack());

        // Mid-charge negative packets consume KU without wiping accumulated work.
        var partialNeg = AutoHammerControl.inject(512, false, bronzeInput, minInput, -16, 2, 1000);
        assertEquals(2, partialNeg.accepted());
        assertEquals(512, partialNeg.nextEnergy());
        assertFalse(partialNeg.nextPullingBack());

        // Simulate bronze rotation engine (32 RU/t, 16 KU/pkt, WASTE_ENERGY) driving bronze hammer toward 1000 KU.
        long hammerEnergy = 0;
        boolean pullingBack = false;
        int strikes = 0;
        final long requiredKu = AutoHammerControl.wearToKu(10000);
        assertEquals(1000, requiredKu);

        for (int tick = 0; tick < 64; tick++) {
            long ruBuffer = 32;
            boolean positivePhase = (tick & 31) < 16;
            var plan = RotationEngineDispatch.plan(ruBuffer, 32, 16, positivePhase, !positivePhase);
            long size = positivePhase ? plan.size() : -plan.size();
            long offered = positivePhase ? plan.positivePackets() : plan.negativePackets();
            var decision = AutoHammerControl.inject(
                    hammerEnergy, pullingBack, bronzeInput, minInput, size, offered, requiredKu);
            assertEquals(2, decision.accepted(), "enabled hammer accepts full per-tick KU without stalling source");
            hammerEnergy = decision.nextEnergy();
            pullingBack = decision.nextPullingBack();
            if (pullingBack && hammerEnergy >= requiredKu) {
                strikes++;
                hammerEnergy -= requiredKu;
                pullingBack = false;
            }
        }

        assertEquals(1, strikes, "two 16-tick positive half-cycles deliver 1024 KU and trigger one strike");
        assertEquals(24, hammerEnergy, "excess 24 KU above 1000 KU wear cost is preserved");
    }

    @Test
    void oversizedKuPacketIsDiscardedWithoutChargingOrStriking() {
        var pos = AutoHammerControl.inject(128, false, 8, 1, 32, 2, 1000);
        assertEquals(2, pos.accepted());
        assertEquals(128, pos.nextEnergy());
        assertFalse(pos.nextPullingBack());

        var neg = AutoHammerControl.inject(1000, false, 8, 1, -32, 1, 1000);
        assertEquals(1, neg.accepted());
        assertEquals(1000, neg.nextEnergy());
        assertFalse(neg.nextPullingBack());
    }
}

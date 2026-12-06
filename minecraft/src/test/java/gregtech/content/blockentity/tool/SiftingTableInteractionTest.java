package gregtech.content.blockentity.tool;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.content.blockentity.tool.ManualToolBlockEntity.SiftAction;
import gregtech.content.blockentity.tool.ManualToolBlockEntity.SiftStep;
import gregtech.content.machine.OriginalFunctionalTooltipData;
import java.util.UUID;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

class SiftingTableInteractionTest {
    @Test
    void siftActionAlwaysCollectsWhenOutputsPresent() {
        for (Direction side : Direction.values()) {
            assertEquals(
                    SiftAction.COLLECT_OUTPUTS,
                    ManualToolBlockEntity.siftAction(true, false, false, false, side, true));
            assertEquals(
                    SiftAction.COLLECT_OUTPUTS, ManualToolBlockEntity.siftAction(true, true, true, true, side, false));
        }
    }

    @Test
    void siftActionLoadsOnTopWhenEmptyAndSiftable() {
        assertEquals(
                SiftAction.LOAD_AND_START,
                ManualToolBlockEntity.siftAction(false, false, false, false, Direction.UP, true));
        assertEquals(
                SiftAction.NONE, ManualToolBlockEntity.siftAction(false, false, false, false, Direction.UP, false));
        assertEquals(
                SiftAction.NONE, ManualToolBlockEntity.siftAction(false, false, false, false, Direction.NORTH, true));
    }

    @Test
    void siftActionResumesOnTopWhenWorkPresent() {
        assertEquals(
                SiftAction.RESUME, ManualToolBlockEntity.siftAction(false, false, true, true, Direction.UP, false));
        assertEquals(
                SiftAction.NONE, ManualToolBlockEntity.siftAction(false, false, true, true, Direction.EAST, false));
    }

    @Test
    void siftActionRetrievesWorkOnSneakWithEmptyHandFromAnyFace() {
        for (Direction side : Direction.values()) {
            assertEquals(
                    SiftAction.RETRIEVE_WORK, ManualToolBlockEntity.siftAction(false, true, true, true, side, false));
        }
    }

    @Test
    void nextSiftingPlayerAfterCollectResumesOnlyOnPlainTopClickWithRemainingWork() {
        UUID playerId = UUID.fromString("00000000-0000-0000-0000-000000000042");
        assertEquals(
                playerId, ManualToolBlockEntity.nextSiftingPlayerAfterCollect(Direction.UP, false, true, playerId));
        assertNull(ManualToolBlockEntity.nextSiftingPlayerAfterCollect(Direction.UP, true, true, playerId));
        assertNull(ManualToolBlockEntity.nextSiftingPlayerAfterCollect(Direction.UP, false, false, playerId));
        for (Direction side : Direction.values()) {
            if (side == Direction.UP) continue;
            assertNull(ManualToolBlockEntity.nextSiftingPlayerAfterCollect(side, false, true, playerId));
        }
    }

    @Test
    void stepSiftReachesCompletionAtThreshold() {
        int progress = 0;
        for (int i = 1; i < 8; i++) {
            SiftStep step = ManualToolBlockEntity.stepSift(progress, false, -1, -1);
            assertEquals(i, step.progress());
            assertFalse(step.complete());
            progress = step.progress();
        }
        SiftStep finish = ManualToolBlockEntity.stepSift(progress, false, -1, -1);
        assertEquals(8, finish.progress());
        assertTrue(finish.complete());
    }

    @Test
    void stepSiftCompletesImmediatelyInCreativeMode() {
        SiftStep creative = ManualToolBlockEntity.stepSift(0, true, -1, -1);
        assertEquals(1, creative.progress());
        assertTrue(creative.complete());
    }

    @Test
    void manualTooltipForSiftingUsesAnyFace() {
        var manual = OriginalFunctionalTooltipData.manual("SIFTING");
        assertEquals("gt.lang.recipes.sifter.usage", manual.usageKey());
        assertEquals("gt.lang.face.any", manual.faceKey());
    }
}

package gregtech.bootstrap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class BootTimelineTest {

    @Test
    void advancesForward() {
        BootTimeline timeline = new BootTimeline();
        timeline.advance(BootPhase.BIND);
        timeline.advance(BootPhase.DATA);
        assertEquals(BootPhase.DATA, timeline.current());
    }

    @Test
    void skipsPhases() {
        BootTimeline timeline = new BootTimeline();
        timeline.advance(BootPhase.BIND);
        timeline.advance(BootPhase.CONTENT);
        assertEquals(BootPhase.CONTENT, timeline.current());
    }

    @Test
    void rejectsBackwardMove() {
        BootTimeline timeline = new BootTimeline();
        timeline.advance(BootPhase.DATA);
        IllegalStateException failure =
                assertThrows(IllegalStateException.class, () -> timeline.advance(BootPhase.BIND));
        assertTrue(failure.getMessage().contains("DATA"));
    }

    @Test
    void requireIsIgnoredBeforeOrchestration() {
        BootTimeline timeline = new BootTimeline();
        timeline.require(BootPhase.CONTENT, "isolated check");
        assertEquals(BootPhase.NEW, timeline.current());
    }

    @Test
    void requireRejectsEarlierPhaseAfterOrchestration() {
        BootTimeline timeline = new BootTimeline();
        timeline.advance(BootPhase.DATA);
        assertThrows(IllegalStateException.class, () -> timeline.require(BootPhase.CONTENT, "recipe bootstrap"));
    }
}

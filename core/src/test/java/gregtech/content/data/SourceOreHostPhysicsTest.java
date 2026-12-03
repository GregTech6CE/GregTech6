package gregtech.content.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Guards the reviewed source tuples that the ore blocks read for hardness and explosion resistance. */
class SourceOreHostPhysicsTest {
    @Test
    void sandstoneKeepsItsSourceHardnessAndHarvestRules() {
        var normal = SourceOreHostPhysics.lookup("sandstone", SourceOreHostPhysics.Mode.NORMAL, 1)
                .orElseThrow();
        assertEquals(1.2F, normal.hardness(), 0.0001F);
        assertEquals(1.6F, normal.resistance(), 0.0001F);
        assertEquals(1, normal.harvest());
        assertEquals("PICKAXE", normal.tool());
        assertTrue(normal.requiresToolForDrops());

        var small = SourceOreHostPhysics.lookup("sandstone", SourceOreHostPhysics.Mode.SMALL, 1)
                .orElseThrow();
        assertEquals(1.0F, small.hardness(), 0.0001F);
        assertEquals(0.8F, small.resistance(), 0.0001F);
        assertEquals(0, small.harvest());

        var broken = SourceOreHostPhysics.lookup("sandstone", SourceOreHostPhysics.Mode.BROKEN, 1)
                .orElseThrow();
        assertEquals(1.0F, broken.hardness(), 0.0001F);
        assertEquals(0.4F, broken.resistance(), 0.0001F);
        assertEquals(0, broken.harvest());
    }
}

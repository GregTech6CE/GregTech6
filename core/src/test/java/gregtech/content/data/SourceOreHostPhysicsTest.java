package gregtech.content.data;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Guards the reviewed source tuples that ore blocks read for hardness, resistance, and tool rules. */
class SourceOreHostPhysicsTest {
    @Test
    void onlyNormalAndSmallModesExist() {
        assertArrayEquals(
                new SourceOreHostPhysics.Mode[] {SourceOreHostPhysics.Mode.NORMAL, SourceOreHostPhysics.Mode.SMALL},
                SourceOreHostPhysics.Mode.values());
    }

    @Test
    void sandstoneAndSedimentsKeepSourceHardnessAndToolRules() {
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

        var mud = SourceOreHostPhysics.lookup("mud", SourceOreHostPhysics.Mode.NORMAL, 1)
                .orElseThrow();
        assertEquals("SHOVEL", mud.tool());
        assertFalse(mud.requiresToolForDrops());
    }

    @Test
    void basaltHostUsesMinimumHarvestZeroAndScalesWithOreQuality() {
        var base = SourceOreHostPhysics.lookup("basalt", SourceOreHostPhysics.Mode.NORMAL, 0)
                .orElseThrow();
        assertEquals(0, base.harvest());
        assertEquals(1.0F, base.hardness(), 0.0001F);
        assertEquals(1.0F, base.resistance(), 0.0001F);
        assertEquals("PICKAXE", base.tool());
        assertTrue(base.requiresToolForDrops());

        var higherQuality = SourceOreHostPhysics.lookup("basalt", SourceOreHostPhysics.Mode.NORMAL, 2)
                .orElseThrow();
        assertEquals(2, higherQuality.harvest());
        assertEquals(3.0F, higherQuality.hardness(), 0.0001F);
        assertEquals(3.0F, higherQuality.resistance(), 0.0001F);
        assertEquals("PICKAXE", higherQuality.tool());
    }

    @Test
    void slateHostUsesMinimumHarvestZeroAndScalesWithOreQuality() {
        var base = SourceOreHostPhysics.lookup("stone_slate", SourceOreHostPhysics.Mode.NORMAL, 0)
                .orElseThrow();
        assertEquals(0, base.harvest());
        assertEquals(1.0F, base.hardness(), 0.0001F);
        assertEquals(0.75F, base.resistance(), 0.0001F);
        assertEquals("PICKAXE", base.tool());
        assertTrue(base.requiresToolForDrops());

        var higherQuality = SourceOreHostPhysics.lookup("stone_slate", SourceOreHostPhysics.Mode.NORMAL, 2)
                .orElseThrow();
        assertEquals(2, higherQuality.harvest());
        assertEquals(1.5F, higherQuality.hardness(), 0.0001F);
        assertEquals(2.25F, higherQuality.resistance(), 0.0001F);
        assertEquals("PICKAXE", higherQuality.tool());
    }
}

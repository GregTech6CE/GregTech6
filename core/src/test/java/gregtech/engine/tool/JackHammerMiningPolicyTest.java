package gregtech.engine.tool;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.content.block.stone.StoneVariant;
import gregtech.engine.tool.JackHammerMiningPolicy.BlockKind;
import org.junit.jupiter.api.Test;

final class JackHammerMiningPolicyTest {
    @Test
    void normalModeMinesRocksOresGlassIceAndPickaxeBlocksButNotSedimentsOrOther() {
        for (BlockKind kind : BlockKind.values()) {
            boolean expected = kind != BlockKind.SEDIMENT_ORE && kind != BlockKind.OTHER;
            assertEquals(expected, JackHammerMiningPolicy.canMine(false, kind), "Normal mode for " + kind);
        }
        assertFalse(JackHammerMiningPolicy.canMine(false, null));
    }

    @Test
    void noOresModeMinesOnlyNaturalRocksInfestedRockAndLayerOres() {
        for (BlockKind kind : BlockKind.values()) {
            boolean expected = kind == BlockKind.ROCK_ORE_LAYER
                    || kind == BlockKind.GT_STONE_NATURAL
                    || kind == BlockKind.NATURAL_ROCK
                    || kind == BlockKind.INFESTED_ROCK;
            assertEquals(expected, JackHammerMiningPolicy.canMine(true, kind), "No Ores mode for " + kind);
        }
        assertFalse(JackHammerMiningPolicy.canMine(true, null));
    }

    @Test
    void protectedOresExcludeLayerOresAndOrdinaryRock() {
        assertTrue(JackHammerMiningPolicy.isProtectedOre(BlockKind.REGULAR_ORE));
        assertTrue(JackHammerMiningPolicy.isProtectedOre(BlockKind.SEDIMENT_ORE));
        assertTrue(JackHammerMiningPolicy.isProtectedOre(BlockKind.CRYSTAL_ORE));
        assertTrue(JackHammerMiningPolicy.isProtectedOre(BlockKind.TAGGED_ORE));

        assertFalse(JackHammerMiningPolicy.isProtectedOre(BlockKind.ROCK_ORE_LAYER));
        assertFalse(JackHammerMiningPolicy.isProtectedOre(BlockKind.NATURAL_ROCK));
        assertFalse(JackHammerMiningPolicy.isProtectedOre(BlockKind.GT_STONE_NATURAL));
        assertFalse(JackHammerMiningPolicy.isProtectedOre(BlockKind.GT_STONE_PROCESSED));
        assertFalse(JackHammerMiningPolicy.isProtectedOre(BlockKind.OTHER));
    }

    @Test
    void naturalGtStoneMatchesOriginalMetaBelowThreeRule() {
        for (StoneVariant variant : StoneVariant.values()) {
            boolean expected = variant == StoneVariant.STONE
                    || variant == StoneVariant.COBBLE
                    || variant == StoneVariant.COBBLE_MOSSY;
            assertEquals(expected, JackHammerMiningPolicy.isNaturalGtStone(variant), "GT stone variant " + variant);
        }
        assertFalse(JackHammerMiningPolicy.isNaturalGtStone(null));
    }
}

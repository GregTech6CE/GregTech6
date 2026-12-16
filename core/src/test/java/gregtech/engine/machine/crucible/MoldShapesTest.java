package gregtech.engine.machine.crucible;

import static org.junit.jupiter.api.Assertions.*;

import gregtech.api.material.GTValues;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.material.MaterialTestFixture;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

final class MoldShapesTest {
    @BeforeAll
    static void initMaterials() {
        MaterialTestFixture.ensureInitialized();
    }

    @Test
    void everySingleShapeMatchesExactlyWithoutFallback() {
        Map<Integer, MoldShapes.Recipe> table = MoldShapes.recipes();
        assertFalse(table.isEmpty());
        for (Map.Entry<Integer, MoldShapes.Recipe> entry : table.entrySet()) {
            int mask = entry.getKey();
            MoldShapes.CastingPlan plan = MoldShapes.plan(mask);
            assertFalse(plan.isEmpty());
            assertFalse(plan.nuggetFallback(), "mask=" + Integer.toBinaryString(mask));
            assertEquals(List.of(new MoldShapes.Entry(entry.getValue(), 1)), plan.outputs());
            long expectedUnits = entry.getValue().blockSolid()
                    ? 9L * GTValues.U
                    : entry.getValue().itemPrefix().getMaterialWeight();
            assertEquals(expectedUnits, plan.requiredMaterialUnits());
            assertEquals(expectedUnits, MoldShapes.requiredMaterialUnits(mask));
            assertFalse(MoldShapes.isNuggetFallback(mask));
        }
    }

    @Test
    void repeatedMultiCavityPlansMergeCountsAndSumUnits() {
        // Three separated 2x1 bolts (matching issue #355 screenshot)
        int threeBolts = mask("XX...", ".....", "XX...", ".....", "XX...");
        MoldShapes.CastingPlan bolt3 = MoldShapes.plan(threeBolts);
        assertFalse(bolt3.nuggetFallback());
        assertEquals(List.of(entry(MaterialPrefix.bolt, 3)), bolt3.outputs());
        assertEquals(3L * MaterialPrefix.bolt.getMaterialWeight(), bolt3.requiredMaterialUnits());

        // Maximum 6 bolts on a 5x5 grid
        int sixBolts = mask("XX.XX", ".....", "XX.XX", ".....", "XX.XX");
        assertEquals(
                List.of(entry(MaterialPrefix.bolt, 6)),
                MoldShapes.plan(sixBolts).outputs());
        assertEquals(6L * MaterialPrefix.bolt.getMaterialWeight(), MoldShapes.requiredMaterialUnits(sixBolts));

        // Four 2x2 chunks
        int fourChunks = mask("XX.XX", "XX.XX", ".....", "XX.XX", "XX.XX");
        assertEquals(
                List.of(entry(MaterialPrefix.chunkGt, 4)),
                MoldShapes.plan(fourChunks).outputs());

        // Three 5x1 sticks
        int threeSticks = mask("XXXXX", ".....", "XXXXX", ".....", "XXXXX");
        assertEquals(
                List.of(entry(MaterialPrefix.stick, 3)),
                MoldShapes.plan(threeSticks).outputs());

        // Dual non-4-connected raw pickaxe heads (left cols 0..1, right mirrored cols 3..4)
        int twoPickaxes = mask(".X.X.", "X...X", "X...X", "X...X", ".X.X.");
        MoldShapes.CastingPlan pick2 = MoldShapes.plan(twoPickaxes);
        assertFalse(pick2.nuggetFallback());
        assertEquals(List.of(entry(MaterialPrefix.toolHeadRawPickaxe, 2)), pick2.outputs());
        assertEquals(2L * MaterialPrefix.toolHeadRawPickaxe.getMaterialWeight(), pick2.requiredMaterialUnits());
    }

    @Test
    void mixedMultiCavityPlansSortDeterministicallyAcrossSymmetries() {
        // Ingot (3x5, 1U) + stick (1x5, U/2)
        int ingotAndStick = mask("XXX.X", "XXX.X", "XXX.X", "XXX.X", "XXX.X");
        assertEquals(
                List.of(entry(MaterialPrefix.ingot, 1), entry(MaterialPrefix.stick, 1)),
                MoldShapes.plan(ingotAndStick).outputs());

        // Ingot (1U) + 2x bolt (U/8 each)
        int ingotAndBolts = mask("XXX.X", "XXX.X", "XXX..", "XXX.X", "XXX.X");
        MoldShapes.CastingPlan ingotBoltsPlan = MoldShapes.plan(ingotAndBolts);
        assertEquals(List.of(entry(MaterialPrefix.ingot, 1), entry(MaterialPrefix.bolt, 2)), ingotBoltsPlan.outputs());
        assertEquals(
                MaterialPrefix.ingot.getMaterialWeight() + 2L * MaterialPrefix.bolt.getMaterialWeight(),
                ingotBoltsPlan.requiredMaterialUnits());

        // Ring (U/4) touching chunkGt (U/4) diagonally only -> equal weight sorts lexicographically
        int ringAndChunk = mask("XXX..", "X.X..", "XXX..", "...XX", "...XX");
        MoldShapes.CastingPlan expectedRingChunk = MoldShapes.plan(ringAndChunk);
        assertFalse(expectedRingChunk.nuggetFallback());
        assertEquals(
                List.of(entry(MaterialPrefix.chunkGt, 1), entry(MaterialPrefix.ring, 1)), expectedRingChunk.outputs());

        // Diagonal stickLong (1U) + 2x chunkGt (U/4 each)
        int stickLongAndChunks = mask("XX..X", "XX.X.", "..X..", ".X.XX", "X..XX");
        MoldShapes.CastingPlan stickChunksPlan = MoldShapes.plan(stickLongAndChunks);
        assertFalse(stickChunksPlan.nuggetFallback());
        assertEquals(
                List.of(entry(MaterialPrefix.stickLong, 1), entry(MaterialPrefix.chunkGt, 2)),
                stickChunksPlan.outputs());

        // All 8 dihedral symmetries yield identical CastingPlan
        for (int candidate : new int[] {ingotAndBolts, ringAndChunk, stickLongAndChunks}) {
            assertSymmetryInvariant(candidate);
        }
    }

    @Test
    void unmatchedIsolatedCellsCombineAsNuggetsWithNamedCavities() {
        // 1x stick (1x5) + 1x1 isolated cell -> stick + nugget
        int stickAndNugget = mask("XXXXX", ".....", "..X..", ".....", ".....");
        MoldShapes.CastingPlan stickNuggetPlan = MoldShapes.plan(stickAndNugget);
        assertFalse(stickNuggetPlan.nuggetFallback());
        assertEquals(
                List.of(entry(MaterialPrefix.stick, 1), entry(MaterialPrefix.nugget, 1)), stickNuggetPlan.outputs());
        assertEquals(MaterialPrefix.stick.getMaterialWeight() + GTValues.U9, stickNuggetPlan.requiredMaterialUnits());
        assertSymmetryInvariant(stickAndNugget);

        // 1x ingot + 2x isolated 1x1 cells -> ingot + 2x nugget
        int ingotAndTwoNuggets = mask("XXX.X", "XXX..", "XXX..", "XXX..", "XXX.X");
        MoldShapes.CastingPlan ingotNuggetsPlan = MoldShapes.plan(ingotAndTwoNuggets);
        assertFalse(ingotNuggetsPlan.nuggetFallback());
        assertEquals(
                List.of(entry(MaterialPrefix.ingot, 1), entry(MaterialPrefix.nugget, 2)), ingotNuggetsPlan.outputs());
        assertEquals(
                MaterialPrefix.ingot.getMaterialWeight() + 2L * GTValues.U9, ingotNuggetsPlan.requiredMaterialUnits());
        assertSymmetryInvariant(ingotAndTwoNuggets);

        // Diagonal stickLong + 1x1 isolated corner -> stickLong + nugget
        int stickLongAndNugget = mask("X...X", ".X...", "..X..", "...X.", "....X");
        MoldShapes.CastingPlan stickLongNuggetPlan = MoldShapes.plan(stickLongAndNugget);
        assertFalse(stickLongNuggetPlan.nuggetFallback());
        assertEquals(
                List.of(entry(MaterialPrefix.stickLong, 1), entry(MaterialPrefix.nugget, 1)),
                stickLongNuggetPlan.outputs());
        assertEquals(
                MaterialPrefix.stickLong.getMaterialWeight() + GTValues.U9,
                stickLongNuggetPlan.requiredMaterialUnits());
        assertSymmetryInvariant(stickLongAndNugget);

        // Non-4-connected toolHeadRawPickaxe + 1x1 isolated cell -> toolHeadRawPickaxe + nugget
        int pickaxeAndNugget = mask(".X...", "X....", "X...X", "X....", ".X...");
        MoldShapes.CastingPlan pickaxeNuggetPlan = MoldShapes.plan(pickaxeAndNugget);
        assertFalse(pickaxeNuggetPlan.nuggetFallback());
        assertEquals(
                List.of(entry(MaterialPrefix.toolHeadRawPickaxe, 1), entry(MaterialPrefix.nugget, 1)),
                pickaxeNuggetPlan.outputs());
        assertEquals(
                MaterialPrefix.toolHeadRawPickaxe.getMaterialWeight() + GTValues.U9,
                pickaxeNuggetPlan.requiredMaterialUnits());
        assertSymmetryInvariant(pickaxeAndNugget);

        // Multi-cavity (2x bolt) + 1x1 isolated cell -> 2x bolt + nugget
        int twoBoltsAndNugget = mask("XX...", ".....", "XX...", ".....", "....X");
        MoldShapes.CastingPlan boltsNuggetPlan = MoldShapes.plan(twoBoltsAndNugget);
        assertFalse(boltsNuggetPlan.nuggetFallback());
        assertEquals(
                List.of(entry(MaterialPrefix.bolt, 2), entry(MaterialPrefix.nugget, 1)), boltsNuggetPlan.outputs());
        assertEquals(
                2L * MaterialPrefix.bolt.getMaterialWeight() + GTValues.U9, boltsNuggetPlan.requiredMaterialUnits());
        assertSymmetryInvariant(twoBoltsAndNugget);
    }

    @Test
    void emptyDirtyHighBitsOrthogonalTouchesAndPartialCavitiesBehaveConsistently() {
        assertEquals(MoldShapes.CastingPlan.EMPTY, MoldShapes.plan(0));
        assertTrue(MoldShapes.plan(0).isEmpty());
        assertEquals(MoldShapes.CastingPlan.EMPTY, MoldShapes.plan(1 << 26));
        assertEquals(0L, MoldShapes.requiredMaterialUnits(1 << 26));
        assertFalse(MoldShapes.isNuggetFallback(1 << 26));

        int bolt = mask("XX...", ".....", ".....", ".....", ".....");
        assertEquals(MoldShapes.plan(bolt), MoldShapes.plan(bolt | (1 << 27)));

        // Two orthogonally touching bolts form a 4-cell L shape -> fallback to 4 nuggets
        int touchingBoltsL = mask("XX...", ".XX..", ".....", ".....", ".....");
        MoldShapes.CastingPlan lPlan = MoldShapes.plan(touchingBoltsL);
        assertTrue(lPlan.nuggetFallback());
        assertEquals(List.of(entry(MaterialPrefix.nugget, 4)), lPlan.outputs());
        assertEquals(4L * GTValues.U9, lPlan.requiredMaterialUnits());

        // Stick orthogonally touching an extra cell merges into one 6-cell component -> 6 nuggets
        int stickTouchingCell = mask("XXXXX", "..X..", ".....", ".....", ".....");
        MoldShapes.CastingPlan mergedStickPlan = MoldShapes.plan(stickTouchingCell);
        assertTrue(mergedStickPlan.nuggetFallback());
        assertEquals(List.of(entry(MaterialPrefix.nugget, 6)), mergedStickPlan.outputs());
        assertEquals(6L * GTValues.U9, mergedStickPlan.requiredMaterialUnits());

        // Crossing X of two stickLongs -> overlapping candidates fall back to 9 nuggets
        int crossingStickLongs = mask("X...X", ".X.X.", "..X..", ".X.X.", "X...X");
        assertTrue(MoldShapes.plan(crossingStickLongs).nuggetFallback());
        assertEquals(9L * GTValues.U9, MoldShapes.requiredMaterialUnits(crossingStickLongs));

        // Overlapping dual raw pickaxe heads sharing tips -> fallback to 8 nuggets
        int overlappingPickaxes = mask(".X...", "X.X..", "X.X..", "X.X..", ".X...");
        assertTrue(MoldShapes.plan(overlappingPickaxes).nuggetFallback());
        assertEquals(8L * GTValues.U9, MoldShapes.requiredMaterialUnits(overlappingPickaxes));
    }

    private static void assertSymmetryInvariant(int shape) {
        MoldShapes.CastingPlan baseline = MoldShapes.plan(shape);
        int cur = shape;
        for (int r = 0; r < 4; r++) {
            assertEquals(baseline, MoldShapes.plan(cur));
            assertEquals(baseline, MoldShapes.plan(mirrorX(cur)));
            cur = rotate90(cur);
        }
    }

    private static MoldShapes.Entry entry(MaterialPrefix prefix, int count) {
        return new MoldShapes.Entry(new MoldShapes.Recipe(prefix, false), count);
    }

    /** Row = x (0..4), column = z (0..4), matching bit = x * 5 + z. */
    private static int mask(String... rows) {
        assertEquals(5, rows.length);
        int bits = 0;
        for (int x = 0; x < 5; x++) {
            assertEquals(5, rows[x].length());
            for (int z = 0; z < 5; z++) {
                if (rows[x].charAt(z) == 'X') bits |= 1 << (x * 5 + z);
            }
        }
        return bits;
    }

    private static int rotate90(int mask) {
        int out = 0;
        for (int x = 0; x < 5; x++) {
            for (int z = 0; z < 5; z++) {
                if ((mask & (1 << (x * 5 + z))) != 0) out |= 1 << (z * 5 + (4 - x));
            }
        }
        return out;
    }

    private static int mirrorX(int mask) {
        int out = 0;
        for (int x = 0; x < 5; x++) {
            for (int z = 0; z < 5; z++) {
                if ((mask & (1 << (x * 5 + z))) != 0) out |= 1 << ((4 - x) * 5 + z);
            }
        }
        return out;
    }
}

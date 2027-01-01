package gregtech.compat.dynamic.crafting.families;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.compat.dynamic.CycleSpec;
import gregtech.compat.dynamic.FocusQuery;
import gregtech.compat.dynamic.crafting.SlotSpec;
import gregtech.compat.dynamic.crafting.TransferPolicy;
import gregtech.content.recipe.WireRecipePatterns;
import gregtech.testjunit.VanillaTestBootstrap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Pure spec-planning and sample-balancing unit tests for {@link WireSizeCraftingFamily}. */
final class WireSizeCraftingFamilyTest {
    @BeforeAll
    static void initBootstrap() {
        VanillaTestBootstrap.ensureBootstrapped();
    }

    private static Item[] fullFamilyItems() {
        return new Item[] {
            Items.COPPER_INGOT,
            Items.IRON_INGOT,
            Items.GOLD_INGOT,
            Items.DIAMOND,
            Items.EMERALD,
            Items.LAPIS_LAZULI,
            Items.REDSTONE,
            Items.COAL,
            Items.CHARCOAL,
            Items.QUARTZ,
            Items.AMETHYST_SHARD,
            Items.NETHERITE_INGOT,
            Items.FLINT,
            Items.CLAY_BALL,
            Items.BRICK,
            Items.NETHER_BRICK
        };
    }

    @Test
    void splitToOneSpecIsDeterministicForSingleLargerSizeAndCycledForMultiple() {
        assertNull(WireSizeCraftingFamily.splitToOneSpec("test", Map.of(1, Items.COPPER_INGOT)));

        var singleLarger =
                WireSizeCraftingFamily.splitToOneSpec("test", Map.of(1, Items.COPPER_INGOT, 2, Items.IRON_INGOT));
        assertNotNull(singleLarger);
        assertEquals(TransferPolicy.FULL_CRAFTING_AND_PATTERN, singleLarger.transferPolicy());
        assertNull(singleLarger.cycle());
        assertEquals(WireSizeCraftingFamily.SPLIT_SUMMARY_ID, singleLarger.requiredStaticSummaryId());
        var singleInput =
                assertInstanceOf(SlotSpec.Exact.class, singleLarger.inputs().get(0));
        assertEquals(Items.IRON_INGOT, singleInput.stack().getItem());
        assertEquals(Items.COPPER_INGOT, singleLarger.output().getItem());
        assertEquals(2, singleLarger.output().getCount());

        var multiLarger = WireSizeCraftingFamily.splitToOneSpec(
                "test", Map.of(1, Items.COPPER_INGOT, 2, Items.IRON_INGOT, 4, Items.GOLD_INGOT, 8, Items.DIAMOND));
        assertNotNull(multiLarger);
        assertEquals(TransferPolicy.DISPLAY_ONLY, multiLarger.transferPolicy());
        assertFalse(multiLarger.effectiveSupportsRecipeTree());
        assertInstanceOf(SlotSpec.Cycled.class, multiLarger.inputs().get(0));
        var cycle = assertInstanceOf(CycleSpec.CorrelatedFrames.class, multiLarger.cycle());
        assertEquals(3, cycle.frameCount());
        assertEquals(2, cycle.frames().get(0).output().getCount());
        assertEquals(4, cycle.frames().get(1).output().getCount());
        assertEquals(8, cycle.frames().get(2).output().getCount());
    }

    @Test
    void mergeToTargetSpecIsDeterministicForUniquePartitionAndCycledForMultiple() {
        Map<Integer, Item> sizes = Map.of(1, Items.COPPER_INGOT, 2, Items.IRON_INGOT, 4, Items.GOLD_INGOT);

        var twoX = WireSizeCraftingFamily.mergeToTargetSpec("test", sizes, 2);
        assertNotNull(twoX);
        assertEquals(TransferPolicy.FULL_CRAFTING_AND_PATTERN, twoX.transferPolicy());
        assertNull(twoX.cycle());
        assertEquals(2, twoX.inputs().size());
        assertEquals(Items.IRON_INGOT, twoX.output().getItem());
        assertEquals(WireSizeCraftingFamily.MERGE_SUMMARY_ID, twoX.requiredStaticSummaryId());

        var fourX = WireSizeCraftingFamily.mergeToTargetSpec("test", sizes, 4);
        assertNotNull(fourX);
        assertEquals(TransferPolicy.DISPLAY_ONLY, fourX.transferPolicy());
        assertEquals(4, fourX.inputs().size());
        var cycle = assertInstanceOf(CycleSpec.CorrelatedFrames.class, fourX.cycle());
        assertEquals(3, cycle.frameCount());
        // Shortest partition ([2x, 2x]) is ordered first, padded with empty trailing slots.
        assertEquals(Items.IRON_INGOT, cycle.frames().get(0).inputAt(0).getItem());
        assertEquals(Items.IRON_INGOT, cycle.frames().get(0).inputAt(1).getItem());
        assertTrue(cycle.frames().get(0).inputAt(2).isEmpty());
        assertTrue(cycle.frames().get(0).inputAt(3).isEmpty());
    }

    @Test
    void mergeFromBaseSpecBalancesOpeningSweepAndKeepsUniqueMergeTransferable() {
        Item[] familyItems = fullFamilyItems();
        var sizes = new LinkedHashMap<Integer, Item>();
        for (int size = 1; size <= 16; size++) {
            sizes.put(size, familyItems[size - 1]);
        }

        var from15 = WireSizeCraftingFamily.mergeFromBaseSpec("test", sizes, 15);
        assertNotNull(from15);
        assertEquals(TransferPolicy.FULL_CRAFTING_AND_PATTERN, from15.transferPolicy());
        assertFalse(from15.exposeInOutputIndex());
        assertEquals(WireSizeCraftingFamily.MERGE_SUMMARY_ID, from15.requiredStaticSummaryId());
        assertEquals(familyItems[15], from15.output().getItem());

        var from1 = WireSizeCraftingFamily.mergeFromBaseSpec("test", sizes, 1);
        assertNotNull(from1);
        assertEquals(TransferPolicy.DISPLAY_ONLY, from1.transferPolicy());
        assertFalse(from1.exposeInOutputIndex());
        var pinnedBase = assertInstanceOf(SlotSpec.Exact.class, from1.inputs().get(0));
        assertEquals(familyItems[0], pinnedBase.stack().getItem());
        var cycle = assertInstanceOf(CycleSpec.CorrelatedFrames.class, from1.cycle());
        assertTrue(cycle.frameCount() >= 15 && cycle.frameCount() <= 60);

        var openingOutputs = new HashSet<Item>();
        for (int i = 0; i < 15; i++) {
            openingOutputs.add(cycle.frames().get(i).output().getItem());
        }
        assertEquals(15, openingOutputs.size(), "first 15 frames must cover every target size 2x..16x");
    }

    @Test
    void selectBalancedSamplesCapsEachTargetBucketAndRoundRobinsShortestFirst() {
        List<WireRecipePatterns.MergeSample> bucketA = List.of(
                new WireRecipePatterns.MergeSample(new int[] {1, 1, 1, 1, 1}, 5),
                new WireRecipePatterns.MergeSample(new int[] {1, 4}, 5),
                new WireRecipePatterns.MergeSample(new int[] {1, 2, 2}, 5),
                new WireRecipePatterns.MergeSample(new int[] {1, 1, 3}, 5),
                new WireRecipePatterns.MergeSample(new int[] {1, 1, 1, 2}, 5));
        List<WireRecipePatterns.MergeSample> bucketB = List.of(new WireRecipePatterns.MergeSample(new int[] {1, 1}, 2));

        var selected = WireSizeCraftingFamily.selectBalancedSamples(List.of(bucketA, bucketB));
        // bucketA capped at 4 (dropping the 5-slot entry), bucketB keeps 1 -> total 5.
        assertEquals(5, selected.size());
        // Opening sweep picks shortest from bucketA (2 slots) then bucketB (2 slots).
        assertEquals(5, selected.get(0).outputSize());
        assertEquals(2, selected.get(0).inputs().length);
        assertEquals(2, selected.get(1).outputSize());
        // Remaining entries come from bucketA in non-decreasing slot-count order and exclude the 5-slot entry.
        assertTrue(selected.stream().allMatch(s -> s.inputs().length <= 4));
    }

    @Test
    void emptyFocusAndNullManagerYieldEmptyLookups() {
        var family = new WireSizeCraftingFamily();
        assertTrue(family.staticEmiSpecs(null).isEmpty());
        assertTrue(family.lookup(FocusQuery.empty(FocusQuery.Role.OUTPUT), null).isEmpty());
        assertTrue(family.lookup(FocusQuery.empty(FocusQuery.Role.INPUT), null).isEmpty());
        assertFalse(family.hidesNativeRecipe(gregtech.content.recipe.WireSizeRules.MERGE_RECIPE_ID, null));
        assertFalse(family.hidesNativeRecipe(gregtech.content.recipe.WireSizeRules.SPLIT_RECIPE_ID, null));
    }
}

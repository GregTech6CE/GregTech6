package gregtech.compat.emi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mockStatic;

import gregtech.bridge.platform.Mc;
import gregtech.bridge.stack.StackData;
import gregtech.compat.common.dynamic.CraftingDisplaySpec;
import gregtech.compat.common.dynamic.CycleSpec;
import gregtech.compat.common.dynamic.DynamicLookupRegistry;
import gregtech.compat.common.dynamic.GridShape;
import gregtech.compat.common.dynamic.SlotSpec;
import gregtech.compat.common.dynamic.TransferPolicy;
import java.util.List;
import java.util.Set;
import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.common.util.flag.FeatureFlagLoader;
*///?} else {
import net.minecraftforge.network.NetworkHooks;
//?}

/**
 * Behavioral unit tests for EMI crafting adapter helpers, transfer slot alignment, GuideBook
 * backing recipes, and dynamic batch fault isolation without requiring the EMI runtime jar.
 */
final class UnifiedCraftingEmiAdapterTest {
    private static volatile boolean bootstrapped;

    private record FakeEmiRow(ResourceLocation id, String familyId, boolean staticSummary) {}

    @BeforeAll
    static void initBootstrap() {
        if (bootstrapped) {
            return;
        }
        synchronized (UnifiedCraftingEmiAdapterTest.class) {
            if (bootstrapped) {
                return;
            }
            SharedConstants.tryDetectVersion();
//? if >=1.21.1 {
            /*try (var ignored = mockStatic(FeatureFlagLoader.class)) {
                Bootstrap.bootStrap();
            }
*///?} else {
            try (var ignored = mockStatic(NetworkHooks.class)) {
                Bootstrap.bootStrap();
            }
//?}
            bootstrapped = true;
        }
    }

    @Test
    void nativeTagDisplayMustMatchTheArbitratedItemsRegardlessOfOrder() {
        var iron = new ItemStack(Items.IRON_INGOT);
        var gold = new ItemStack(Items.GOLD_INGOT);
        var slot = new SlotSpec.Tag(ItemTags.create(Mc.gregtechId("test/ingots")), List.of(iron, gold), false);
        var candidates = slot.displayStacks();
        assertTrue(EmiDynamicSupport.sameTagCandidates(candidates, List.of(gold.copy(), iron.copy()), s -> s));
        assertFalse(EmiDynamicSupport.sameTagCandidates(candidates, List.of(iron, gold, new ItemStack(Items.STICK)), s -> s));
        assertFalse(EmiDynamicSupport.sameTagCandidates(candidates, List.of(iron, iron), s -> s));
        assertFalse(EmiDynamicSupport.sameTagCandidates(candidates, List.of(iron, gold.copyWithCount(2)), s -> s));
        var named = gold.copy();
        StackData.putString(named, "sample", "different");
        assertFalse(EmiDynamicSupport.sameTagCandidates(candidates, List.of(iron, named), s -> s));
    }

    @Test
    void displayOnlyBackingBlocksPatternEncodingAndDynamicOutputsNeverExposeIndexCandidates() {
        var iron = new ItemStack(Items.IRON_INGOT);
        var gold = new ItemStack(Items.GOLD_INGOT);
        var ironSword = new ItemStack(Items.IRON_SWORD);
        var goldSword = new ItemStack(Items.GOLDEN_SWORD);
        var diamondSword = new ItemStack(Items.DIAMOND_SWORD);

        var cycle = new CycleSpec.CorrelatedFrames(
                List.of(
                        new CycleSpec.CorrelatedFrames.Frame(List.of(iron), ironSword),
                        new CycleSpec.CorrelatedFrames.Frame(List.of(gold), goldSword)));
        var summarySpec = new CraftingDisplaySpec(
                Mc.gregtechId("/test/drill_summary"),
                "electric_tools",
                GridShape.shapeless(1),
                List.of(new SlotSpec.Cycled(0, List.of(iron, gold), false)),
                ironSword,
                List.of(ironSword, goldSword, diamondSword),
                TransferPolicy.DISPLAY_ONLY,
                false,
                true,
                cycle,
                null);

        // Dynamic focus summary exposes only the single representative output, never all indexed candidates.
        var dynamicOutputs = EmiDynamicSupport.exposedOutputStacks(summarySpec, false);
        assertEquals(1, dynamicOutputs.size());
        assertTrue(dynamicOutputs.get(0).is(Items.IRON_SWORD));

        // Static summary keeps its explicit index outputs for fallback R lookup.
        var staticOutputs = EmiDynamicSupport.exposedOutputStacks(summarySpec, true);
        assertEquals(3, staticOutputs.size());

        // DISPLAY_ONLY backing returns a non-null marker recipe that fails canCraftInDimensions(3, 3)
        // so AE2's EmiEncodePatternHandler rejects it instead of falling back to a processing pattern.
        var backing = EmiDynamicSupport.resolveBackingFor(summarySpec);
        assertNotNull(backing);
        assertFalse(backing.recipe().canCraftInDimensions(3, 3));
        assertFalse(backing.recipe().canCraftInDimensions(2, 2));

        // Non-BoM summaries never attach EMI recipeContext and are rejected by DynamicFillTransferHandler.
        assertFalse(EmiDynamicSupport.shouldAttachRecipeContext(summarySpec, false));
        assertFalse(EmiDynamicSupport.shouldAttachRecipeContext(summarySpec, true));
        assertFalse(EmiDynamicSupport.supportsDynamicFillSpec(summarySpec));
    }

    @Test
    void exactCraftingBackingProducesCraftableVanillaRecipeAndAligns2x2ShapedGrid() {
        var iron = new ItemStack(Items.IRON_INGOT);
        var stick = new ItemStack(Items.STICK);
        var sword = new ItemStack(Items.IRON_SWORD);
        var exactSpec = new CraftingDisplaySpec(
                Mc.gregtechId("/test/exact_2x2"),
                "manual_tools",
                GridShape.shaped(2, 2),
                GridShape.toNineGrid(
                        2,
                        2,
                        List.of(SlotSpec.Exact.of(iron), SlotSpec.EMPTY, SlotSpec.EMPTY, SlotSpec.Exact.of(stick)),
                        SlotSpec.EMPTY),
                sword,
                List.of(),
                TransferPolicy.FULL_CRAFTING_AND_PATTERN,
                false,
                true,
                null,
                null);

        var backing = EmiDynamicSupport.resolveBackingFor(exactSpec);
        assertNotNull(backing);
        var shaped = assertInstanceOf(ShapedRecipe.class, backing.recipe());
        assertTrue(shaped.canCraftInDimensions(2, 2));
        assertTrue(shaped.canCraftInDimensions(3, 3));
        assertEquals(4, shaped.getIngredients().size());
        assertTrue(shaped.getIngredients().get(0).test(iron));
        assertTrue(shaped.getIngredients().get(3).test(stick));

        assertTrue(EmiDynamicSupport.supportsDynamicFillSpec(exactSpec));
        assertFalse(EmiDynamicSupport.shouldAttachRecipeContext(exactSpec, false));

        // 2x2 shaped recipes pad the 4 player crafting slots to 9 row-major slots matching EMI's layout.
        var aligned = EmiDynamicSupport.alignCraftingSlots(2, false, List.of("s1", "s2", "s3", "s4"));
        assertEquals(9, aligned.size());
        assertEquals("s1", aligned.get(0));
        assertEquals("s2", aligned.get(1));
        assertNull(aligned.get(2));
        assertEquals("s3", aligned.get(3));
        assertEquals("s4", aligned.get(4));
        assertNull(aligned.get(5));
        assertNull(aligned.get(8));

        // 2x2 shapeless recipes keep their compact 4 slots untouched.
        assertEquals(
                List.of("s1", "s2", "s3", "s4"),
                EmiDynamicSupport.alignCraftingSlots(2, true, List.of("s1", "s2", "s3", "s4")));
    }

    @Test
    void guideBookBackingExposesBookAndRockShapelessIngredientsForPatternEncoding() {
        var rocks = List.of(new ItemStack(Items.COBBLESTONE), new ItemStack(Items.FLINT));
        var output = new ItemStack(Items.BOOK);
        var entry = EmiDynamicSupport.guideBookBacking(rocks, output);

        var shapeless = assertInstanceOf(ShapelessRecipe.class, entry.recipe());
        assertTrue(shapeless.canCraftInDimensions(2, 2));
        assertTrue(shapeless.canCraftInDimensions(3, 3));
        assertEquals(2, shapeless.getIngredients().size());
        assertTrue(shapeless.getIngredients().get(0).test(new ItemStack(Items.BOOK)));
        assertTrue(shapeless.getIngredients().get(1).test(new ItemStack(Items.COBBLESTONE)));
        assertTrue(shapeless.getIngredients().get(1).test(new ItemStack(Items.FLINT)));
    }

    @Test
    void applyCraftingBatchKeepsStaticSummariesWhenConstructionThrowsAndReplacesOnlySucceededFamilies() {
        var staticManual = new FakeEmiRow(Mc.gregtechId("/manual/summary"), "manual_tools", true);
        var staticElectric = new FakeEmiRow(Mc.gregtechId("/electric/summary"), "electric_tools", true);
        var unrelated = new FakeEmiRow(Mc.gregtechId("/vanilla/other"), "other", false);
        var current = List.of(unrelated, staticManual, staticElectric);

        var brokenSpec = new CraftingDisplaySpec(
                Mc.gregtechId("/manual/broken"),
                "manual_tools",
                GridShape.shapeless(1),
                List.of(SlotSpec.Exact.of(new ItemStack(Items.IRON_INGOT))),
                new ItemStack(Items.IRON_SWORD),
                List.of(),
                TransferPolicy.FULL_CRAFTING_AND_PATTERN,
                false,
                true,
                null,
                null);
        var okSpec = new CraftingDisplaySpec(
                Mc.gregtechId("/electric/exact"),
                "electric_tools",
                GridShape.shapeless(1),
                List.of(SlotSpec.Exact.of(new ItemStack(Items.IRON_INGOT))),
                new ItemStack(Items.IRON_PICKAXE),
                List.of(),
                TransferPolicy.FULL_CRAFTING_AND_PATTERN,
                false,
                true,
                null,
                null);

        // If every spec throws during construction, all static summaries stay intact.
        var allFailBatch = new DynamicLookupRegistry.CraftingLookupBatch(
                List.of(brokenSpec), Set.of("manual_tools"));
        List<FakeEmiRow> allFailResult = EmiDynamicSupport.applyCraftingBatch(
                current,
                allFailBatch,
                FakeEmiRow::staticSummary,
                FakeEmiRow::familyId,
                FakeEmiRow::id,
                spec -> {
                    throw new IllegalStateException("simulated construction error");
                },
                (spec, failure) -> {});
        assertSame(current, allFailResult);

        // If manual_tools fails while electric_tools succeeds, only electric_tools' summary is replaced.
        var partialBatch = new DynamicLookupRegistry.CraftingLookupBatch(
                List.of(brokenSpec, okSpec), Set.of("manual_tools", "electric_tools"));
        var builtElectric = new FakeEmiRow(okSpec.id(), okSpec.familyId(), false);
        List<FakeEmiRow> partialResult = EmiDynamicSupport.applyCraftingBatch(
                current,
                partialBatch,
                FakeEmiRow::staticSummary,
                FakeEmiRow::familyId,
                FakeEmiRow::id,
                spec -> {
                    if (spec == brokenSpec) {
                        throw new IllegalStateException("manual failure");
                    }
                    return builtElectric;
                },
                (spec, failure) -> {});
        assertEquals(List.of(unrelated, staticManual, builtElectric), partialResult);
    }

    @Test
    void mergeUniqueRecipesPreservesOrderAndDeduplicatesByIdentityAndId() {
        var first = new FakeEmiRow(Mc.gregtechId("/test/first"), "f", false);
        var noId = new FakeEmiRow(null, "f", false);
        var duplicateId = new FakeEmiRow(Mc.gregtechId("/test/first"), "f", false);
        var second = new FakeEmiRow(Mc.gregtechId("/test/second"), "f", false);
        var secondNoId = new FakeEmiRow(null, "f", false);

        var base = List.of(first, noId);
        assertSame(base, EmiDynamicSupport.mergeUniqueRecipes(base, List.of(), FakeEmiRow::id));
        assertSame(base, EmiDynamicSupport.mergeUniqueRecipes(base, List.of(first, noId, duplicateId), FakeEmiRow::id));
        assertEquals(
                List.of(first, noId, second, secondNoId),
                EmiDynamicSupport.mergeUniqueRecipes(
                        base, List.of(first, duplicateId, second, noId, secondNoId), FakeEmiRow::id));
    }

    @Test
    void applyCraftingBatchRespectsFilteredStaticTemplatesAndNeverResurrectsFilteredWireModes() {
        var splitSummaryId = gregtech.compat.common.dynamic.families.WireSizeRecipeFamily.SPLIT_SUMMARY_ID;
        var mergeSummaryId = gregtech.compat.common.dynamic.families.WireSizeRecipeFamily.MERGE_SUMMARY_ID;
        var splitSummary = new FakeEmiRow(splitSummaryId, "wire_size", true);
        var mergeSummary = new FakeEmiRow(mergeSummaryId, "wire_size", true);
        var unrelated = new FakeEmiRow(Mc.gregtechId("/vanilla/other"), "other", false);

        var splitDynamic = new CraftingDisplaySpec(
                Mc.gregtechId("/wire_split_u/copper/8"),
                "wire_size",
                GridShape.shapeless(1),
                List.of(SlotSpec.Exact.of(new ItemStack(Items.COPPER_INGOT))),
                new ItemStack(Items.COPPER_INGOT, 8),
                List.of(),
                TransferPolicy.FULL_CRAFTING_AND_PATTERN,
                false,
                false,
                null,
                null,
                splitSummaryId);
        var mergeDynamic = new CraftingDisplaySpec(
                Mc.gregtechId("/wire_merge_u/copper/8"),
                "wire_size",
                GridShape.shapeless(2),
                List.of(
                        SlotSpec.Exact.of(new ItemStack(Items.COPPER_INGOT)),
                        SlotSpec.Exact.of(new ItemStack(Items.COPPER_INGOT))),
                new ItemStack(Items.COPPER_BLOCK),
                List.of(),
                TransferPolicy.FULL_CRAFTING_AND_PATTERN,
                false,
                false,
                null,
                null,
                mergeSummaryId);
        var batch = new DynamicLookupRegistry.CraftingLookupBatch(
                List.of(splitDynamic, mergeDynamic), Set.of("wire_size"));

        // Filtered EMI state with only merge summary surviving: split must not be resurrected.
        List<FakeEmiRow> mergeOnly = EmiDynamicSupport.applyCraftingBatch(
                List.of(unrelated, mergeSummary),
                batch,
                FakeEmiRow::staticSummary,
                FakeEmiRow::familyId,
                FakeEmiRow::id,
                spec -> new FakeEmiRow(spec.id(), spec.familyId(), false),
                (spec, failure) -> {});
        assertEquals(
                List.of(unrelated.id(), mergeDynamic.id()),
                mergeOnly.stream().map(FakeEmiRow::id).toList());

        // Filtered EMI state with empty list: neither template is resurrected.
        List<FakeEmiRow> emptyInput = List.of();
        List<FakeEmiRow> emptyOut = EmiDynamicSupport.applyCraftingBatch(
                emptyInput,
                batch,
                FakeEmiRow::staticSummary,
                FakeEmiRow::familyId,
                FakeEmiRow::id,
                spec -> new FakeEmiRow(spec.id(), spec.familyId(), false),
                (spec, failure) -> {});
        assertSame(emptyInput, emptyOut);

        // Both templates surviving: both expand and replace their respective summaries.
        List<FakeEmiRow> bothOut = EmiDynamicSupport.applyCraftingBatch(
                List.of(splitSummary, mergeSummary),
                batch,
                FakeEmiRow::staticSummary,
                FakeEmiRow::familyId,
                FakeEmiRow::id,
                spec -> new FakeEmiRow(spec.id(), spec.familyId(), false),
                (spec, failure) -> {});
        assertEquals(
                List.of(splitDynamic.id(), mergeDynamic.id()),
                bothOut.stream().map(FakeEmiRow::id).toList());
    }

    @Test
    void blockedVanillaToolRecipeGuardsNamespaceCategoryAndVanillaOutputs() {
        var emiAnvil = ResourceLocation.fromNamespaceAndPath("emi", "/anvil/repairing/material/test");
        var emiGrind = ResourceLocation.fromNamespaceAndPath("emi", "/grindstone/repairing/test");
        var gtId = Mc.gregtechId("test/tool");
        var vanillaPick = new ItemStack(Items.IRON_PICKAXE);

        assertFalse(EmiDynamicSupport.isBlockedVanillaToolRecipe(null, false, true, false, List.of(vanillaPick)));
        assertFalse(EmiDynamicSupport.isBlockedVanillaToolRecipe(gtId, false, true, false, List.of(vanillaPick)));
        assertFalse(EmiDynamicSupport.isBlockedVanillaToolRecipe(emiAnvil, false, false, false, List.of(vanillaPick)));
        assertFalse(EmiDynamicSupport.isBlockedVanillaToolRecipe(emiAnvil, false, true, false, List.of(vanillaPick)));
        assertFalse(EmiDynamicSupport.isBlockedVanillaToolRecipe(emiGrind, false, false, true, List.of(vanillaPick)));
        assertFalse(
                EmiDynamicSupport.isBlockedVanillaToolRecipe(emiGrind, false, false, true, List.of(ItemStack.EMPTY)));
    }

    @Test
    void fittedBoundsAndMouseUnscalingStayConsistentAcrossScales() {
        var scaled = EmiDynamicSupport.scaleBounds(10, 20, 18, 18, 0.5f, 4.0f);
        assertEquals(new EmiDynamicSupport.FittedBounds(9, 10, 9, 9), scaled);
        assertEquals(10, EmiDynamicSupport.unscaleMouseX(9, 0.5f, 4.0f));
        assertEquals(20, EmiDynamicSupport.unscaleMouseY(10, 0.5f));

        // Non-positive scale degrades defensively without NaN/Infinity.
        assertEquals(
                new EmiDynamicSupport.FittedBounds(10, 20, 18, 18),
                EmiDynamicSupport.scaleBounds(10, 20, 18, 18, 0f, 4.0f));
        assertEquals(15, EmiDynamicSupport.unscaleMouseX(15, 0f, 4.0f));
        assertEquals(25, EmiDynamicSupport.unscaleMouseY(25, -1f));
    }

    @Test
    void distinctCandidatesBadgeAndAcceptsTooltipRulesPreserveDistinctItemDataAndSuppressSingleOptionNoise() {
        var copperTool = new ItemStack(Items.IRON_PICKAXE);
        StackData.putString(copperTool, "head", "Copper");
        var copperToolDuplicate = new ItemStack(Items.IRON_PICKAXE);
        StackData.putString(copperToolDuplicate, "head", "Copper");
        var steelTool = new ItemStack(Items.IRON_PICKAXE);
        StackData.putString(steelTool, "head", "Steel");
        var steelToolCount2 = new ItemStack(Items.IRON_PICKAXE, 2);
        StackData.putString(steelToolCount2, "head", "Steel");

        // Same Item with different NBT/DataComponents (like GTToolItem / ElectricToolItem variants
        // that share a coarse EMI default Comparison) must stay distinct, while identical data+count
        // frames collapse cleanly.
        var distinct = EmiDynamicSupport.distinctNonEmpty(
                List.of(ItemStack.EMPTY, copperTool, copperToolDuplicate, steelTool, steelToolCount2),
                ItemStack::isEmpty,
                s -> EmiDynamicSupport.itemVisualKey(s, s.getCount()));
        assertEquals(3, distinct.size());
        assertEquals("Copper", StackData.getString(distinct.get(0), "head", ""));
        assertEquals("Steel", StackData.getString(distinct.get(1), "head", ""));
        assertEquals(1, distinct.get(1).getCount());
        assertEquals(2, distinct.get(2).getCount());

        // Constant frames across many entries collapse to 1 and suppress badge + accepts header.
        var constant = EmiDynamicSupport.distinctNonEmpty(
                List.of(new ItemStack(Items.STICK), new ItemStack(Items.STICK), ItemStack.EMPTY),
                ItemStack::isEmpty,
                s -> EmiDynamicSupport.itemVisualKey(s, s.getCount()));
        assertEquals(1, constant.size());

        assertFalse(EmiDynamicSupport.shouldShowCyclingBadge(0));
        assertFalse(EmiDynamicSupport.shouldShowCyclingBadge(constant.size()));
        assertTrue(EmiDynamicSupport.shouldShowCyclingBadge(distinct.size()));

        assertFalse(EmiDynamicSupport.shouldShowAcceptsTooltip(true, constant.size()));
        assertFalse(EmiDynamicSupport.shouldShowAcceptsTooltip(false, distinct.size()));
        assertTrue(EmiDynamicSupport.shouldShowAcceptsTooltip(true, distinct.size()));
    }

    @Test
    void groupedVesselCyclingRotatesAcrossShapesBeforeAdvancingMaterials() {
        var groups = EmiDynamicSupport.groupByKey(
                List.of("bowl:wood", "bowl:clay", "jug:clay", "bucket:oak", "bucket:birch"),
                s -> s.substring(0, s.indexOf(':')));
        assertEquals(3, groups.size());
        assertEquals(List.of("bowl:wood", "bowl:clay"), groups.get(0));
        assertEquals(List.of("jug:clay"), groups.get(1));
        assertEquals(List.of("bucket:oak", "bucket:birch"), groups.get(2));

        // Round 0 (steps 0..2): first member of each shape group.
        assertEquals("bowl:wood", EmiDynamicSupport.pickGrouped(groups, 0L));
        assertEquals("jug:clay", EmiDynamicSupport.pickGrouped(groups, 1L));
        assertEquals("bucket:oak", EmiDynamicSupport.pickGrouped(groups, 2L));
        assertEquals(List.of("bowl:wood", "jug:clay", "bucket:oak"), EmiDynamicSupport.currentGroupRound(groups, 0L));

        // Round 1 (steps 3..5): second member of each shape group (wrapping 1-item jug group).
        assertEquals("bowl:clay", EmiDynamicSupport.pickGrouped(groups, 3L));
        assertEquals("jug:clay", EmiDynamicSupport.pickGrouped(groups, 4L));
        assertEquals("bucket:birch", EmiDynamicSupport.pickGrouped(groups, 5L));
        assertEquals(List.of("bowl:clay", "jug:clay", "bucket:birch"), EmiDynamicSupport.currentGroupRound(groups, 4L));

        // Negative step stays valid and non-negative via floorDiv/floorMod.
        assertEquals("bucket:birch", EmiDynamicSupport.pickGrouped(groups, -1L));
    }
}

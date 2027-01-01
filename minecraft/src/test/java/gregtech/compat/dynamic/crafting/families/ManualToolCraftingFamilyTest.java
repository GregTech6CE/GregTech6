package gregtech.compat.dynamic.crafting.families;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.bridge.platform.Mc;
import gregtech.compat.dynamic.CycleSpec;
import gregtech.compat.dynamic.FocusQuery;
import gregtech.compat.dynamic.crafting.GridShape;
import gregtech.compat.dynamic.crafting.SlotSpec;
import gregtech.compat.dynamic.crafting.TransferPolicy;
import gregtech.content.data.MaterialPrefixes;
import gregtech.content.recipe.GTToolRecipes;
import gregtech.content.recipe.ToolAssemblyCatalog.ToolAssemblyInfo;
import gregtech.engine.tool.GTToolType;
import gregtech.testjunit.VanillaTestBootstrap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Registry-free unit tests for {@link ManualToolCraftingFamily} path naming, grid layout projection,
 * summary aggregation, and input-index focus dispatch.
 */
final class ManualToolCraftingFamilyTest {
    private final ManualToolCraftingFamily family = new ManualToolCraftingFamily();

    @BeforeAll
    static void initBootstrap() {
        VanillaTestBootstrap.ensureBootstrapped();
        MaterialPrefixes.bootstrap();
    }

    @Test
    void nativePathFormatsPrimaryAndIndexedVariants() {
        assertEquals("tools/pickaxe", ManualToolCraftingFamily.nativePath("tools/", GTToolType.PICKAXE, 0));
        assertEquals("tools/pickaxe_1", ManualToolCraftingFamily.nativePath("tools/", GTToolType.PICKAXE, 1));
        assertEquals("tool_heads/chisel", ManualToolCraftingFamily.nativePath("tool_heads/", GTToolType.CHISEL, 0));
        assertEquals("tool_heads/chisel_2", ManualToolCraftingFamily.nativePath("tool_heads/", GTToolType.CHISEL, 2));
    }

    @Test
    void shapeAndLayoutExpandShapedPatternsIntoNineCellGridAndKeepAssembliesCompact() {
        var pattern = new GTToolRecipes.Pattern(new String[] {"P ", " S"}, Map.of(), Map.of(), false, false);
        var iron = new ItemStack(Items.IRON_INGOT);
        var stick = new ItemStack(Items.STICK);
        var shapedInfo = new ToolAssemblyInfo(
                GTToolType.AXE, List.of(List.of(iron), List.of(stick)), new ItemStack(Items.IRON_AXE), false, pattern);

        assertEquals(GridShape.shaped(2, 2), ManualToolCraftingFamily.shapeOf(shapedInfo));
        var shapedGrid =
                ManualToolCraftingFamily.layout(shapedInfo, List.of(SlotSpec.Exact.of(iron), SlotSpec.Exact.of(stick)));
        assertEquals(9, shapedGrid.size());
        assertEquals(
                Items.IRON_INGOT,
                assertInstanceOf(SlotSpec.Exact.class, shapedGrid.get(0))
                        .stack()
                        .getItem());
        assertEquals(SlotSpec.EMPTY, shapedGrid.get(1));
        assertEquals(SlotSpec.EMPTY, shapedGrid.get(3));
        assertEquals(
                Items.STICK,
                assertInstanceOf(SlotSpec.Exact.class, shapedGrid.get(4))
                        .stack()
                        .getItem());

        var assemblyInfo = new ToolAssemblyInfo(
                GTToolType.SWORD, List.of(List.of(iron), List.of(stick)), new ItemStack(Items.IRON_SWORD), true, null);
        assertEquals(GridShape.shapeless(2), ManualToolCraftingFamily.shapeOf(assemblyInfo));
        var compact = ManualToolCraftingFamily.layout(
                assemblyInfo, List.of(SlotSpec.Exact.of(iron), SlotSpec.Exact.of(stick)));
        assertEquals(2, compact.size());
    }

    @Test
    void summarySeparatesVaryingCycledSlotsFromSharedSlotsAndDeduplicatesIndexOutputs() {
        var iron = new ItemStack(Items.IRON_INGOT);
        var gold = new ItemStack(Items.GOLD_INGOT);
        var stick = new ItemStack(Items.STICK);
        var bone = new ItemStack(Items.BONE);
        var ironSword = new ItemStack(Items.IRON_SWORD);
        var goldSword = new ItemStack(Items.GOLDEN_SWORD);

        var rowA = new ToolAssemblyInfo(
                GTToolType.SWORD, List.of(List.of(iron), List.of(stick, bone)), ironSword, true, null);
        var rowB = new ToolAssemblyInfo(
                GTToolType.SWORD, List.of(List.of(gold), List.of(stick, bone)), goldSword, true, null);

        var key = new ManualToolCraftingFamily.SummaryKey(GTToolType.SWORD, ManualToolCraftingFamily.Kind.ASSEMBLY, 0);
        var multi = ManualToolCraftingFamily.summary(key, List.of(rowA, rowB));
        assertEquals(Mc.gregtechId("/tool_summary/sword/assembly/0"), multi.id());
        assertEquals(TransferPolicy.DISPLAY_ONLY, multi.transferPolicy());
        assertFalse(multi.allowBomTree());
        assertFalse(multi.effectiveSupportsRecipeTree());
        var cycledHead = assertInstanceOf(SlotSpec.Cycled.class, multi.inputs().get(0));
        assertEquals(0, cycledHead.cycleSlotIndex());
        assertEquals(2, cycledHead.indexStacks().size());
        var sharedHandle =
                assertInstanceOf(SlotSpec.Candidates.class, multi.inputs().get(1));
        assertEquals(2, sharedHandle.stacks().size());
        var cycle = assertInstanceOf(CycleSpec.CorrelatedFrames.class, multi.cycle());
        assertEquals(2, cycle.frameCount());
        assertEquals(2, multi.indexOutputs().size());

        // Single-row group does not synthesize a cycling spec.
        var single = ManualToolCraftingFamily.summary(key, List.of(rowA));
        assertNull(single.cycle());
        assertInstanceOf(SlotSpec.Exact.class, single.inputs().get(0));
    }

    @Test
    void buildInputResultSetsReplaceStaticSummariesWhenPinnedOrSubsetAndAppendsUnpinnedFullSummary() {
        var iron = new ItemStack(Items.IRON_INGOT);
        var gold = new ItemStack(Items.GOLD_INGOT);
        var stick = new ItemStack(Items.STICK);
        var bone = new ItemStack(Items.BONE);
        var rowA = new ToolAssemblyInfo(
                GTToolType.SWORD,
                List.of(List.of(iron), List.of(stick, bone)),
                new ItemStack(Items.IRON_SWORD),
                true,
                null);
        var rowB = new ToolAssemblyInfo(
                GTToolType.SWORD,
                List.of(List.of(gold), List.of(stick, bone)),
                new ItemStack(Items.GOLDEN_SWORD),
                true,
                null);
        var key = new ManualToolCraftingFamily.SummaryKey(GTToolType.SWORD, ManualToolCraftingFamily.Kind.ASSEMBLY, 0);
        var baseSummary = ManualToolCraftingFamily.summary(key, List.of(rowA, rowB));
        var index = new ManualToolCraftingFamily.InputIndex(Map.of(key, baseSummary), Map.of());

        // Focusing a handle candidate in a FullSummary pins that slot to Exact and sets replaceStaticSummaries=true.
        var pinnedResult = ManualToolCraftingFamily.buildInputResult(
                stick, List.of(new ManualToolCraftingFamily.GroupHit.FullSummary(key)), index, null);
        assertTrue(pinnedResult.replaceStaticSummaries());
        assertEquals(1, pinnedResult.specs().size());
        var pinnedHandle = assertInstanceOf(
                SlotSpec.Exact.class, pinnedResult.specs().get(0).inputs().get(1));
        assertEquals(Items.STICK, pinnedHandle.stack().getItem());

        // Focusing an item not matching any candidate slot leaves the FullSummary unpinned and appends.
        var unpinnedResult = ManualToolCraftingFamily.buildInputResult(
                new ItemStack(Items.DIAMOND),
                List.of(new ManualToolCraftingFamily.GroupHit.FullSummary(key)),
                index,
                null);
        assertFalse(unpinnedResult.replaceStaticSummaries());
        assertEquals(1, unpinnedResult.specs().size());

        // SubsetSummary always replaces static summaries with the narrowed group.
        var subsetResult = ManualToolCraftingFamily.buildInputResult(
                iron, List.of(new ManualToolCraftingFamily.GroupHit.SubsetSummary(key, List.of(rowA))), index, null);
        assertTrue(subsetResult.replaceStaticSummaries());
        assertEquals(1, subsetResult.specs().size());
        assertNull(subsetResult.specs().get(0).cycle());
    }

    @Test
    void emptyAndMultiItemFocusesResolveNothingInEitherDirection() {
        assertTrue(family.lookup(FocusQuery.empty(FocusQuery.Role.OUTPUT), null).isEmpty());
        assertTrue(family.lookup(FocusQuery.empty(FocusQuery.Role.INPUT), null).isEmpty());
        assertFalse(
                family.lookup(FocusQuery.empty(FocusQuery.Role.OUTPUT), null).replaceStaticSummaries());
        assertTrue(family.lookup(
                        FocusQuery.inputItems(
                                List.of(new ItemStack(Items.IRON_INGOT), new ItemStack(Items.GOLD_INGOT))),
                        null)
                .isEmpty());
    }
}

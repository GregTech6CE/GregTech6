package gregtech.compat.common.dynamic.families;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.api.material.GTMaterial;
import gregtech.bridge.platform.Mc;
import gregtech.compat.common.dynamic.CraftingDisplaySpec;
import gregtech.compat.common.dynamic.CycleSpec;
import gregtech.compat.common.dynamic.FocusQuery;
import gregtech.compat.common.dynamic.GridShape;
import gregtech.compat.common.dynamic.SlotSpec;
import gregtech.compat.common.dynamic.TransferPolicy;
import gregtech.content.data.MaterialPrefixes;
import gregtech.content.recipe.OriginalHandCraftingRules;
import gregtech.content.recipe.OriginalHandCraftingRules.Entry;
import gregtech.content.recipe.OriginalHandCraftingRules.SlotMatcher;
import gregtech.testjunit.VanillaTestBootstrap;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Registry-free unit tests for {@link OriginalHandCraftingRules},
 * {@link OriginalHandCraftingRecipeFamily}, and {@link ToolFamilySupport}.
 */
final class OriginalHandCraftingRecipeFamilyTest {
    @BeforeAll
    static void initBootstrap() {
        VanillaTestBootstrap.ensureBootstrapped();
        MaterialPrefixes.bootstrap();
    }

    @Test
    void templateIdsAndDisabledMaterialNormalizationEnforceExactBoundaries() {
        ResourceLocation wireId = OriginalHandCraftingRules.templateRecipeId("wire");
        assertEquals(Mc.gregtechId("original_hand_crafting/wire"), wireId);
        assertEquals("wire", OriginalHandCraftingRules.templateIdFromRecipeId(wireId));
        assertNull(OriginalHandCraftingRules.templateIdFromRecipeId(null));
        assertNull(OriginalHandCraftingRules.templateIdFromRecipeId(
                ResourceLocation.fromNamespaceAndPath("minecraft", "original_hand_crafting/wire")));
        assertNull(OriginalHandCraftingRules.templateIdFromRecipeId(Mc.gregtechId("hand/wire")));

        assertTrue(OriginalHandCraftingRules.isElectricToolHeadTemplate("tool_head/chainsaw"));
        assertFalse(OriginalHandCraftingRules.isElectricToolHeadTemplate("wire"));
        assertFalse(OriginalHandCraftingRules.isElectricToolHeadTemplate("raw_tool_heads/tool_head_raw_axe"));
        assertFalse(OriginalHandCraftingRules.isElectricToolHeadTemplate(null));

        Set<String> disabled = OriginalHandCraftingRules.normalizeDisabledMaterials(
                Arrays.asList(" Bronze ", "", "   ", null, "bronze", "STEEL"));
        assertEquals(Set.of("bronze", "steel"), disabled);
        assertTrue(OriginalHandCraftingRules.normalizeDisabledMaterials(null).isEmpty());

        var bronze = new GTMaterial(1, "Bronze", "Bronze", 0xCD7F32);
        var iron = new GTMaterial(2, "Iron", "Iron", 0xCCCCCC);
        assertTrue(OriginalHandCraftingRules.isMaterialDisabled(bronze, disabled));
        assertFalse(OriginalHandCraftingRules.isMaterialDisabled(iron, disabled));
        assertFalse(OriginalHandCraftingRules.isMaterialDisabled(null, disabled));
        assertFalse(OriginalHandCraftingRules.isMaterialDisabled(bronze, Set.of()));
    }

    @Test
    void toolFamilySupportHandlesFocusExtractionSlotConversionAndFocusedSlotPinning() {
        var iron = new ItemStack(Items.IRON_INGOT);
        var gold = new ItemStack(Items.GOLD_INGOT);
        var stick = new ItemStack(Items.STICK);

        assertNull(ToolFamilySupport.singleItemFocus(null));
        assertNull(ToolFamilySupport.singleItemFocus(FocusQuery.empty(FocusQuery.Role.INPUT)));
        assertEquals(
                Items.IRON_INGOT,
                ToolFamilySupport.singleItemFocus(FocusQuery.inputItem(iron)).getItem());
        assertEquals(
                Items.IRON_INGOT,
                ToolFamilySupport.singleItemFocus(FocusQuery.inputItems(List.of(iron, new ItemStack(Items.IRON_INGOT))))
                        .getItem());
        assertNull(ToolFamilySupport.singleItemFocus(FocusQuery.inputItems(List.of(iron, gold))));

        assertEquals(Mc.gregtechId("/test/path"), ToolFamilySupport.syntheticId("test/path"));
        assertEquals(Mc.gregtechId("/test/path"), ToolFamilySupport.syntheticId("/test/path"));

        assertEquals(SlotSpec.EMPTY, ToolFamilySupport.slotOf(List.of(), false));
        assertEquals(SlotSpec.EMPTY, ToolFamilySupport.slotOf(List.of(ItemStack.EMPTY), true));
        var single =
                assertInstanceOf(SlotSpec.Exact.class, ToolFamilySupport.slotOf(List.of(ItemStack.EMPTY, iron), true));
        assertEquals(Items.IRON_INGOT, single.stack().getItem());
        assertTrue(single.returnsRemainder());
        var multi = assertInstanceOf(SlotSpec.Candidates.class, ToolFamilySupport.slotOf(List.of(iron, gold), false));
        assertEquals(2, multi.stacks().size());
        assertFalse(multi.returnsRemainder());

        var spec = new CraftingDisplaySpec(
                Mc.gregtechId("/test/pin"),
                OriginalHandCraftingRecipeFamily.FAMILY_ID,
                GridShape.shapeless(2),
                List.of(
                        new SlotSpec.Candidates(List.of(iron, gold), true),
                        new SlotSpec.Candidates(List.of(stick, iron), false)),
                new ItemStack(Items.IRON_SWORD),
                List.of(),
                TransferPolicy.DISPLAY_ONLY,
                false,
                true,
                null,
                null);

        assertSame(spec, ToolFamilySupport.pinFocusedSlot(spec, ItemStack.EMPTY));
        assertSame(spec, ToolFamilySupport.pinFocusedSlot(spec, new ItemStack(Items.DIAMOND)));
        var pinned = ToolFamilySupport.pinFocusedSlot(spec, gold);
        var pinnedSlot0 = assertInstanceOf(SlotSpec.Exact.class, pinned.inputs().get(0));
        assertEquals(Items.GOLD_INGOT, pinnedSlot0.stack().getItem());
        assertTrue(pinnedSlot0.returnsRemainder());
        assertInstanceOf(SlotSpec.Candidates.class, pinned.inputs().get(1));
        assertNull(ToolFamilySupport.pinCacheKey(iron));
    }

    @Test
    void buildSummarySeparatesVaryingCycledSlotsFromInvariantSlotsAndTracksRequiredSummaryId() {
        var iron = new GTMaterial(1, "Iron", "Iron", 0xCCCCCC);
        var gold = new GTMaterial(2, "Gold", "Gold", 0xFFD700);
        var ironEntry = new Entry(
                Mc.gregtechId("original_hand_crafting/test/iron"),
                "test/iron",
                "test",
                iron,
                2,
                1,
                List.of(new SlotMatcher.ExactItem(Items.IRON_INGOT), new SlotMatcher.ExactItem(Items.STICK)),
                2,
                0,
                false,
                new ItemStack(Items.IRON_SWORD));
        var goldEntry = new Entry(
                Mc.gregtechId("original_hand_crafting/test/gold"),
                "test/gold",
                "test",
                gold,
                2,
                1,
                List.of(new SlotMatcher.ExactItem(Items.GOLD_INGOT), new SlotMatcher.ExactItem(Items.STICK)),
                2,
                0,
                false,
                new ItemStack(Items.GOLDEN_SWORD));

        var requiredId = OriginalHandCraftingRecipeFamily.summaryId("test");
        var multi = OriginalHandCraftingRecipeFamily.buildSummary("test", List.of(ironEntry, goldEntry), requiredId);
        assertNotNull(multi);
        assertEquals(requiredId, multi.id());
        assertEquals(requiredId, multi.requiredStaticSummaryId());
        assertEquals(TransferPolicy.DISPLAY_ONLY, multi.transferPolicy());
        assertFalse(multi.effectiveSupportsRecipeTree());
        assertEquals(GridShape.shaped(2, 1), multi.shape());
        var cycledSlot = assertInstanceOf(SlotSpec.Cycled.class, multi.inputs().get(0));
        assertEquals(0, cycledSlot.cycleSlotIndex());
        assertEquals(2, cycledSlot.indexStacks().size());
        var fixedSlot = assertInstanceOf(SlotSpec.Exact.class, multi.inputs().get(1));
        assertEquals(Items.STICK, fixedSlot.stack().getItem());
        var cycle = assertInstanceOf(CycleSpec.CorrelatedFrames.class, multi.cycle());
        assertEquals(2, cycle.frameCount());
        assertEquals(Items.IRON_SWORD, cycle.frames().get(0).output().getItem());
        assertEquals(Items.GOLDEN_SWORD, cycle.frames().get(1).output().getItem());
        assertEquals(2, multi.indexOutputs().size());

        // Single-entry template produces a non-cycling display-only summary.
        var single = OriginalHandCraftingRecipeFamily.buildSummary("test", List.of(ironEntry), null);
        assertNotNull(single);
        assertNull(single.cycle());
        assertInstanceOf(SlotSpec.Exact.class, single.inputs().get(0));
        assertEquals(1, single.indexOutputs().size());

        // Focused input matching covers ExactItem and multi-item unions.
        assertTrue(OriginalHandCraftingRecipeFamily.matchesFocusedInput(ironEntry, new ItemStack(Items.IRON_INGOT)));
        assertTrue(OriginalHandCraftingRecipeFamily.matchesFocusedInput(ironEntry, new ItemStack(Items.STICK)));
        assertFalse(OriginalHandCraftingRecipeFamily.matchesFocusedInput(ironEntry, new ItemStack(Items.GOLD_INGOT)));

        var unionEntry = new Entry(
                Mc.gregtechId("original_hand_crafting/test/union"),
                "test/union",
                "test_union",
                iron,
                1,
                1,
                List.of(new SlotMatcher.Items(List.of(Items.IRON_INGOT, Items.GOLD_INGOT))),
                1,
                0,
                false,
                new ItemStack(Items.IRON_NUGGET));
        assertTrue(OriginalHandCraftingRecipeFamily.matchesFocusedInput(unionEntry, new ItemStack(Items.GOLD_INGOT)));
        assertFalse(OriginalHandCraftingRecipeFamily.matchesFocusedInput(unionEntry, new ItemStack(Items.DIAMOND)));
    }

    @Test
    void emptyFocusAndNullManagerReturnEmpty() {
        var family = new OriginalHandCraftingRecipeFamily();
        assertTrue(family.staticEmiSpecs(null).isEmpty());
        assertFalse(family.hidesNativeRecipe(OriginalHandCraftingRules.templateRecipeId("wire"), null));
        assertTrue(family.lookup(FocusQuery.empty(FocusQuery.Role.OUTPUT), null).isEmpty());
        assertTrue(family.lookup(FocusQuery.empty(FocusQuery.Role.INPUT), null).isEmpty());
        assertTrue(family.lookup(
                        FocusQuery.inputItems(
                                List.of(new ItemStack(Items.IRON_INGOT), new ItemStack(Items.GOLD_INGOT))),
                        null)
                .isEmpty());
    }
}

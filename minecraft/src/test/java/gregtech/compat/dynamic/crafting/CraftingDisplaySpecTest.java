package gregtech.compat.dynamic.crafting;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.bridge.platform.Mc;
import gregtech.compat.dynamic.CycleSpec;
import gregtech.testjunit.VanillaTestBootstrap;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

final class CraftingDisplaySpecTest {
    @BeforeAll
    static void init() {
        VanillaTestBootstrap.ensureBootstrapped();
    }

    private static CraftingDisplaySpec buildShapeless(TransferPolicy policy, boolean allowBom, boolean exposeOutput) {
        return new CraftingDisplaySpec(
                Mc.gregtechId("test/spec"),
                "test_family",
                GridShape.shapeless(2),
                List.of(
                        SlotSpec.Exact.of(new ItemStack(Items.IRON_INGOT)),
                        new SlotSpec.Exact(new ItemStack(Items.STICK), true)),
                new ItemStack(Items.IRON_SWORD),
                List.of(),
                policy,
                allowBom,
                exposeOutput,
                null,
                null);
    }

    @Test
    void effectiveSupportsRecipeTreeEnforcesAllInvariants() {
        assertTrue(buildShapeless(TransferPolicy.FULL_CRAFTING_AND_PATTERN, true, true)
                .effectiveSupportsRecipeTree());
        assertFalse(buildShapeless(TransferPolicy.FULL_CRAFTING_AND_PATTERN, false, true)
                .effectiveSupportsRecipeTree());
        assertFalse(buildShapeless(TransferPolicy.FULL_CRAFTING_AND_PATTERN, true, false)
                .effectiveSupportsRecipeTree());
        assertFalse(buildShapeless(TransferPolicy.DISPLAY_ONLY, true, true).effectiveSupportsRecipeTree());
    }

    @Test
    void hiddenOutputIndexSuppressesEffectiveIndexOutputsAndDetectsRemainders() {
        var visible = buildShapeless(TransferPolicy.FULL_CRAFTING_AND_PATTERN, true, true);
        assertEquals(1, visible.effectiveIndexOutputs().size());
        assertTrue(visible.effectiveIndexOutputs().get(0).is(Items.IRON_SWORD));
        assertTrue(visible.hasRemainderSlots());

        var hidden = buildShapeless(TransferPolicy.DISPLAY_ONLY, false, false);
        assertTrue(hidden.effectiveIndexOutputs().isEmpty());
    }

    @Test
    void compactValidationRejectsMismatchedGridAndInvalidCycledSlots() {
        // Shaped must carry 9 slots.
        assertThrows(
                IllegalArgumentException.class,
                () -> new CraftingDisplaySpec(
                        Mc.gregtechId("test/bad_shaped"),
                        "test_family",
                        GridShape.shaped(2, 2),
                        List.of(SlotSpec.Exact.of(new ItemStack(Items.IRON_INGOT))),
                        new ItemStack(Items.IRON_INGOT),
                        List.of(),
                        TransferPolicy.FULL_CRAFTING_AND_PATTERN,
                        false,
                        true,
                        null,
                        null));

        // Shapeless must match slotCount.
        assertThrows(
                IllegalArgumentException.class,
                () -> new CraftingDisplaySpec(
                        Mc.gregtechId("test/bad_shapeless"),
                        "test_family",
                        GridShape.shapeless(3),
                        List.of(SlotSpec.Exact.of(new ItemStack(Items.IRON_INGOT))),
                        new ItemStack(Items.IRON_INGOT),
                        List.of(),
                        TransferPolicy.FULL_CRAFTING_AND_PATTERN,
                        false,
                        true,
                        null,
                        null));

        // Cycled slot requires CycleSpec.
        assertThrows(
                IllegalArgumentException.class,
                () -> new CraftingDisplaySpec(
                        Mc.gregtechId("test/missing_cycle"),
                        "test_family",
                        GridShape.shapeless(1),
                        List.of(new SlotSpec.Cycled(0, List.of(new ItemStack(Items.IRON_INGOT)), false)),
                        new ItemStack(Items.IRON_INGOT),
                        List.of(),
                        TransferPolicy.DISPLAY_ONLY,
                        false,
                        true,
                        null,
                        null));

        var cycle = new CycleSpec.CorrelatedFrames(List.of(new CycleSpec.CorrelatedFrames.Frame(
                List.of(new ItemStack(Items.IRON_INGOT)), new ItemStack(Items.IRON_NUGGET))));

        // FULL_CRAFTING_AND_PATTERN rejects Cycled slots.
        assertThrows(
                IllegalArgumentException.class,
                () -> new CraftingDisplaySpec(
                        Mc.gregtechId("test/cycled_pattern"),
                        "test_family",
                        GridShape.shapeless(1),
                        List.of(new SlotSpec.Cycled(0, List.of(new ItemStack(Items.IRON_INGOT)), false)),
                        new ItemStack(Items.IRON_NUGGET),
                        List.of(),
                        TransferPolicy.FULL_CRAFTING_AND_PATTERN,
                        false,
                        true,
                        cycle,
                        null));

        // Out-of-bounds cycleSlotIndex is rejected.
        assertThrows(
                IllegalArgumentException.class,
                () -> new CraftingDisplaySpec(
                        Mc.gregtechId("test/oob_cycle"),
                        "test_family",
                        GridShape.shapeless(1),
                        List.of(new SlotSpec.Cycled(1, List.of(new ItemStack(Items.IRON_INGOT)), false)),
                        new ItemStack(Items.IRON_NUGGET),
                        List.of(),
                        TransferPolicy.DISPLAY_ONLY,
                        false,
                        true,
                        cycle,
                        null));
    }

    @Test
    void withersReplaceSingleFieldWhilePreservingAllMetadata() {
        var summaryId = Mc.gregtechId("/test/summary");
        var otherSummaryId = Mc.gregtechId("/test/summary_other");
        var cycle = new CycleSpec.CorrelatedFrames(List.of(new CycleSpec.CorrelatedFrames.Frame(
                List.of(new ItemStack(Items.IRON_INGOT)), new ItemStack(Items.IRON_NUGGET))));
        RemainderSpec remainder = RemainderSpec.ofBacking(
                SyntheticRecipeFactory.create(buildShapeless(TransferPolicy.FULL_CRAFTING_AND_PATTERN, false, true)));
        var base = new CraftingDisplaySpec(
                Mc.gregtechId("test/wither"),
                "test_family",
                GridShape.shapeless(2),
                List.of(
                        new SlotSpec.Cycled(0, List.of(new ItemStack(Items.IRON_INGOT)), false),
                        new SlotSpec.Candidates(
                                List.of(new ItemStack(Items.STICK), new ItemStack(Items.BLAZE_ROD)), true)),
                new ItemStack(Items.IRON_NUGGET),
                List.of(new ItemStack(Items.IRON_NUGGET)),
                TransferPolicy.DISPLAY_ONLY,
                false,
                true,
                cycle,
                remainder,
                summaryId);

        var narrowedInputs =
                List.<SlotSpec>of(base.inputs().get(0), new SlotSpec.Exact(new ItemStack(Items.STICK), true));
        var withInputs = base.withInputs(narrowedInputs);
        assertEquals(narrowedInputs, withInputs.inputs());
        assertEquals(base.id(), withInputs.id());
        assertEquals(base.familyId(), withInputs.familyId());
        assertEquals(base.shape(), withInputs.shape());
        assertSame(base.cycle(), withInputs.cycle());
        assertSame(base.remainder(), withInputs.remainder());
        assertEquals(summaryId, withInputs.requiredStaticSummaryId());

        assertSame(base, base.withRequiredStaticSummaryId(summaryId));
        var withOtherSummary = base.withRequiredStaticSummaryId(otherSummaryId);
        assertEquals(otherSummaryId, withOtherSummary.requiredStaticSummaryId());
        assertEquals(base.inputs(), withOtherSummary.inputs());
        assertSame(base.cycle(), withOtherSummary.cycle());
        assertSame(base.remainder(), withOtherSummary.remainder());
    }
}

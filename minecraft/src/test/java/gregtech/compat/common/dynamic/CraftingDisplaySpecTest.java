package gregtech.compat.common.dynamic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.bridge.platform.Mc;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

final class CraftingDisplaySpecTest {
    @BeforeAll
    static void init() {
        DynamicTestBootstrap.ensureBootstrapped();
    }

    private static CraftingDisplaySpec buildShapeless(TransferPolicy policy, boolean allowBom, boolean exposeOutput) {
        return new CraftingDisplaySpec(
                Mc.gregtechId("test/spec"),
                "test_family",
                GridShape.shapeless(2),
                List.of(
                        SlotSpec.Exact.of(new ItemStack(Items.IRON_INGOT)),
                        SlotSpec.Exact.withRemainder(new ItemStack(Items.STICK))),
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
        assertFalse(buildShapeless(TransferPolicy.FILL_ONLY_NO_BOM, true, true).effectiveSupportsRecipeTree());
        assertFalse(buildShapeless(TransferPolicy.DISPLAY_ONLY, true, true).effectiveSupportsRecipeTree());
    }

    @Test
    void hiddenOutputIndexSuppressesEffectiveIndexOutputsAndDetectsRemainders() {
        var visible = buildShapeless(TransferPolicy.FULL_CRAFTING_AND_PATTERN, true, true);
        assertEquals(1, visible.effectiveIndexOutputs().size());
        assertTrue(visible.effectiveIndexOutputs().get(0).is(Items.IRON_SWORD));
        assertTrue(visible.hasRemainderSlots());

        var hidden = buildShapeless(TransferPolicy.FILL_ONLY_NO_BOM, false, false);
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

        var cycle = new CycleSpec.CorrelatedFrames(
                CycleSpec.Mode.SEQUENTIAL,
                List.of(new CycleSpec.CorrelatedFrames.Frame(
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
}

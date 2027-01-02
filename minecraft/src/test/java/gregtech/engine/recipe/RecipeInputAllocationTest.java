package gregtech.engine.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import gregtech.engine.fluid.FluidAmount;
import gregtech.testjunit.VanillaTestBootstrap;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** {@link RecipeInputs} assigns overlapping item inputs by availability, not by slot order. */
class RecipeInputAllocationTest {
    @BeforeAll
    static void bootstrap() {
        VanillaTestBootstrap.ensureBootstrapped();
    }

    @Test
    void aDrainedSpecificSlotIsReassigned() {
        var single = new ItemStack(Items.IRON_INGOT, 1);
        var doubled = new ItemStack(Items.IRON_INGOT, 2);
        // The first requirement accepts both slots; the guarded second one only the single stack.
        var recipe = new Recipe(
                        new ItemStack[] {new ItemStack(Items.IRON_INGOT), new ItemStack(Items.IRON_INGOT)},
                        new ItemStack[] {new ItemStack(Items.GOLD_INGOT)},
                        null,
                        null,
                        null,
                        20,
                        16,
                        0)
                .withItemInputGuard(1, stack -> stack.getCount() == 1);
        var remaining = RecipeInputs.consume(recipe, List.of(single, doubled), List.of(), 1);
        assertNotNull(remaining, "the guarded input must keep the slot only it accepts");
        assertEquals(1, remaining.items().get(1).getCount(), "the broad input must spend the doubled stack");
    }

    @Test
    void aReassignedItemDemandStillChecksTheFluidInput() {
        var single = new ItemStack(Items.IRON_INGOT, 1);
        var doubled = new ItemStack(Items.IRON_INGOT, 2);
        // Same drained-slot shape as above, now with a consumable fluid input.
        var recipe = new Recipe(
                        new ItemStack[] {new ItemStack(Items.IRON_INGOT), new ItemStack(Items.IRON_INGOT)},
                        new ItemStack[] {new ItemStack(Items.GOLD_INGOT)},
                        null,
                        new FluidAmount[] {FluidAmount.of(Fluids.WATER, 1000)},
                        null,
                        20,
                        16,
                        0)
                .withItemInputGuard(1, stack -> stack.getCount() == 1);
        assertNull(
                RecipeInputs.consume(recipe, List.of(single, doubled), List.of(), 1),
                "the item re-plan must not let a recipe match without its fluid input");
        var remaining =
                RecipeInputs.consume(recipe, List.of(single, doubled), List.of(FluidAmount.of(Fluids.WATER, 1000)), 1);
        assertNotNull(remaining, "the rescued item demand must match when the fluid is present");
        assertEquals(0, remaining.fluids().get(0).amount(), "the item re-plan must not leave the fluid input unspent");
    }
}

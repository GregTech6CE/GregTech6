package gregtech.gametest;

import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.recipe.DyeProcessingRecipes;
import gregtech.content.registry.GTItems;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeInputs;
import gregtech.platform.Mc;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/** {@link RecipeInputs} assigns overlapping item inputs by availability, not by slot order. */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class RecipeInputAllocationTests {
    private static final String BATCH = "recipe_input_allocation";

    private RecipeInputAllocationTests() {}

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void aDrainedSpecificSlotIsReassigned(GameTestHelper helper) {
        var single = new ItemStack(Items.IRON_INGOT, 1);
        var doubled = new ItemStack(Items.IRON_INGOT, 2);
        // The first requirement accepts both slots; the guarded second one only the single stack.
        var recipe = new Recipe(
                        new ItemStack[] {new ItemStack(Items.IRON_INGOT), new ItemStack(Items.IRON_INGOT)},
                        new ItemStack[] {new ItemStack(Items.GOLD_INGOT)},
                        null, null, null, 20, 16, 0)
                .withItemInputGuard(1, stack -> stack.getCount() == 1);
        var remaining = RecipeInputs.consume(recipe, List.of(single, doubled), List.of(), 1);
        helper.assertTrue(remaining != null, "the guarded input must keep the slot only it accepts");
        helper.assertTrue(
                remaining.items().get(1).getCount() == 1, "the broad input must spend the doubled stack");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void aReassignedItemDemandStillChecksTheFluidInput(GameTestHelper helper) {
        var single = new ItemStack(Items.IRON_INGOT, 1);
        var doubled = new ItemStack(Items.IRON_INGOT, 2);
        // Same drained-slot shape as above, now with a consumable fluid input.
        var recipe = new Recipe(
                        new ItemStack[] {new ItemStack(Items.IRON_INGOT), new ItemStack(Items.IRON_INGOT)},
                        new ItemStack[] {new ItemStack(Items.GOLD_INGOT)},
                        null, new FluidStack[] {new FluidStack(Fluids.WATER, 1000)}, null, 20, 16, 0)
                .withItemInputGuard(1, stack -> stack.getCount() == 1);
        helper.assertTrue(
                RecipeInputs.consume(recipe, List.of(single, doubled), List.of(), 1) == null,
                "the item re-plan must not let a recipe match without its fluid input");
        var remaining =
                RecipeInputs.consume(recipe, List.of(single, doubled), List.of(new FluidStack(Fluids.WATER, 1000)), 1);
        helper.assertTrue(remaining != null, "the rescued item demand must match when the fluid is present");
        helper.assertTrue(
                remaining.fluids().get(0).getAmount() == 0,
                "the item re-plan must not leave the fluid input unspent");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void taggedFluidRecipeStillMixesSplitUntaggedItems(GameTestHelper helper) {
        var plainDust = GTItems.getStack(MaterialPrefix.dust, GTMaterialRegistry.get("Lapis"), 1);
        var renamedDust = plainDust.copy();
        Mc.setCustomName(renamedDust, Component.literal("Renamed Lapis"));
        var water = DyeProcessingRecipes.fluid("Water", 1000);

        var row = MachineRecipeMaps.Injector.findRecipe(
                List.of(plainDust.copy(), renamedDust.copy()), List.of(water.copy()), false, 9, 9);
        helper.assertTrue(row != null && row.fluidTag(0) != null,
                "fluid-tagged IC2 coolant recipe must match plain + renamed lapis dust");
        var remaining = RecipeInputs.consume(row, List.of(plainDust.copy(), renamedDust.copy()), List.of(water.copy()), 1);
        helper.assertTrue(remaining != null, "RecipeInputs.consume must accept plain + renamed lapis dust");
        helper.assertTrue(
                remaining.items().get(0).isEmpty() && remaining.items().get(1).isEmpty(),
                "both split lapis dust stacks must be consumed");
        helper.assertTrue(remaining.fluids().get(0).isEmpty(), "water must be consumed");

        // Tagged fluids still stay homogeneous: 500 mB Water + 500 mB Mineral Water must not satisfy 1000 mB.
        var mixedWaters = List.of(
                DyeProcessingRecipes.fluid("Water", 500), DyeProcessingRecipes.fluid("MnWtr", 500));
        helper.assertTrue(
                RecipeInputs.consume(row, List.of(plainDust.copy(), renamedDust.copy()), mixedWaters, 1) == null,
                "distinct fluids in a fluid tag must not be mixed for one slot demand");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void taggedItemRecipePreservesUntaggedSplitWhileKeepingTagHomogeneous(GameTestHelper helper) {
        var crushed = GTItems.getStack(MaterialPrefix.crushed, GTMaterialRegistry.get("Copper"), 1);
        var renamedCrushed = crushed.copy();
        Mc.setCustomName(renamedCrushed, Component.literal("Renamed Crushed Copper"));
        var sodium = GTItems.getStack(MaterialPrefix.dust, GTMaterialRegistry.get("SodiumPersulfate"), 1);
        var potassium = GTItems.getStack(MaterialPrefix.dust, GTMaterialRegistry.get("PotassiumPersulfate"), 1);
        var water = DyeProcessingRecipes.fluid("Water", 900);

        var row = MachineRecipeMaps.Bath.findRecipe(
                List.of(crushed.copy(), sodium.copy()), List.of(water.copy()), false, 9, 9);
        helper.assertTrue(row != null && row.itemTag(1) != null && row.fluidTag(0) != null,
                "persulfate bath row must carry both item and fluid tags");

        // Parallel 2: untagged crushed ore mixes plain + renamed, while tagged reagent uses 2x SodiumPersulfate.
        var ok = RecipeInputs.consume(
                row,
                List.of(crushed.copy(), renamedCrushed.copy(), sodium.copyWithCount(2)),
                List.of(DyeProcessingRecipes.fluid("Water", 1800)),
                2);
        helper.assertTrue(ok != null, "untagged crushed ore must mix plain + renamed stacks even when another slot is tagged");
        helper.assertTrue(
                ok.items().get(0).isEmpty() && ok.items().get(1).isEmpty() && ok.items().get(2).isEmpty(),
                "all parallel-2 item inputs must be consumed");

        // Tagged reagent slot must still refuse mixing SodiumPersulfate + PotassiumPersulfate.
        var mixedSalt = RecipeInputs.consume(
                row,
                List.of(crushed.copyWithCount(2), sodium.copy(), potassium.copy()),
                List.of(DyeProcessingRecipes.fluid("Water", 1800)),
                2);
        helper.assertTrue(mixedSalt == null, "distinct reagents in an item tag must not be mixed for one slot demand");
        helper.succeed();
    }
}

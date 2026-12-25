package gregtech.content.nuclear;

import gregtech.api.material.*;
import gregtech.bridge.platform.Mc;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.registry.*;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.material.*;
import gregtech.engine.recipe.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** MultiItemFood 31001 and Loader_Recipes_Extruder food-grade wax pill routes. */
public final class RadiationMedicineRecipes {
    private RadiationMedicineRecipes() {}

    public static void register() {
        for (String gas : new String[] {"Helium", "Neon", "Argon"}) {
            var fluid = GTFluids.still(gas);
            if (fluid == null) throw new IllegalStateException("Missing Geiger counter gas: " + gas);
            MachineRecipeMaps.Canner.addRecipe(new Recipe(
                    new ItemStack[] {item("geiger_counter_empty")},
                    new ItemStack[] {item("geiger_counter")},
                    null,
                    new FluidAmount[] {FluidAmount.of(fluid.get(), 1000)},
                    null,
                    64,
                    16,
                    0));
        }
        var empty = item("empty_wax_pill");
        add(
                MachineRecipeMaps.Boxinator,
                new ItemStack[] {GTItems.getStack(MaterialPrefix.dust, GTMaterialRegistry.get("Iodine"), 1), empty},
                item("radaway"),
                16);
        // The complete wax pill and capsule matrix belongs to SourceExtruderRecipes.
    }

    private static ItemStack item(String id) {
        return new ItemStack(Mc.item(ResourceLocation.fromNamespaceAndPath("gt6ce", id)));
    }

    private static void add(RecipeMap map, ItemStack[] inputs, ItemStack output, int ticks) {
        if (output.isEmpty() || java.util.Arrays.stream(inputs).anyMatch(ItemStack::isEmpty))
            throw new IllegalStateException(
                    "Missing radiation medicine ingredient: " + java.util.Arrays.toString(inputs) + " -> " + output);
        // Food processing owns the same Radaway row. Retain one identical executable recipe.
        for (var existing : map.recipeRows) {
            if (!existing.enabled
                    || existing.fakeRecipe
                    || existing.durationTicks != ticks
                    || existing.energyPerTick != 16
                    || existing.itemInputs.length != inputs.length
                    || existing.itemOutputs.length != 1
                    || existing.fluidInputs.length != 0
                    || existing.fluidOutputs.length != 0) continue;
            if (existing.itemOutputs[0].getCount() != output.getCount()
                    || !gregtech.bridge.stack.StackCompat.sameItem(existing.itemOutputs[0], output)) continue;
            boolean identical = true;
            for (int i = 0; i < inputs.length; i++)
                if (existing.itemInputs[i].getCount() != inputs[i].getCount()
                        || !gregtech.bridge.stack.StackCompat.sameItem(existing.itemInputs[i], inputs[i])) {
                    identical = false;
                    break;
                }
            if (identical) return;
        }
        if (map.addRecipe(new Recipe(inputs, new ItemStack[] {output}, null, null, null, ticks, 16, 0)) == null)
            throw new IllegalStateException("Rejected radiation medicine recipe: " + java.util.Arrays.toString(inputs));
    }
}

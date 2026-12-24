/* Derived from GregTech-6 Team / Gregorius Techneticies; LGPL-3.0-or-later. */
package gregtech.content.recipe;

import gregtech.content.data.*;
import gregtech.content.registry.*;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.prefix.PrefixRegistry;
import gregtech.engine.recipe.RecipeBuilder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;

/** Tin alloy can forming and reversible air canning. */
public final class AirCanRecipes {
    private AirCanRecipes() {}

    private static ItemStack can(String id, int count) {
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("gt6ce", id)), count);
    }

    public static int register() {
        int registered = 0;
        for (var entry : RegisteredFluids.all().entrySet()) {
            if (!entry.getValue().hasFlag(RegisteredFluids.FluidFlags.AIR)) continue;
            String field = entry.getKey();
            var input = GTFluids.stack(field, 16000);
            if (input == null || input.isEmpty()) continue;
            String id = field.equals("Air_End")
                    ? "canned_space_air"
                    : field.equals("Air_Nether") ? "canned_hot_air" : "canned_air";
            if (MachineRecipeMaps.Canner.register(RecipeBuilder.of(16, 64)
                            .itemInputs(can("empty_food_can", 1))
                            .fluidInputs(input)
                            .itemOutputs(can(id, 1)))
                    != null) registered++;
        }
        for (String[] row :
                new String[][] {{"Air", "canned_air"}, {"Air_Nether", "canned_hot_air"}, {"Air_End", "canned_space_air"}
                }) {
            var output = GTFluids.stack(row[0], 16000);
            if (output != null
                    && !output.isEmpty()
                    && MachineRecipeMaps.Canner.register(RecipeBuilder.of(16, 16)
                                    .itemInputs(can(row[1], 1))
                                    .itemOutputs(can("empty_food_can", 1))
                                    .fluidOutputs(output))
                            != null) registered++;
        }
        var plate = GTItems.getStack(PrefixRegistry.byName("plateCurved"), GTMaterialRegistry.get("TinAlloy"), 1);
        if (!plate.isEmpty()
                && MachineRecipeMaps.RollBender.register(
                                RecipeBuilder.of(16, 64).itemInputs(plate).itemOutputs(can("empty_food_can", 1)))
                        != null) registered++;
        return registered;
    }
}

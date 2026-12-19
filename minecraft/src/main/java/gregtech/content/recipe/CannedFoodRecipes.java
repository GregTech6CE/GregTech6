/* Derived from GregTech-6 Team / Gregorius Techneticies; LGPL-3.0-or-later. */
package gregtech.content.recipe;

import gregtech.content.data.*;
import gregtech.content.registry.*;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.prefix.PrefixRegistry;
import gregtech.engine.recipe.RecipeBuilder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;

/** Explicit MultiItemCans and Loader_Recipes_Food rows; no external ingredient guesses. */
public final class CannedFoodRecipes {
    private CannedFoodRecipes() {}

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
        registered += pack(new ItemStack(Items.ROTTEN_FLESH), "small_food_can_rotten", "Canned Meat");
        registered += pack(new ItemStack(Items.SPIDER_EYE), "tiny_food_can_rotten", "Canned Meat");
        String[][] families = {
            {"FishCooked", "tiny_food_can_fish", "Canned Fish"},
            {"MeatCooked", "tiny_food_can_meat", "Canned Meat"},
            {"SoylentGreen", "tiny_food_can_vegetables", "Canned Emerald Green"}
        };
        String[] prefixes = {"dustTiny", "dustSmall", "dust", "nugget", "chunkGt", "billet", "ingot"};
        int[] counts = {9, 4, 1, 9, 4, 2, 1};
        for (var family : families)
            for (int i = 0; i < prefixes.length; i++) {
                var input = GTItems.getStack(
                        PrefixRegistry.byName(prefixes[i]), GTMaterialRegistry.get(family[0]), counts[i]);
                if (!input.isEmpty()) registered += pack(input, family[1], family[2]);
            }
        // Loader_Recipes_Food's meat listeners use food value to select the can size.
        String[] sizes = {"tiny", "small", "tall", "wide", "large"};
        for (var cut : gregtech.content.food.MeatCutCatalog.CUTS) {
            if (cut.cannedName().isEmpty()) continue;
            for (String id : new String[] {cut.raw(), cut.cooked()}) {
                var input = new ItemStack(gregtech.content.food.GTFoodItems.item(id));
                var food = gregtech.content.food.GTFoodItems.entryFor(id);
                int nutrition = food == null
                        ? gregtech.platform.Mc.foodNutrition(input.getFoodProperties(null))
                        : food.food().level();
                int size = Math.max(0, nutrition / 2 - 1);
                if (size >= sizes.length) throw new IllegalStateException("Unsupported meat can size: " + id);
                registered += pack(input, sizes[size] + "_food_can_meat", cut.cannedName());
            }
        }
        return registered;
    }

    private static int pack(ItemStack input, String id, String name) {
        var output = can(id, 1);
        gregtech.platform.Mc.setCustomName(
                output,
                Component.translatable(
                        "item.gt6ce." + name.toLowerCase(java.util.Locale.ROOT).replace(" ", "_")));
        return MachineRecipeMaps.Canner.register(RecipeBuilder.of(16, 16)
                                .itemInputs(input, can("empty_food_can", 1))
                                .itemOutputs(output))
                        != null
                ? 1
                : 0;
    }
}

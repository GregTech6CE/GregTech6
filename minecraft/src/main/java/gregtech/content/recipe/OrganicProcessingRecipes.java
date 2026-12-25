package gregtech.content.recipe;

import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.registry.GTItems;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.recipe.RecipeBuilder;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Wheat milling and raw material processing use vanilla inputs, not optional food items. */
public final class OrganicProcessingRecipes {
    private OrganicProcessingRecipes() {}

    public static int register() {
        int registered = 0;
        var flour = GTItems.getStack(MaterialPrefix.dust, GTMaterialRegistry.get("Wheat"));
        var grass = new ItemStack(gregtech.platform.Mc.item(gregtech.platform.Mc.gregtechId("grass_2")));
        if (!flour.isEmpty() && !grass.isEmpty()) {
            for (var map :
                    new gregtech.engine.recipe.RecipeMap[] {MachineRecipeMaps.Mortar, MachineRecipeMaps.Shredder})
                if (map.register(RecipeBuilder.of(16, 64)
                                .itemInputs(new ItemStack(Items.WHEAT))
                                .itemOutputs(flour.copy(), grass.copy()))
                        != null) registered++;
        }
        // Use recorded quantities (e.g. beef has 2U), not one dust for every cut of meat.
        for (var entry : gregtech.engine.material.ItemMaterialRegistry.entries().entrySet()) {
            var data = entry.getValue();
            if (data.prefix() != null) continue;
            // A prepared dish that merely contains meat is not a raw cut of meat.
            if (data.components().stream()
                    .anyMatch(c -> !c.material().getName().equals("MeatRaw")
                            && !c.material().getName().equals("Bone"))) continue;
            long amount = data.components().stream()
                    .filter(c -> c.material().getName().equals("MeatRaw"))
                    .mapToLong(gregtech.api.material.MaterialComponent::amount)
                    .sum();
            if (amount <= 0) continue;
            var output = meatDust(amount);
            if (!output.isEmpty()
                    && MachineRecipeMaps.Mortar.register(RecipeBuilder.of(16, 16)
                                    .itemInputs(new ItemStack(entry.getKey()))
                                    .itemOutputs(output))
                            != null) registered++;
            if (MachineRecipeMaps.Fermenter.register(RecipeBuilder.of(16, 288)
                            .itemInputs(new ItemStack(entry.getKey()))
                            .itemOutputs(new ItemStack(Items.ROTTEN_FLESH)))
                    != null) registered++;
        }
        return registered;
    }

    private static ItemStack meatDust(long amount) {
        for (var prefix : new MaterialPrefix[] {
            MaterialPrefix.dust, MaterialPrefix.dustSmall, MaterialPrefix.dustTiny, MaterialPrefix.dustDiv72
        }) {
            long unit = prefix.getMaterialWeight();
            if (amount % unit == 0 && amount / unit <= 64) {
                var result = GTItems.getStack(prefix, GTMaterialRegistry.get("MeatRaw"), (int) (amount / unit));
                if (!result.isEmpty()) return result;
            }
        }
        return ItemStack.EMPTY;
    }
}

package gregtech.content.recipe;

import gregtech.bridge.platform.Mc;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.registry.GTFluids;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.recipe.RecipeBuilder;
import gregtech.engine.recipe.RecipeMap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** Loader_Recipes_Crops + RM.crop: original yields for crops available in this port. */
public final class CropProcessingRecipes {
    private int registered;

    public static int register() {
        var recipes = new CropProcessingRecipes();
        recipes.addAll();
        return recipes.registered;
    }

    private void addAll() {
        for (var row : CropProcessingCatalog.ROWS)
            crop(row.input(), row.fluid(), row.amount(), row.chance(), row.residue());
    }

    private void crop(String inputId, String fluidName, int amount, long chance, String residueId) {
        var input = Mc.item(ResourceLocation.parse(inputId));
        var residue = Mc.item(ResourceLocation.fromNamespaceAndPath("gt6ce", residueId));
        var fluid = GTFluids.stillFluid(fluidName);
        if (input == null
                || input == net.minecraft.world.item.Items.AIR
                || residue == null
                || residue == net.minecraft.world.item.Items.AIR
                || fluid == null)
            throw new IllegalStateException("Unresolved crop recipe: " + inputId + " / " + fluidName);
        add(
                MachineRecipeMaps.Squeezer,
                new ItemStack(input),
                new ItemStack(residue),
                FluidAmount.of(fluid, amount),
                chance - 1000);
        int pressed = CropProcessingCatalog.pressed(amount);
        add(
                MachineRecipeMaps.Juicer,
                new ItemStack(input),
                new ItemStack(residue),
                FluidAmount.of(fluid, pressed),
                chance);
        add(MachineRecipeMaps.Shredder, new ItemStack(input), new ItemStack(residue), FluidAmount.EMPTY, chance);
        add(MachineRecipeMaps.Mortar, new ItemStack(input), new ItemStack(residue), FluidAmount.EMPTY, chance / 2);
    }

    private void add(RecipeMap map, ItemStack input, ItemStack output, FluidAmount fluid, long chance) {
        if (map.register(RecipeBuilder.of(16, 16)
                        .itemInputs(input)
                        .itemOutputs(output)
                        .fluidOutputs(fluid)
                        .chances(chance))
                != null) registered++;
    }
}

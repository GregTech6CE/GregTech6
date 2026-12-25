package gregtech.content.nuclear;

import gregtech.api.material.*;
import gregtech.engine.material.*;
import gregtech.engine.recipe.*;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.registry.*;
import gregtech.platform.Mc;
import net.minecraft.world.item.ItemStack;
import net.minecraft.resources.ResourceLocation;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.FluidStack;
*///?} else {
import net.minecraftforge.fluids.FluidStack;
//?}

/** MultiItemFood 31001 and Loader_Recipes_Extruder food-grade wax pill routes. */
public final class RadiationMedicineRecipes {
    private RadiationMedicineRecipes() {}
    public static void register() {
        for (String gas:new String[]{"Helium","Neon","Argon"}) {
            var fluid=GTFluids.still(gas);
            if (fluid==null)throw new IllegalStateException("Missing Geiger counter gas: "+gas);
            MachineRecipeMaps.Canner.addRecipe(new Recipe(new ItemStack[]{item("geiger_counter_empty")},
                    new ItemStack[]{item("geiger_counter")},null,
                    new FluidStack[]{new FluidStack(fluid.get(),1000)},null,64,16,0));
        }
        var empty = item("empty_wax_pill");
        add(MachineRecipeMaps.Boxinator, new ItemStack[]{GTItems.getStack(MaterialPrefix.dust,
                GTMaterialRegistry.get("Iodine"), 1), empty}, item("radaway"), 16);
        // Keep the non-radiation pill recipes until their ownership is decided.
        var mint = GTItems.getStack(MaterialPrefix.dust, GTMaterialRegistry.get("Mint"), 1);
        if (!mint.isEmpty()) add(MachineRecipeMaps.Boxinator, new ItemStack[]{mint, empty.copy()}, item("peppermint"), 16);
        add(MachineRecipeMaps.Boxinator, new ItemStack[]{
                new ItemStack(net.minecraft.world.item.Items.BROWN_MUSHROOM), empty.copy()}, item("antidote"), 16);
    }
    private static ItemStack item(String id) {
        return new ItemStack(Mc.item(ResourceLocation.fromNamespaceAndPath("gt6ce", id)));
    }
    private static void add(RecipeMap map, ItemStack[] inputs, ItemStack output, int ticks) {
        if (output.isEmpty() || java.util.Arrays.stream(inputs).anyMatch(ItemStack::isEmpty))
            throw new IllegalStateException("Missing radiation medicine ingredient: " + java.util.Arrays.toString(inputs) + " -> " + output);
        if (map.addRecipe(new Recipe(inputs, new ItemStack[]{output}, null, null, null, ticks, 16, 0))==null)
            throw new IllegalStateException("Rejected radiation medicine recipe: " + java.util.Arrays.toString(inputs));
    }
}

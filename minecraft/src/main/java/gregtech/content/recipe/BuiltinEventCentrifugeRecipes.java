package gregtech.content.recipe;

import gregtech.content.data.MachineRecipeMaps;
import gregtech.engine.mod.GregTechIdentity;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeBuilder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.FluidStack;
*///?} else {
import net.minecraftforge.fluids.FluidStack;
//?}

/**
 * Built-in Centrifuge events from GT6 ({@code Loader_Recipes_Handlers} / {@code C}) for
 * eggs, vanilla slime balls, and sticky goo. Registered as one step of the built-in machine
 * recipes, before the explicit composition snapshot is validated.
 */
public final class BuiltinEventCentrifugeRecipes {
    /**
     * Every row is a fallback: any row registered at the default priority describes the same
     * inputs more specifically and must win the lookup.
     */
    private static final long FALLBACK_PRIORITY = -1;

    private BuiltinEventCentrifugeRecipes() {}

    public static void register() {
        ItemStack eggWhite = gtItem("egg_white");
        ItemStack eggYolk = gtItem("egg_yolk");
        ItemStack boneMeal = new ItemStack(Items.BONE_MEAL);
        if (!eggWhite.isEmpty() && !eggYolk.isEmpty()) {
            registerEgg(new ItemStack(Items.EGG), eggWhite, eggYolk, boneMeal);
            registerEgg(gtItem("egg"), eggWhite, eggYolk, boneMeal);
        }

        FluidStack latex = DyeProcessingRecipes.fluid("Latex", 72);
        FluidStack glue = DyeProcessingRecipes.fluid("Glue", 250);
        if (latex != null && !latex.isEmpty() && glue != null && !glue.isEmpty()) {
            add(RecipeBuilder.of(16, 64)
                    .optimize(true)
                    .itemInputs(new ItemStack(Items.SLIME_BALL))
                    .fluidOutputs(latex, glue)
                    .build());
        }
        ItemStack stickyGoo = gtItem("sticky_goo");
        if (!stickyGoo.isEmpty() && glue != null && !glue.isEmpty()) {
            add(RecipeBuilder.of(16, 64)
                    .optimize(true)
                    .itemInputs(stickyGoo)
                    .fluidOutputs(glue.copy())
                    .build());
        }
    }

    private static void registerEgg(ItemStack input, ItemStack eggWhite, ItemStack eggYolk, ItemStack boneMeal) {
        if (input.isEmpty()) return;
        add(RecipeBuilder.of(16, 64)
                .optimize(true)
                .itemInputs(input)
                .itemOutputs(eggWhite.copy(), eggYolk.copy(), boneMeal.copy())
                .chances(10000L, 10000L, 10000L)
                .build());
    }

    private static void add(Recipe recipe) {
        if (recipe != null) MachineRecipeMaps.Centrifuge.addRecipe(recipe.withPriority(FALLBACK_PRIORITY));
    }

    private static ItemStack gtItem(String path) {
        Item item = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(GregTechIdentity.MOD_ID, path));
        return item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item);
    }
}

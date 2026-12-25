package gregtech.content.recipe;

import gregtech.api.material.*;
import gregtech.content.data.*;
import gregtech.content.recipe.PolymerFormingRecipeRows.Form;
import gregtech.content.registry.*;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.material.*;
import gregtech.engine.recipe.*;
import java.util.*;
import net.minecraft.world.item.ItemStack;

/** Original latex coagulation and low-heat EXTRUDER_SIMPLE routes for Rubber and Plastic. */
public final class PolymerFormingRecipes {

    private static final Form[] FORMS = PolymerFormingRecipeRows.forms();
    private static final List<Recipe> RECIPES = new ArrayList<>();

    private PolymerFormingRecipes() {}

    public static List<Recipe> recipes() {
        return Collections.unmodifiableList(RECIPES);
    }

    public static int register() {
        if (!RECIPES.isEmpty()) throw new IllegalStateException("Polymer recipes registered twice");
        var latex = GTFluids.still("Latex");
        if (latex == null || !GTFluids.isPresent(latex)) throw new IllegalStateException("Missing Latex fluid");
        add(
                MachineRecipeMaps.Coagulator,
                new Recipe(
                        null,
                        new ItemStack[] {mat(MaterialPrefix.nugget, "Rubber", 1)},
                        null,
                        new FluidAmount[] {FluidAmount.of(latex.get(), 16)},
                        null,
                        256,
                        0,
                        0));
        // The shared source extrusion matrix now owns all polymer input forms and both mold families.
        return RECIPES.size();
    }

    private static ItemStack mat(MaterialPrefix prefix, String material, int amount) {
        var stack = GTItems.getStack(prefix, GTMaterialRegistry.get(material), amount);
        if (stack.isEmpty())
            throw new IllegalStateException("Missing polymer form " + prefix.getName() + "/" + material);
        return stack;
    }

    private static void add(RecipeMap map, Recipe recipe) {
        if (map.addRecipe(recipe) != null) {
            RECIPES.add(recipe);
            return;
        }
        var in = recipe.itemInputs.length > 0 ? recipe.itemInputs[0] : ItemStack.EMPTY;
        var mold = recipe.itemInputs.length > 1 ? recipe.itemInputs[1] : ItemStack.EMPTY;
        var out = recipe.itemOutputs.length > 0 ? recipe.itemOutputs[0] : ItemStack.EMPTY;
        var collision = map.findCollision(recipe);
        throw new IllegalStateException("Polymer recipe conflict in " + map.internalName + ": " + in + " + " + mold
                + " -> " + out
                + " collides with "
                + (collision == null
                        ? "nothing (validation failed)"
                        : Arrays.toString(collision.itemInputs) + " -> " + Arrays.toString(collision.itemOutputs)));
    }
}

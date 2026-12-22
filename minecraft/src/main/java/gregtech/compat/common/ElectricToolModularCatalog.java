package gregtech.compat.common;

import gregtech.content.item.ElectricToolItem;
import gregtech.content.recipe.ElectricToolDirectAssemblyRecipe;
import gregtech.content.recipe.ElectricToolModularRecipe;
import gregtech.content.recipe.RecipeLookupCompat;
import gregtech.content.tool.ElectricToolAssembly;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeManager;
import org.jetbrains.annotations.Nullable;

/**
 * Shared viewer subtype logic and active-recipe gates for modular electric tools.
 */
public final class ElectricToolModularCatalog {
    private ElectricToolModularCatalog() {}

    /**
     * Default viewer subtype distinguishing bare empty chassis ({@code "empty"}) from any headed
     * electric tool ({@code "headed"}), allowing non-steel tools to match crafting-tool slots in
     * EMI and JEI.
     */
    public static String viewerSubtype(ItemStack stack) {
        if (!(stack.getItem() instanceof ElectricToolItem electric)) return "";
        return electric.hasHead(stack) ? "headed" : "empty";
    }

    public static boolean isModularActive(@Nullable RecipeManager manager) {
        if (manager == null) return true;
        return RecipeLookupCompat.byKey(manager, ElectricToolAssembly.MODULAR_RECIPE_ID)
                instanceof ElectricToolModularRecipe;
    }

    public static boolean isDirectActive(@Nullable RecipeManager manager) {
        if (manager == null) return true;
        return RecipeLookupCompat.byKey(manager, ElectricToolAssembly.DIRECT_RECIPE_ID)
                instanceof ElectricToolDirectAssemblyRecipe;
    }
}

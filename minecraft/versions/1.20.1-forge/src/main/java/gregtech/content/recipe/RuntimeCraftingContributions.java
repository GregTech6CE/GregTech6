package gregtech.content.recipe;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;

/** Forge runtime crafting contributors; the publication sequence lives in {@link RecipePublication}. */
public final class RuntimeCraftingContributions {
    private RuntimeCraftingContributions() {}

    /** The one contribution this node registers with {@link RecipePublication}. */
    public static RecipePublication.Contribution contribution() {
        return RuntimeCraftingContributions::apply;
    }

    private static void apply(RecipeManager manager, RegistryAccess access) {
        List<Recipe<?>> recipes = new ArrayList<>(manager.getRecipes());
        BottleFillingRecipeInjector.apply(recipes, access);
        ConstructionCraftingRecipeInjector.add(GeneratedCraftingSink.batch(recipes));
        FormConversionRuntimeInjector.apply(recipes, access);
        HandToolCraftingRecipeInjector.apply(recipes, access);
        StoneCraftingRecipeInjector.add(GeneratedCraftingSink.batch(recipes));
        ToolCraftingRecipeInjector.apply(recipes, access);
        TrackRecipeInjector.apply(recipes, access);
        WoodCraftingRuntimeInjector.apply(recipes, access);
        BedrockFlowerCraftingRecipeInjector.add(GeneratedCraftingSink.batch(recipes));
        RecipePublication.replaceGenerated(manager, recipes);
    }
}

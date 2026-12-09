package gregtech.content.recipe;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;

/** NeoForge runtime crafting contributors; the publication sequence lives in {@link RecipePublication}. */
public final class RuntimeCraftingContributions {
    private RuntimeCraftingContributions() {}

    /** The one contribution this node registers with {@link RecipePublication}. */
    public static RecipePublication.Contribution contribution() {
        return RuntimeCraftingContributions::apply;
    }

    private static void apply(RecipeManager manager, RegistryAccess access) {
        List<RecipeHolder<?>> recipes = new ArrayList<>(manager.getRecipes());
        contributeAll(recipes, access);
        RecipePublication.replaceGenerated(manager, recipes);
    }

    /** Runs all runtime crafting contributors into one shared mutable batch. */
    public static void contributeAll(List<RecipeHolder<?>> recipes, RegistryAccess access) {
        NeoRuntimeCraftingContributors.addBottleFilling(recipes);
        ConstructionCraftingRecipeInjector.add(GeneratedCraftingSink.batch(recipes));
        FormConversionRecipeReplacement.apply(recipes, access);
        NeoRuntimeCraftingContributors.addHandCrafting(recipes, access);
        StoneCraftingRecipeInjector.add(GeneratedCraftingSink.batch(recipes));
        NeoRuntimeCraftingContributors.addToolCrafting(recipes);
        TrackRecipeReplacement.apply(recipes, access);
        NeoRuntimeCraftingContributors.addWoodCrafting(recipes);
        BedrockFlowerCraftingRecipeInjector.add(GeneratedCraftingSink.batch(recipes));
    }
}

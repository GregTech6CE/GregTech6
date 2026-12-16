package gregtech.content.recipe;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;

/** Forge runtime crafting contributions for {@link RecipePublication}. */
public final class RuntimeRecipeLifecycle {
    private RuntimeRecipeLifecycle() {}

    static void contribute(RecipeManager manager, RegistryAccess access) {
        List<Recipe<?>> recipes = new ArrayList<>(manager.getRecipes());
        BottleFillingRecipeInjector.apply(recipes, access);
        ConstructionCraftingRecipeInjector.add(GeneratedCraftingSink.batch(recipes));
        FormConversionRuntimeInjector.apply(recipes, access);
        HandToolCraftingRecipeInjector.apply(recipes);
        StoneCraftingRecipeInjector.add(GeneratedCraftingSink.batch(recipes));
        ToolCraftingRecipeInjector.apply(recipes, access);
        TrackRecipeInjector.apply(recipes, access);
        WoodCraftingRuntimeInjector.apply(recipes, access);
        BedrockFlowerCraftingRecipeInjector.add(GeneratedCraftingSink.batch(recipes));
        CraftingRecipeCompat.replaceDeduped(manager, recipes, access);
    }

    /** Rebinds form conversions against refreshed tag-derived aliases without re-running static injectors. */
    static void rebindFormConversions(RecipeManager manager, RegistryAccess access) {
        List<Recipe<?>> recipes = new ArrayList<>(manager.getRecipes());
        FormConversionRuntimeInjector.apply(recipes, access);
        CraftingRecipeCompat.replaceDeduped(manager, recipes, access);
    }

    /** Input rows precede generated rows. Existing data-pack IDs win instead of throwing duplicates. */
    public static void replaceGenerated(RecipeManager manager, Collection<Recipe<?>> recipes) {
        Map<ResourceLocation, Recipe<?>> unique = new LinkedHashMap<>(recipes.size());
        for (var recipe : recipes) unique.putIfAbsent(recipe.getId(), recipe);
        manager.replaceRecipes(unique.values());
    }
}

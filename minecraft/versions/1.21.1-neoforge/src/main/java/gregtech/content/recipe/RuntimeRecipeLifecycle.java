package gregtech.content.recipe;

import gregtech.content.data.OriginalHandCraftingRows;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;

/** NeoForge runtime crafting contributions for {@link RecipePublication}. */
public final class RuntimeRecipeLifecycle {
    private RuntimeRecipeLifecycle() {}

    static void contribute(RecipeManager manager, RegistryAccess access) {
        List<RecipeHolder<?>> recipes = new ArrayList<>(manager.getRecipes());
        contributeAll(recipes, access);
        CraftingRecipeCompat.replaceDeduped(manager, recipes, access);
    }

    /** Rebinds form conversions against refreshed tag-derived aliases without re-running static injectors. */
    static void rebindFormConversions(RecipeManager manager, RegistryAccess access) {
        List<RecipeHolder<?>> recipes = new ArrayList<>(manager.getRecipes());
        FormConversionRecipeReplacement.apply(recipes, access);
        CraftingRecipeCompat.replaceDeduped(manager, recipes, access);
    }

    /** Runs all runtime crafting contributors into one shared mutable batch. */
    public static void contributeAll(List<RecipeHolder<?>> recipes, RegistryAccess access) {
        NeoRuntimeCraftingContributors.addBottleFilling(recipes);
        ConstructionCraftingRecipeInjector.add(GeneratedCraftingSink.batch(recipes));
        // NeoForge checks recipes in insertion order. Keep pack overrides first, but let these
        // tool grids match before the large batch of shapeless material conversions.
        OriginalHandCraftingRows.addRodsAndCasings(GeneratedCraftingSink.batch(recipes));
        FormConversionRecipeReplacement.apply(recipes, access);
        OriginalHandCraftingRows.addRemaining(GeneratedCraftingSink.batch(recipes));
        StoneCraftingRecipeInjector.add(GeneratedCraftingSink.batch(recipes));
        NeoRuntimeCraftingContributors.addToolCrafting(recipes);
        TrackRecipeReplacement.apply(recipes, access);
        NeoRuntimeCraftingContributors.addWoodCrafting(recipes);
        BedrockFlowerCraftingRecipeInjector.add(GeneratedCraftingSink.batch(recipes));
    }

    /** Input rows precede generated rows. Existing data-pack IDs win instead of throwing duplicates. */
    public static void replaceGenerated(RecipeManager manager, Collection<RecipeHolder<?>> recipes) {
        Map<ResourceLocation, RecipeHolder<?>> unique = new LinkedHashMap<>(recipes.size());
        for (var holder : recipes) unique.putIfAbsent(holder.id(), holder);
        manager.replaceRecipes(unique.values());
    }
}

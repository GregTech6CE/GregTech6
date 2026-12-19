package gregtech.content.recipe;

import gregtech.content.data.OriginalHandCraftingRows;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeManager;
//? if >=1.21.1 {
/*import net.minecraft.world.item.crafting.RecipeHolder;
*///?} else {
import net.minecraft.world.item.crafting.Recipe;
//?}

/** Shared runtime crafting recipe orchestration for {@link RecipePublication}. */
public final class RuntimeRecipeLifecycle {
    private RuntimeRecipeLifecycle() {}

    static void contribute(RecipeManager manager, RegistryAccess access) {
        var batch = RuntimeRecipeBatch.fromManager(manager);
        contributeAll(batch, access);
        batch.commitDeduped(manager, access);
    }

    /** Rebinds form conversions against refreshed tag-derived aliases without re-running static injectors. */
    static void rebindFormConversions(RecipeManager manager, RegistryAccess access) {
        var batch = RuntimeRecipeBatch.fromManager(manager);
        FormConversionCraftingRecipeInjector.apply(batch, access);
        batch.commitDeduped(manager, access);
    }

    /** Runs all runtime crafting contributors in canonical order into one shared mutable batch. */
    public static void contributeAll(RuntimeRecipeBatch batch, RegistryAccess access) {
        BottleFillingRecipeInjector.add(batch.sink());
        ConstructionCraftingRecipeInjector.add(batch.sink());
        // Preserve datapack overrides first, then rod/casing tool grids before dynamic form conversion,
        // and remaining hand rows after form conversion.
        OriginalHandCraftingRows.addRodsAndCasings(batch.sink());
        FormConversionCraftingRecipeInjector.apply(batch, access);
        OriginalHandCraftingRows.addRemaining(batch.sink());
        StoneCraftingRecipeInjector.add(batch.sink());
        ToolCraftingRecipeInjector.add(batch.sink());
        TrackCraftingRecipeInjector.apply(batch, access);
        WoodCraftingRecipeInjector.add(batch.sink());
        BedrockFlowerCraftingRecipeInjector.add(batch.sink());
    }

//? if >=1.21.1 {
    /*public static void contributeAll(List<RecipeHolder<?>> recipes, RegistryAccess access) {
        contributeAll(RuntimeRecipeBatch.of(recipes), access);
    }

    // Input rows precede generated rows. Existing data-pack IDs win instead of throwing duplicates.
    public static void replaceGenerated(RecipeManager manager, Collection<RecipeHolder<?>> recipes) {
        Map<ResourceLocation, RecipeHolder<?>> unique = new LinkedHashMap<>(recipes.size());
        for (var holder : recipes) unique.putIfAbsent(holder.id(), holder);
        manager.replaceRecipes(unique.values());
    }
*///?} else {
    public static void contributeAll(List<Recipe<?>> recipes, RegistryAccess access) {
        contributeAll(RuntimeRecipeBatch.of(recipes), access);
    }

    /** Input rows precede generated rows. Existing data-pack IDs win instead of throwing duplicates. */
    public static void replaceGenerated(RecipeManager manager, Collection<Recipe<?>> recipes) {
        Map<ResourceLocation, Recipe<?>> unique = new LinkedHashMap<>(recipes.size());
        for (var recipe : recipes) unique.putIfAbsent(recipe.getId(), recipe);
        manager.replaceRecipes(unique.values());
    }
//?}
}

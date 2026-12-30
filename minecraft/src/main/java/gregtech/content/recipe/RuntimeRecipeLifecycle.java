package gregtech.content.recipe;

import gregtech.GregTechConfig;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.content.data.OriginalHandCraftingRows;
import java.util.function.Predicate;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeManager;
import org.jetbrains.annotations.Nullable;

/** Shared runtime crafting recipe orchestration for {@link RecipePublication}. */
public final class RuntimeRecipeLifecycle {
    private RuntimeRecipeLifecycle() {}

    static void contribute(RecipeManager manager, RegistryAccess access) {
        CraftingTools.clearCache();
        HandMaterialRules.invalidateCache();
        OriginalHandCraftingRules.invalidateCache();
        var batch = RuntimeRecipeBatch.fromManager(manager);
        contributeAll(batch, access);
        batch.commitDeduped(manager, access);
    }

    /** Rebinds form conversions against refreshed tag-derived aliases without re-running static injectors. */
    static void rebindFormConversions(RecipeManager manager, RegistryAccess access) {
        CraftingTools.clearCache();
        HandMaterialRules.invalidateCache();
        OriginalHandCraftingRules.invalidateCache();
        var batch = RuntimeRecipeBatch.fromManager(manager);
        FormConversionCraftingRecipeInjector.apply(batch, access);
        batch.commitDeduped(manager, access);
    }

    /** Runs all runtime crafting contributors in canonical order into one shared mutable batch. */
    public static void contributeAll(RuntimeRecipeBatch batch, RegistryAccess access) {
        BottleFillingRecipeInjector.add(batch.sink());
        ConstructionCraftingRecipeInjector.add(batch.sink());
        // Preserve datapack overrides first, then material-templated original hand crafting before
        // dynamic form conversion, and remaining hand rows after form conversion.
        batch.sink()
                .custom(
                        OriginalHandCraftingRules.RECIPE_ID,
                        new OriginalHandCraftingRecipe(
                                OriginalHandCraftingRules.RECIPE_ID,
                                net.minecraft.world.item.crafting.CraftingBookCategory.MISC));
        FormConversionCraftingRecipeInjector.apply(batch, access);
        batch.sink()
                .custom(
                        HandMaterialRules.RECIPE_ID,
                        new HandMaterialCraftingRecipe(
                                HandMaterialRules.RECIPE_ID,
                                net.minecraft.world.item.crafting.CraftingBookCategory.MISC));
        OriginalHandCraftingRows.addRemaining(batch.sink());
        StoneCraftingRecipeInjector.add(batch.sink());
        ToolCraftingRecipeInjector.add(batch.sink());
        TrackCraftingRecipeInjector.apply(batch, access);
        WoodCraftingRecipeInjector.add(batch.sink());
        BedrockFlowerCraftingRecipeInjector.add(batch.sink());
    }

    public static int dedupRecipes(RecipeManager manager, RegistryAccess access) {
        var deduped = RecipeLookupCompat.entries(manager);
        int duplicates = FormConversionCraftingRecipeInjector.dedupGenerated(
                deduped,
                access,
                entry -> ((RecipeLookupCompat.RecipeEntry) entry).id(),
                entry -> ((RecipeLookupCompat.RecipeEntry) entry).recipe());
        if (duplicates > 0) RecipeLookupCompat.replaceUnique(manager, deduped);
        return duplicates;
    }

    public static void replaceDeduped(
            RecipeManager manager, RecipeLookupCompat.MutableBatch batch, RegistryAccess access) {
        replaceDeduped(manager, batch, access, configuredEnabledFilter());
    }

    static void replaceDeduped(
            RecipeManager manager,
            RecipeLookupCompat.MutableBatch batch,
            RegistryAccess access,
            @Nullable Predicate<ResourceLocation> enabled) {
        batch.replaceDeduped(manager, enabled, entries -> {
            int duplicates = FormConversionCraftingRecipeInjector.dedupGenerated(
                    entries,
                    access,
                    entry -> ((RecipeLookupCompat.RecipeEntry) entry).id(),
                    entry -> ((RecipeLookupCompat.RecipeEntry) entry).recipe());
            RecipePublication.logDuplicates(duplicates);
        });
    }

    private static @Nullable Predicate<ResourceLocation> configuredEnabledFilter() {
        var disabled = GregTechConfig.disabledRecipes();
        return disabled.isEmpty() ? null : id -> !disabled.contains(id.toString());
    }
}

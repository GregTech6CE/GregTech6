package gregtech.content.recipe;

import gregtech.content.data.OriginalHandCraftingRows;
import java.util.*;
import net.minecraft.world.item.crafting.*;

/** Forge reload adapter for the shared original hand-crafting rows. */
public final class HandToolCraftingRecipeInjector {
    private HandToolCraftingRecipeInjector() {}

    private static final List<String> REGISTERED = new ArrayList<>();

    public static List<String> registeredIds() {
        return List.copyOf(REGISTERED);
    }

    public static void apply(RecipeManager manager, net.minecraft.core.RegistryAccess access) {
        List<Recipe<?>> recipes = new ArrayList<>(manager.getRecipes());
        apply(recipes, access);
        if (!REGISTERED.isEmpty()) gregtech.content.recipe.RuntimeRecipeLifecycle.replaceGenerated(manager, recipes);
    }

    static void apply(List<Recipe<?>> recipes, net.minecraft.core.RegistryAccess access) {
        REGISTERED.clear();
        OriginalHandCraftingRows.add(GeneratedCraftingSink.batch(recipes), id -> REGISTERED.add(id.toString()));
        com.mojang.logging.LogUtils.getLogger().info("[gregtech] Shared original hand recipes: {}", REGISTERED.size());
    }
}

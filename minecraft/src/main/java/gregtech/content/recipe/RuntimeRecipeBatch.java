package gregtech.content.recipe;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
//? if >=1.21.1 {
/*import net.minecraft.world.item.crafting.RecipeHolder;
*///?}

/**
 * Loader-neutral mutable batch for runtime crafting recipe contributions and replacements.
 *
 * <p>Shields shared contributors from the 1.20.1 {@code List<Recipe<?>>} vs 1.21.1
 * {@code List<RecipeHolder<?>>} element split while preserving insertion order.</p>
 */
public final class RuntimeRecipeBatch {
//? if >=1.21.1 {
    /*private final List<RecipeHolder<?>> entries;

    private RuntimeRecipeBatch(List<RecipeHolder<?>> entries) {
        this.entries = entries;
    }

    public static RuntimeRecipeBatch of(List<RecipeHolder<?>> entries) {
        return new RuntimeRecipeBatch(entries);
    }

    static RuntimeRecipeBatch fromManager(RecipeManager manager) {
        return new RuntimeRecipeBatch(new ArrayList<>(manager.getRecipes()));
    }

    public GeneratedCraftingSink sink() {
        return GeneratedCraftingSink.batch(entries);
    }

    public int removeIf(BiPredicate<ResourceLocation, Recipe<?>> predicate) {
        int before = entries.size();
        entries.removeIf(holder -> predicate.test(holder.id(), holder.value()));
        return before - entries.size();
    }

    void commitDeduped(RecipeManager manager, RegistryAccess access) {
        CraftingRecipeCompat.replaceDeduped(manager, entries, access);
    }
*///?} else {
    private final List<Recipe<?>> entries;

    private RuntimeRecipeBatch(List<Recipe<?>> entries) {
        this.entries = entries;
    }

    public static RuntimeRecipeBatch of(List<Recipe<?>> entries) {
        return new RuntimeRecipeBatch(entries);
    }

    static RuntimeRecipeBatch fromManager(RecipeManager manager) {
        return new RuntimeRecipeBatch(new ArrayList<>(manager.getRecipes()));
    }

    public GeneratedCraftingSink sink() {
        return GeneratedCraftingSink.batch(entries);
    }

    public int removeIf(BiPredicate<ResourceLocation, Recipe<?>> predicate) {
        int before = entries.size();
        entries.removeIf(recipe -> predicate.test(recipe.getId(), recipe));
        return before - entries.size();
    }

    void commitDeduped(RecipeManager manager, RegistryAccess access) {
        CraftingRecipeCompat.replaceDeduped(manager, entries, access);
    }
//?}
}

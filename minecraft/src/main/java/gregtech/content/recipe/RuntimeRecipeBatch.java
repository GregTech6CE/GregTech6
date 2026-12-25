package gregtech.content.recipe;

import gregtech.bridge.recipe.RecipeLookupCompat;
import java.util.Objects;
import java.util.function.BiPredicate;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;

/**
 * Loader-neutral mutable batch for runtime crafting recipe contributions and replacements.
 *
 * <p>Backed by {@link RecipeLookupCompat.MutableBatch} while preserving insertion order.</p>
 */
public final class RuntimeRecipeBatch {
    private final RecipeLookupCompat.MutableBatch storage;

    private RuntimeRecipeBatch(RecipeLookupCompat.MutableBatch storage) {
        this.storage = Objects.requireNonNull(storage, "storage");
    }

    public static RuntimeRecipeBatch create() {
        return new RuntimeRecipeBatch(RecipeLookupCompat.MutableBatch.empty());
    }

    public static RuntimeRecipeBatch of(RecipeLookupCompat.MutableBatch storage) {
        return new RuntimeRecipeBatch(storage);
    }

    static RuntimeRecipeBatch fromManager(RecipeManager manager) {
        return new RuntimeRecipeBatch(RecipeLookupCompat.MutableBatch.fromManager(manager));
    }

    public GeneratedCraftingSink sink() {
        return GeneratedCraftingSink.batch(storage);
    }

    public int removeIf(BiPredicate<ResourceLocation, Recipe<?>> predicate) {
        return storage.removeIf(predicate);
    }

    void commitDeduped(RecipeManager manager, RegistryAccess access) {
        RuntimeRecipeLifecycle.replaceDeduped(manager, storage, access);
    }
}

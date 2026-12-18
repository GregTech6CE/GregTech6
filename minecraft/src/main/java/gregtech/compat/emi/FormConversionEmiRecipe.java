package gregtech.compat.emi;

import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiCraftingRecipe;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import gregtech.content.recipe.FormConversionDisplay;
import gregtech.content.recipe.FormConversionRules;
import gregtech.content.recipe.ToolShapelessRecipe;
import gregtech.engine.material.ItemMaterialForm;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.platform.Mc;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
//? if >=1.21.1 {
/*import net.minecraft.world.item.crafting.RecipeHolder;
*///?} else {
import net.minecraft.world.item.crafting.Recipe;
//?}
import org.jetbrains.annotations.Nullable;

/** Preserve source selector positions and expose vanilla backing recipes for crafting transfer and AE2 encoding. */
final class FormConversionEmiRecipe extends EmiCraftingRecipe {
    private final @Nullable FormConversionRules.Entry dynamicEntry;
//? if >=1.21.1 {
    /*private @Nullable RecipeHolder<?> backingRecipe;
*///?} else {
    private @Nullable Recipe<?> backingRecipe;
//?}
    private volatile boolean backingResolved;

    private FormConversionEmiRecipe(
            List<EmiIngredient> inputs,
            EmiStack output,
            ResourceLocation id,
            boolean shapeless,
            @Nullable FormConversionRules.Entry dynamicEntry,
//? if >=1.21.1 {
            /*@Nullable RecipeHolder<?> backingRecipe) {
*///?} else {
            @Nullable Recipe<?> backingRecipe) {
//?}
        super(inputs, output, id, shapeless);
        this.dynamicEntry = dynamicEntry;
        this.backingRecipe = backingRecipe;
        this.backingResolved = dynamicEntry == null;
    }

    // Re-indexing a 3-wide grid into 2x2 changes the source leading-slot modulo.
    @Override
    public boolean canFit(int width, int height) {
        return shapeless ? super.canFit(width, height) : width == 3 && height == 3;
    }

    @Override
//? if >=1.21.1 {
    /*public @Nullable RecipeHolder<?> getBackingRecipe() {
        if (!backingResolved) {
            RecipeHolder<?> resolved = null;
            if (dynamicEntry != null) {
                CraftingRecipe display = FormConversionRules.displayRecipe(
                        dynamicEntry, FormConversionRules.inputIngredient(dynamicEntry));
                if (display != null) {
                    resolved = new RecipeHolder<>(dynamicEntry.id(), display);
                }
            }
            backingRecipe = resolved;
            backingResolved = true;
        }
        return backingRecipe;
    }
*///?} else {
    public @Nullable Recipe<?> getBackingRecipe() {
        if (!backingResolved) {
            Recipe<?> resolved = dynamicEntry == null
                    ? null
                    : FormConversionRules.displayRecipe(
                            dynamicEntry, FormConversionRules.inputIngredient(dynamicEntry));
            backingRecipe = resolved;
            backingResolved = true;
        }
        return backingRecipe;
    }
//?}

    static @Nullable FormConversionEmiRecipe fromDynamicEntry(
            FormConversionRules.Entry entry, EmiIngredient input) {
        if (input.isEmpty()) return null;
        // EMI reserves leading '/' for synthetic recipes outside vanilla RecipeManager.
        ResourceLocation id = Mc.gregtechId("/" + entry.id().getPath());
        EmiStack output = EmiStack.of(entry.output());
        if (entry.selector().variants() > 1
                && entry.selector().offset() < 9
                && entry.conversion().inputCount() == 1) {
            var grid = new ArrayList<EmiIngredient>(Collections.nCopies(9, EmiStack.EMPTY));
            grid.set(entry.selector().offset(), input);
            return new FormConversionEmiRecipe(grid, output, id, false, entry, null);
        }
        var inputs = Collections.nCopies(entry.conversion().inputCount(), input);
        return new FormConversionEmiRecipe(inputs, output, id, true, entry, null);
    }

    static void register(EmiRegistry registry) {
        var level = net.minecraft.client.Minecraft.getInstance().level;
        if (level == null) return;
        var manager = registry.getRecipeManager();
        var replaced = new HashSet<ResourceLocation>();
        for (var entry : manager.getRecipes()) {
//? if >=1.21.1 {
            /*var recipe = entry.value();
            var id = entry.id();
*///?} else {
            var recipe = entry;
            var id = entry.getId();
//?}
            if (!(recipe instanceof ToolShapelessRecipe conversion)) continue;
            var layout = FormConversionDisplay.layout(conversion);
            if (layout.isEmpty()) continue;
            replaced.add(id);
            registry.addRecipe(new FormConversionEmiRecipe(
                    layout.get().stream().map(EmiIngredient::of).toList(),
                    EmiStack.of(conversion.getResultItem(level.registryAccess())),
                    id,
                    false,
                    null,
                    entry));
        }
        // Some EMI versions apply removals after registration; never remove our replacements.
        if (!replaced.isEmpty()) {
            registry.removeRecipes(
                    recipe -> replaced.contains(recipe.getId()) && !(recipe instanceof FormConversionEmiRecipe));
        }
        if (FormConversionRules.isActive(manager)) {
            registerDynamicConversions(registry);
        }
    }

    private static void registerDynamicConversions(EmiRegistry registry) {
        var aliases = ItemMaterialForms.aliases();
        var inputCache = new HashMap<ItemMaterialForm, EmiIngredient>();
        for (var entry : FormConversionRules.allEntries()) {
            EmiIngredient input = inputCache.computeIfAbsent(entry.inputForm(), ignored -> {
                Ingredient ingredient = FormConversionRules.inputIngredient(entry, aliases);
                return ingredient == Ingredient.EMPTY ? EmiStack.EMPTY : EmiIngredient.of(ingredient);
            });
            FormConversionEmiRecipe recipe = fromDynamicEntry(entry, input);
            if (recipe != null) {
                registry.addRecipe(recipe);
            }
        }
    }
}

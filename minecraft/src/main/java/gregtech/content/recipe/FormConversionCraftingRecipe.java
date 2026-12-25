package gregtech.content.recipe;

import gregtech.bridge.recipe.CraftingGridView;
import gregtech.bridge.recipe.CraftingRecipeCompat;
import gregtech.bridge.recipe.GTCustomCraftingRecipe;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * Dynamic crafting recipe replacing static per-material {@code form_conversion/*} rows.
 *
 * <p>Evaluates {@code 1ToY} (including slot-offset selection and standard/dense ore unpacking) and
 * {@code XToY} same-material conversions directly through {@link FormConversionRules}.</p>
 */
public final class FormConversionCraftingRecipe extends GTCustomCraftingRecipe {
    public static final RecipeSerializer<FormConversionCraftingRecipe> SERIALIZER =
            CraftingRecipeCompat.simpleCustomSerializer(FormConversionCraftingRecipe::new);

    public FormConversionCraftingRecipe(@Nullable ResourceLocation id, CraftingBookCategory category) {
        super(id, category);
    }

    @Override
    protected boolean onMatches(CraftingGridView grid, Level level) {
        return !FormConversionRules.match(grid).isEmpty();
    }

    @Override
    protected ItemStack onAssemble(CraftingGridView grid, HolderLookup.Provider access) {
        return FormConversionRules.match(grid);
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 1;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return SERIALIZER;
    }
}

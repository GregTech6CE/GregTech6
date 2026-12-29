package gregtech.content.recipe;

import gregtech.bridge.recipe.CraftingGridView;
import gregtech.bridge.recipe.CraftingRecipeCompat;
import gregtech.bridge.recipe.GTCustomCraftingRecipe;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * Dynamic crafting recipe replacing static per-material {@code hand_material/*} rows.
 *
 * <p>Evaluates shaped (unmirrored) and shapeless material hand-crafting rules directly through
 * {@link HandMaterialRules} and applies GT manual/electric crafting tool wear on remainders.</p>
 */
public final class HandMaterialCraftingRecipe extends GTCustomCraftingRecipe {
    public static final RecipeSerializer<HandMaterialCraftingRecipe> SERIALIZER =
            CraftingRecipeCompat.simpleCustomSerializer(HandMaterialCraftingRecipe::new);

    public HandMaterialCraftingRecipe(@Nullable ResourceLocation id, CraftingBookCategory category) {
        super(id, category);
    }

    @Override
    protected boolean onMatches(CraftingGridView grid, Level level) {
        return HandMaterialRules.match(grid) != null;
    }

    @Override
    protected ItemStack onAssemble(CraftingGridView grid, HolderLookup.Provider lookup) {
        HandMaterialRules.Entry entry = HandMaterialRules.match(grid);
        return entry == null ? ItemStack.EMPTY : entry.output().copy();
    }

    @Override
    protected NonNullList<ItemStack> onGetRemainingItems(CraftingGridView grid) {
        var remaining = super.onGetRemainingItems(grid);
        CraftingTools.applyCraftingToolRemainders(grid, remaining);
        return remaining;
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

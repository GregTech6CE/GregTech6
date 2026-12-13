package gregtech.content.recipe;

import gregtech.engine.recipe.AutocraftableCraftingRecipe;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/** Dynamic crafting recipe splitting any bare wire larger than 1x into its count of 1x wires. */
public final class WireSplitCraftingRecipe extends GTCustomCraftingRecipe implements AutocraftableCraftingRecipe {
    public static final RecipeSerializer<WireSplitCraftingRecipe> SERIALIZER =
            CraftingRecipeCompat.simpleCustomSerializer(WireSplitCraftingRecipe::new);

    public WireSplitCraftingRecipe(@Nullable ResourceLocation id, CraftingBookCategory category) {
        super(id, category);
    }

    @Override
    protected boolean onMatches(CraftingGridView grid, Level level) {
        return WireSizeRules.matchSplitSpec(grid) != null;
    }

    @Override
    protected ItemStack onAssemble(CraftingGridView grid, HolderLookup.Provider access) {
        return WireSizeRules.matchSplit(grid);
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 1;
    }

    @Override
    public boolean isAutocraftableByGT() {
        return false;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return SERIALIZER;
    }
}

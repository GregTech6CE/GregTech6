package gregtech.content.recipe;

import gregtech.engine.recipe.AutocraftableCraftingRecipe;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/** Dynamic crafting recipe merging any 2..9 bare wires of the same family whose sum is {@code <= 16}. */
public final class WireMergeCraftingRecipe extends GTCustomCraftingRecipe implements AutocraftableCraftingRecipe {
    public static final RecipeSerializer<WireMergeCraftingRecipe> SERIALIZER =
            CraftingRecipeCompat.simpleCustomSerializer(WireMergeCraftingRecipe::new);

    public WireMergeCraftingRecipe(@Nullable ResourceLocation id, CraftingBookCategory category) {
        super(id, category);
    }

    @Override
    protected boolean onMatches(CraftingGridView grid, Level level) {
        return WireSizeRules.matchMergeFamily(grid) != null;
    }

    @Override
    protected ItemStack onAssemble(CraftingGridView grid, HolderLookup.Provider access) {
        return WireSizeRules.matchMerge(grid);
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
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

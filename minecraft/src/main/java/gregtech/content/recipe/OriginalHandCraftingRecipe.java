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
 * Dynamic crafting recipe replacing material-templated {@code OriginalHandCraftingRows} recipes
 * (raw tool heads, machine casings, rods, circular saw blades, electric tool heads, metal storage,
 * 1x wires, and material anvils).
 *
 * <p>Evaluates unmirrored shaped rules directly through {@link OriginalHandCraftingRules} and
 * applies GT manual/electric crafting tool wear on remainders.</p>
 */
public final class OriginalHandCraftingRecipe extends GTCustomCraftingRecipe {
    public static final RecipeSerializer<OriginalHandCraftingRecipe> SERIALIZER =
            CraftingRecipeCompat.simpleCustomSerializer(OriginalHandCraftingRecipe::new);

    public OriginalHandCraftingRecipe(@Nullable ResourceLocation id, CraftingBookCategory category) {
        super(id, category);
    }

    @Override
    protected boolean onMatches(CraftingGridView grid, Level level) {
        return OriginalHandCraftingRules.match(grid) != null;
    }

    @Override
    protected ItemStack onAssemble(CraftingGridView grid, HolderLookup.Provider lookup) {
        OriginalHandCraftingRules.Entry entry = OriginalHandCraftingRules.match(grid);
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
        return width * height >= 2;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return SERIALIZER;
    }
}

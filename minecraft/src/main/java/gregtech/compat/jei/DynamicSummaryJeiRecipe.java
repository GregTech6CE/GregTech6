package gregtech.compat.jei;

import gregtech.bridge.recipe.CraftingGridView;
import gregtech.bridge.recipe.GTCustomCraftingRecipe;
import gregtech.compat.common.dynamic.CraftingDisplaySpec;
import java.util.Objects;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/**
 * Client-only JEI crafting recipe shell carrying a {@link CraftingDisplaySpec} for
 * {@code DISPLAY_ONLY} or cycling summary views rendered by {@link UnifiedCraftingJeiExtension}.
 *
 * <p>Never matches or assembles in any real crafting grid.</p>
 */
public final class DynamicSummaryJeiRecipe extends GTCustomCraftingRecipe {
    private final CraftingDisplaySpec spec;

    public DynamicSummaryJeiRecipe(CraftingDisplaySpec spec) {
        super(Objects.requireNonNull(spec, "spec").id(), CraftingBookCategory.MISC);
        this.spec = spec;
    }

    public CraftingDisplaySpec spec() {
        return spec;
    }

    public ResourceLocation specId() {
        return spec.id();
    }

    @Override
    protected boolean onMatches(CraftingGridView grid, Level level) {
        return false;
    }

    @Override
    protected ItemStack onAssemble(CraftingGridView grid, HolderLookup.Provider access) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return spec.shape().canFit(width, height);
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return spec.shape().shapeless() ? RecipeSerializer.SHAPELESS_RECIPE : RecipeSerializer.SHAPED_RECIPE;
    }
}

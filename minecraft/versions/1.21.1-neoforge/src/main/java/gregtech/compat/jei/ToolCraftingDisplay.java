package gregtech.compat.jei;

import gregtech.bridge.platform.LoaderHooks;
import gregtech.content.recipe.GuideBookCraftingRecipe;
import gregtech.content.recipe.ToolShapedRecipe;
import gregtech.content.recipe.ToolShapelessRecipe;
import java.util.List;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.ingredient.ICraftingGridHelper;
import mezz.jei.api.gui.ingredient.IRecipeSlotDrawable;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.category.extensions.vanilla.crafting.ICraftingCategoryExtension;
import mezz.jei.api.registration.IVanillaCategoryExtensionRegistration;
import net.minecraft.world.item.crafting.RecipeHolder;

/** JEI 19 crafting category extensions for 1.21.1 NeoForge. */
final class ToolCraftingDisplay {
    private ToolCraftingDisplay() {}

    static void register(IVanillaCategoryExtensionRegistration registration) {
        registration
                .getCraftingCategory()
                .addExtension(ToolShapedRecipe.class, new ICraftingCategoryExtension<ToolShapedRecipe>() {
                    @Override
                    public void setRecipe(
                            RecipeHolder<ToolShapedRecipe> holder,
                            IRecipeLayoutBuilder builder,
                            ICraftingGridHelper grid,
                            IFocusGroup focuses) {
                        ToolCraftingLayout.layout(holder.value(), builder, grid);
                    }

                    @Override
                    public int getWidth(RecipeHolder<ToolShapedRecipe> holder) {
                        return holder.value().getWidth();
                    }

                    @Override
                    public int getHeight(RecipeHolder<ToolShapedRecipe> holder) {
                        return holder.value().getHeight();
                    }
                });
        registration
                .getCraftingCategory()
                .addExtension(ToolShapelessRecipe.class, new ICraftingCategoryExtension<ToolShapelessRecipe>() {
                    @Override
                    public void setRecipe(
                            RecipeHolder<ToolShapelessRecipe> holder,
                            IRecipeLayoutBuilder builder,
                            ICraftingGridHelper grid,
                            IFocusGroup focuses) {
                        ToolCraftingLayout.layout(holder.value(), builder, grid);
                    }

                    @Override
                    public int getWidth(RecipeHolder<ToolShapelessRecipe> holder) {
                        return ToolCraftingLayout.dimension(holder.value());
                    }

                    @Override
                    public int getHeight(RecipeHolder<ToolShapelessRecipe> holder) {
                        return ToolCraftingLayout.dimension(holder.value());
                    }
                });
        registration
                .getCraftingCategory()
                .addExtension(DynamicSummaryJeiRecipe.class, new ICraftingCategoryExtension<DynamicSummaryJeiRecipe>() {
                    @Override
                    public void setRecipe(
                            RecipeHolder<DynamicSummaryJeiRecipe> holder,
                            IRecipeLayoutBuilder builder,
                            ICraftingGridHelper grid,
                            IFocusGroup focuses) {
                        UnifiedCraftingJeiExtension.layout(holder.value(), builder, grid, focuses);
                    }

                    @Override
                    public void onDisplayedIngredientsUpdate(
                            RecipeHolder<DynamicSummaryJeiRecipe> holder,
                            List<IRecipeSlotDrawable> recipeSlots,
                            IFocusGroup focuses) {
                        UnifiedCraftingJeiExtension.onDisplayedIngredientsUpdate(holder.value(), recipeSlots, focuses);
                    }

                    @Override
                    public int getWidth(RecipeHolder<DynamicSummaryJeiRecipe> holder) {
                        return UnifiedCraftingJeiExtension.width(holder.value());
                    }

                    @Override
                    public int getHeight(RecipeHolder<DynamicSummaryJeiRecipe> holder) {
                        return UnifiedCraftingJeiExtension.height(holder.value());
                    }
                });
        if (!LoaderHooks.isModLoaded("emi")) {
            registration
                    .getCraftingCategory()
                    .addExtension(
                            GuideBookCraftingRecipe.class, new ICraftingCategoryExtension<GuideBookCraftingRecipe>() {
                                @Override
                                public void setRecipe(
                                        RecipeHolder<GuideBookCraftingRecipe> holder,
                                        IRecipeLayoutBuilder builder,
                                        ICraftingGridHelper grid,
                                        IFocusGroup focuses) {
                                    ToolCraftingLayout.layoutGuideBook(builder, grid);
                                }

                                @Override
                                public int getWidth(RecipeHolder<GuideBookCraftingRecipe> holder) {
                                    return 0;
                                }

                                @Override
                                public int getHeight(RecipeHolder<GuideBookCraftingRecipe> holder) {
                                    return 0;
                                }
                            });
        }
    }
}

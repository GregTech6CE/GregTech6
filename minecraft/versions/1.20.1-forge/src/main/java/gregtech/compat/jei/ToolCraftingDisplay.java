package gregtech.compat.jei;

import gregtech.bridge.platform.LoaderHooks;
import gregtech.content.recipe.GuideBookCraftingRecipe;
import gregtech.content.recipe.ToolShapedRecipe;
import gregtech.content.recipe.ToolShapelessRecipe;
import gregtech.content.recipe.WireMergeCraftingRecipe;
import gregtech.content.recipe.WireSplitCraftingRecipe;
import java.util.List;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.ingredient.ICraftingGridHelper;
import mezz.jei.api.gui.ingredient.IRecipeSlotDrawable;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.category.extensions.vanilla.crafting.ICraftingCategoryExtension;
import mezz.jei.api.registration.IVanillaCategoryExtensionRegistration;
import net.minecraft.resources.ResourceLocation;

/** JEI 15 crafting category extensions for 1.20.1 Forge. */
final class ToolCraftingDisplay {
    private ToolCraftingDisplay() {}

    static void register(IVanillaCategoryExtensionRegistration registration) {
        record ShapedExtension(ToolShapedRecipe recipe) implements ICraftingCategoryExtension {
            @Override
            public void setRecipe(IRecipeLayoutBuilder builder, ICraftingGridHelper grid, IFocusGroup focuses) {
                ToolCraftingLayout.layout(recipe, builder, grid);
            }

            @Override
            public ResourceLocation getRegistryName() {
                return recipe.getId();
            }

            @Override
            public int getWidth() {
                return recipe.getWidth();
            }

            @Override
            public int getHeight() {
                return recipe.getHeight();
            }
        }
        record ShapelessExtension(ToolShapelessRecipe recipe) implements ICraftingCategoryExtension {
            @Override
            public void setRecipe(IRecipeLayoutBuilder builder, ICraftingGridHelper grid, IFocusGroup focuses) {
                ToolCraftingLayout.layout(recipe, builder, grid);
            }

            @Override
            public ResourceLocation getRegistryName() {
                return recipe.getId();
            }

            @Override
            public int getWidth() {
                return ToolCraftingLayout.dimension(recipe);
            }

            @Override
            public int getHeight() {
                return ToolCraftingLayout.dimension(recipe);
            }
        }
        registration.getCraftingCategory().addCategoryExtension(ToolShapedRecipe.class, ShapedExtension::new);
        registration.getCraftingCategory().addCategoryExtension(ToolShapelessRecipe.class, ShapelessExtension::new);
        registration
                .getCraftingCategory()
                .addCategoryExtension(ElectricToolSummaryJeiRecipe.class, recipe -> new ICraftingCategoryExtension() {
                    @Override
                    public void setRecipe(IRecipeLayoutBuilder builder, ICraftingGridHelper grid, IFocusGroup focuses) {
                        ElectricToolCraftingJeiPlugin.layoutSummary(recipe, builder, grid, focuses);
                    }

                    @Override
                    public ResourceLocation getRegistryName() {
                        return recipe.getId();
                    }

                    @Override
                    public int getWidth() {
                        return recipe.modular() ? 0 : 3;
                    }

                    @Override
                    public int getHeight() {
                        return recipe.modular() ? 0 : 3;
                    }
                });
        registration
                .getCraftingCategory()
                .addCategoryExtension(DynamicSummaryJeiRecipe.class, recipe -> new ICraftingCategoryExtension() {
                    @Override
                    public void setRecipe(IRecipeLayoutBuilder builder, ICraftingGridHelper grid, IFocusGroup focuses) {
                        UnifiedCraftingJeiExtension.layout(recipe, builder, grid, focuses);
                    }

                    @Override
                    public void onDisplayedIngredientsUpdate(
                            List<IRecipeSlotDrawable> recipeSlots, IFocusGroup focuses) {
                        UnifiedCraftingJeiExtension.onDisplayedIngredientsUpdate(recipe, recipeSlots, focuses);
                    }

                    @Override
                    public ResourceLocation getRegistryName() {
                        return recipe.specId();
                    }

                    @Override
                    public int getWidth() {
                        return UnifiedCraftingJeiExtension.width(recipe);
                    }

                    @Override
                    public int getHeight() {
                        return UnifiedCraftingJeiExtension.height(recipe);
                    }
                });
        // EMI registers WireSizeEmiRecipes natively; exposing wire CustomRecipe extensions to JEI
        // lets JEMI bridge empty-focus static recipes that collide with EMI's dynamic wire pages.
        if (!LoaderHooks.isModLoaded("emi")) {
            registration
                    .getCraftingCategory()
                    .addCategoryExtension(WireMergeCraftingRecipe.class, recipe -> new ICraftingCategoryExtension() {
                        @Override
                        public void setRecipe(
                                IRecipeLayoutBuilder builder, ICraftingGridHelper grid, IFocusGroup focuses) {
                            WireSizeJeiPlugin.layoutMerge(builder, grid, focuses);
                        }

                        @Override
                        public void onDisplayedIngredientsUpdate(
                                List<IRecipeSlotDrawable> recipeSlots, IFocusGroup focuses) {
                            WireSizeJeiPlugin.updateMerge(recipeSlots, focuses);
                        }

                        @Override
                        public ResourceLocation getRegistryName() {
                            return recipe.getId();
                        }
                    });
            registration
                    .getCraftingCategory()
                    .addCategoryExtension(WireSplitCraftingRecipe.class, recipe -> new ICraftingCategoryExtension() {
                        @Override
                        public void setRecipe(
                                IRecipeLayoutBuilder builder, ICraftingGridHelper grid, IFocusGroup focuses) {
                            WireSizeJeiPlugin.layoutSplit(builder, grid, focuses);
                        }

                        @Override
                        public void onDisplayedIngredientsUpdate(
                                List<IRecipeSlotDrawable> recipeSlots, IFocusGroup focuses) {
                            WireSizeJeiPlugin.updateSplit(recipeSlots, focuses);
                        }

                        @Override
                        public ResourceLocation getRegistryName() {
                            return recipe.getId();
                        }
                    });
            registration
                    .getCraftingCategory()
                    .addCategoryExtension(GuideBookCraftingRecipe.class, recipe -> new ICraftingCategoryExtension() {
                        @Override
                        public void setRecipe(
                                IRecipeLayoutBuilder builder, ICraftingGridHelper grid, IFocusGroup focuses) {
                            ToolCraftingLayout.layoutGuideBook(builder, grid);
                        }

                        @Override
                        public ResourceLocation getRegistryName() {
                            return recipe.getId();
                        }
                    });
        }
    }
}

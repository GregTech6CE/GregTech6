package gregtech.compat.jei;
import gregtech.content.recipe.ToolShapedRecipe;
import gregtech.content.recipe.ToolShapelessRecipe;
import gregtech.content.recipe.FormConversionDisplay;
import gregtech.engine.fluid.FluidContainerDisplayBinding;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.ingredient.ICraftingGridHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.category.extensions.vanilla.crafting.ICraftingCategoryExtension;
import mezz.jei.api.registration.IVanillaCategoryExtensionRegistration;
import net.minecraft.client.Minecraft;
import java.util.List;
/** Native crafting layout plus full-bucket lookup of the actual empty shell recipe. */
final class ToolCraftingDisplay {
    static void register(IVanillaCategoryExtensionRegistration registration) {
//? if >=1.21.1 {
        /*registration.getCraftingCategory().addExtension(ToolShapedRecipe.class, new ICraftingCategoryExtension<ToolShapedRecipe>() {
            @Override public void setRecipe(net.minecraft.world.item.crafting.RecipeHolder<ToolShapedRecipe> holder,
                    IRecipeLayoutBuilder builder, ICraftingGridHelper grid, IFocusGroup focuses) { layout(holder.value(), builder, grid); }
            @Override public int getWidth(net.minecraft.world.item.crafting.RecipeHolder<ToolShapedRecipe> holder) { return holder.value().getWidth(); }
            @Override public int getHeight(net.minecraft.world.item.crafting.RecipeHolder<ToolShapedRecipe> holder) { return holder.value().getHeight(); }
        });
        registration.getCraftingCategory().addExtension(ToolShapelessRecipe.class, new ICraftingCategoryExtension<ToolShapelessRecipe>() {
            @Override public void setRecipe(net.minecraft.world.item.crafting.RecipeHolder<ToolShapelessRecipe> holder,
                    IRecipeLayoutBuilder builder, ICraftingGridHelper grid, IFocusGroup focuses) { layout(holder.value(), builder, grid); }
            @Override public int getWidth(net.minecraft.world.item.crafting.RecipeHolder<ToolShapelessRecipe> holder) { return dimension(holder.value()); }
            @Override public int getHeight(net.minecraft.world.item.crafting.RecipeHolder<ToolShapelessRecipe> holder) { return dimension(holder.value()); }
        });
*///?} else {
        record ShapedExtension(ToolShapedRecipe recipe) implements ICraftingCategoryExtension {
            @Override
            public void setRecipe(IRecipeLayoutBuilder builder, ICraftingGridHelper grid, IFocusGroup focuses) {
                layout(recipe, builder, grid);
            }

            @Override
            public net.minecraft.resources.ResourceLocation getRegistryName() {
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
                layout(recipe, builder, grid);
            }

            @Override
            public net.minecraft.resources.ResourceLocation getRegistryName() {
                return recipe.getId();
            }

            @Override
            public int getWidth() {
                return dimension(recipe);
            }

            @Override
            public int getHeight() {
                return dimension(recipe);
            }
        }
        registration.getCraftingCategory().addCategoryExtension(ToolShapedRecipe.class, ShapedExtension::new);
        registration.getCraftingCategory().addCategoryExtension(ToolShapelessRecipe.class, ShapelessExtension::new);
//?}
    }

    private static int dimension(ToolShapelessRecipe recipe) { return FormConversionDisplay.hasLayout(recipe) ? 3 : 0; }
    private static void layout(ToolShapelessRecipe recipe, IRecipeLayoutBuilder builder, ICraftingGridHelper grid) {
        var positioned = FormConversionDisplay.layout(recipe);
        var inputs = positioned.orElseGet(recipe::getIngredients);
        int size = positioned.isPresent() ? 3 : 0;
        grid.createAndSetIngredients(builder, inputs, size, size);
        grid.createAndSetOutputs(builder, List.of(recipe.getResultItem(Minecraft.getInstance().level.registryAccess())));
    }
    private static void layout(ToolShapedRecipe recipe, IRecipeLayoutBuilder builder, ICraftingGridHelper grid) {
        grid.createAndSetIngredients(builder, recipe.getIngredients(), recipe.getWidth(), recipe.getHeight());
        var output = recipe.getResultItem(Minecraft.getInstance().level.registryAccess());
        grid.createAndSetOutputs(builder, List.of(output));
        if (FluidContainerDisplayBinding.mayHaveBucketVariants(output)) {
            var variants = FluidContainerDisplayBinding.bucketVariants(output);
            if (!variants.isEmpty()) builder.addInvisibleIngredients(RecipeIngredientRole.OUTPUT).addItemStacks(variants);
        }
    }
}

package gregtech.compat.jei;

import gregtech.content.book.GTBooks;
import gregtech.content.recipe.FormConversionDisplay;
import gregtech.content.recipe.GuideBookCraftingRecipe;
import gregtech.content.recipe.ToolShapedRecipe;
import gregtech.content.recipe.ToolShapelessRecipe;
import gregtech.engine.fluid.FluidContainerDisplayBinding;
import java.util.List;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.ingredient.ICraftingGridHelper;
import mezz.jei.api.recipe.RecipeIngredientRole;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Shared crafting-grid layout helpers invoked by version-node {@code ToolCraftingDisplay}. */
final class ToolCraftingLayout {
    private ToolCraftingLayout() {}

    static void layoutGuideBook(IRecipeLayoutBuilder builder, ICraftingGridHelper grid) {
        var rocks = GuideBookCraftingRecipe.displayRocks();
        if (rocks.isEmpty()) return;
        builder.setShapeless();
        grid.createAndSetInputs(builder, List.of(List.of(new ItemStack(Items.BOOK)), rocks), 0, 0);
        grid.createAndSetOutputs(builder, List.of(GTBooks.guideStack()));
    }

    static int dimension(ToolShapelessRecipe recipe) {
        return FormConversionDisplay.hasLayout(recipe) ? 3 : 0;
    }

    static void layout(ToolShapelessRecipe recipe, IRecipeLayoutBuilder builder, ICraftingGridHelper grid) {
        var positioned = FormConversionDisplay.layout(recipe);
        var inputs = positioned.orElseGet(recipe::getIngredients);
        int size = positioned.isPresent() ? 3 : 0;
        grid.createAndSetIngredients(builder, inputs, size, size);
        grid.createAndSetOutputs(
                builder,
                List.of(recipe.getResultItem(Minecraft.getInstance().level.registryAccess())));
    }

    static void layout(ToolShapedRecipe recipe, IRecipeLayoutBuilder builder, ICraftingGridHelper grid) {
        grid.createAndSetIngredients(builder, recipe.getIngredients(), recipe.getWidth(), recipe.getHeight());
        var output = recipe.getResultItem(Minecraft.getInstance().level.registryAccess());
        grid.createAndSetOutputs(builder, List.of(output));
        if (FluidContainerDisplayBinding.mayHaveBucketVariants(output)) {
            var variants = FluidContainerDisplayBinding.bucketVariants(output);
            if (!variants.isEmpty()) {
                builder.addInvisibleIngredients(RecipeIngredientRole.OUTPUT).addItemStacks(variants);
            }
        }
    }
}

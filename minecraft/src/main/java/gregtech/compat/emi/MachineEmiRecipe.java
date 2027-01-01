package gregtech.compat.emi;

import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.WidgetHolder;
import gregtech.client.gui.RecipeGuiLayout;
import gregtech.content.recipe.CrucibleDisplayItems;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.recipe.*;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** Visible native item and fluid inputs, outputs and catalysts. */
public final class MachineEmiRecipe implements EmiRecipe {
    private final EmiRecipeCategory category;
    private final RecipeMap map;
    private final Recipe recipe;
    private final ResourceLocation id;
    private final List<EmiIngredient> inputs, catalysts;
    private final List<EmiStack> outputs;
    private final MachineIngredientResolver ingredients;
    private final boolean allowRecipeTree;

    public MachineEmiRecipe(
            EmiRecipeCategory category,
            RecipeMap map,
            Recipe recipe,
            ResourceLocation id,
            MachineIngredientResolver ingredients) {
        this(category, map, recipe, id, ingredients, !recipe.fakeRecipe);
    }

    public MachineEmiRecipe(
            EmiRecipeCategory category,
            RecipeMap map,
            Recipe recipe,
            ResourceLocation id,
            MachineIngredientResolver ingredients,
            boolean allowRecipeTree) {
        this.category = category;
        this.map = map;
        this.recipe = recipe;
        this.id = id;
        this.ingredients = ingredients;
        this.allowRecipeTree = allowRecipeTree && !recipe.fakeRecipe;
        var inputs = new ArrayList<EmiIngredient>();
        var catalysts = new ArrayList<EmiIngredient>();
        var outputs = new ArrayList<EmiStack>();
        boolean crucible = CrucibleDisplayItems.isCrucible(map);
        for (int i = 0; i < recipe.itemInputs.length; i++) {
            var stack = recipe.itemInputs[i];
            if (stack == null || stack.isEmpty()) continue;
            EmiIngredient ingredient = resolveItemInput(map, recipe, i, ingredients);
            (recipe.isCatalystInput(i) ? catalysts : inputs).add(ingredient);
        }
        ingredients.addFluidInputs(recipe, inputs, catalysts);
        for (int i = 0; i < recipe.itemOutputs.length; i++) {
            var stack = recipe.itemOutputs[i];
            if (stack != null && !stack.isEmpty()) {
                outputs.add(EmiStack.of(stack).setChance(recipe.getOutputChance(i) / 10000f));
                if (crucible) for (var alias : CrucibleDisplayItems.aliases(stack)) outputs.add(EmiStack.of(alias));
            }
        }
        for (var fluid : recipe.fluidOutputs) if (fluid != null && !fluid.isEmpty()) outputs.add(fluid(fluid));
        this.inputs = List.copyOf(inputs);
        this.catalysts = List.copyOf(catalysts);
        this.outputs = List.copyOf(outputs);
    }

    /** Resolves indexed EMI item input candidates using the single machine-recipe rule. */
    static EmiIngredient resolveItemInput(
            RecipeMap map, Recipe recipe, int index, MachineIngredientResolver ingredients) {
        var stack = recipe.itemInputs[index];
        if (stack == null || stack.isEmpty()) return EmiStack.EMPTY;
        if (CrucibleDisplayItems.isCrucible(map) && recipe.itemChoices(index) == null) {
            var search = new ArrayList<EmiStack>();
            search.add(EmiStack.of(stack.copyWithCount(1)));
            for (var alias : CrucibleDisplayItems.aliases(stack)) search.add(EmiStack.of(alias));
            return EmiSlots.candidates(search, stack.getCount());
        }
        return ingredients.ingredient(map, recipe, index);
    }

    /** Resolves visible EMI item input ingredient for a single recipe slot. */
    static EmiIngredient displayItemInput(
            RecipeMap map, Recipe recipe, int index, MachineIngredientResolver ingredients) {
        var stack = recipe.itemInputs[index];
        if (stack == null || stack.isEmpty()) return EmiStack.EMPTY;
        if (recipe.itemTag(index) != null && recipe.materialInputDisplay(index) == null) {
            return EmiIngredient.of(recipe.itemTag(index), stack.getCount());
        }
        return ingredients.ingredient(map, recipe, index);
    }

    static EmiStack fluid(FluidAmount stack) {
        return EmiBridge.fluidStack(stack);
    }

    /** Only the visible slot gets the GT icon; indexing and R/U retain the real fluid key/components. */
    private static EmiStack displayFluid(FluidAmount stack) {
        return EmiBridge.displayFluid(stack);
    }

    @Override
    public EmiRecipeCategory getCategory() {
        return category;
    }

    @Override
    public ResourceLocation getId() {
        return id;
    }

    @Override
    public List<EmiIngredient> getInputs() {
        return inputs;
    }

    @Override
    public List<EmiIngredient> getCatalysts() {
        return catalysts;
    }

    @Override
    public List<EmiStack> getOutputs() {
        return outputs;
    }

    @Override
    public boolean supportsRecipeTree() {
        return allowRecipeTree;
    }

    @Override
    public int getDisplayWidth() {
        return new RecipeGuiLayout(map, recipe).width();
    }

    @Override
    public int getDisplayHeight() {
        return new RecipeGuiLayout(map, recipe).height();
    }

    @Override
    public void addWidgets(WidgetHolder widgets) {
        var layout = new RecipeGuiLayout(map, recipe);
        // EMI may clamp the requested height. Fit drawing and slot hitboxes together.
        float scale = Math.min(
                1f,
                Math.min(widgets.getWidth() / (float) layout.width(), widgets.getHeight() / (float) layout.height()));
        float offset = (widgets.getWidth() - layout.width() * scale) / 2;
        widgets.addDrawable(0, 0, widgets.getWidth(), widgets.getHeight(), (graphics, mouseX, mouseY, delta) -> {
            graphics.pose().pushPose();
            try {
                graphics.pose().translate(offset, 0, 0);
                graphics.pose().scale(scale, scale, 1);
                layout.draw(graphics);
            } finally {
                graphics.pose().popPose();
            }
        });
        side(widgets, true, recipe.itemInputs, recipe.fluidInputs, scale, offset, layout);
        side(widgets, false, recipe.itemOutputs, recipe.fluidOutputs, scale, offset, layout);
    }

    private void side(
            WidgetHolder widgets,
            boolean input,
            ItemStack[] items,
            FluidAmount[] fluids,
            float scale,
            float offset,
            RecipeGuiLayout layout) {
        for (int i = 0; i < items.length; i++) {
            if (items[i] == null || items[i].isEmpty()) continue;
            var p = layout.point(input, false, i);
            int chance = input ? 0 : recipe.getOutputChance(i);
            EmiIngredient ingredient = input
                    ? displayItemInput(map, recipe, i, ingredients)
                    : EmiStack.of(items[i]).setChance(chance / 10000f);
            var slot = widgets.add(EmiSlots.fitted(ingredient, p.x() - 1, p.y() - 1, scale, offset));
            if (input && recipe.isCatalystInput(i))
                slot.catalyst(true).appendTooltip(Component.translatable("gt6ce.jei.catalyst"));
            if (input && !recipe.viewerInputNote(i).isEmpty())
                slot.appendTooltip(Component.translatable(recipe.viewerInputNote(i)));
            if (!input) {
                if (allowRecipeTree) slot.recipeContext(this);
                if (gregtech.engine.addon.ExclusiveOutputMaps.enabled(map))
                    slot.appendTooltip(Component.translatable("gt6ce.jei.chance", chance / 100.0));
            }
        }
        for (int i = 0; i < fluids.length; i++) {
            if (fluids[i] == null || fluids[i].isEmpty()) continue;
            var p = layout.point(input, true, i);
            EmiIngredient ingredient;
            if (input && recipe.hasFluidAlternatives(i)) {
                var choices = recipe.viewerFluidInputAlternatives(i);
                if (choices.size() == 1) ingredient = displayFluid(choices.get(0));
                else {
                    // Encode the real volume in the icon before normalizing the list members.
                    var options = choices.stream()
                            .map(member -> displayFluid(member).setAmount(1))
                            .toList();
                    ingredient = EmiSlots.candidates(options, fluids[i].amount());
                }
            } else if (input && recipe.fluidTag(i) != null) {
                ingredient = EmiIngredient.of(recipe.fluidTag(i), fluids[i].amount());
            } else ingredient = displayFluid(fluids[i]);
            var slot = widgets.add(EmiSlots.fitted(ingredient, p.x() - 1, p.y() - 1, scale, offset));
            if (input && (recipe.isCatalystFluidInput(i) || recipe.isPresenceFluidInput(i)))
                slot.catalyst(true)
                        .appendTooltip(Component.translatable(
                                recipe.isPresenceFluidInput(i) ? "gt6ce.jei.fluid_presence" : "gt6ce.jei.catalyst"));
            if (!input && allowRecipeTree) slot.recipeContext(this);
        }
    }
}

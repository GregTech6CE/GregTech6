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
    private final MachineEmiIngredients ingredients;
    private final boolean allowRecipeTree;

    public MachineEmiRecipe(
            EmiRecipeCategory category,
            RecipeMap map,
            Recipe recipe,
            ResourceLocation id,
            MachineEmiIngredients ingredients) {
        this(category, map, recipe, id, ingredients, !recipe.fakeRecipe);
    }

    public MachineEmiRecipe(
            EmiRecipeCategory category,
            RecipeMap map,
            Recipe recipe,
            ResourceLocation id,
            MachineEmiIngredients ingredients,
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
            EmiIngredient ingredient;
            if (crucible && recipe.itemChoices(i) == null) {
                var search = new ArrayList<EmiStack>();
                search.add(EmiStack.of(stack.copyWithCount(1)));
                for (var alias : CrucibleDisplayItems.aliases(stack)) search.add(EmiStack.of(alias));
                ingredient = new MachineEmiIngredient(search, stack.getCount());
            } else ingredient = ingredients.ingredient(map, recipe, i, false);
            (recipe.isCatalystInput(i) ? catalysts : inputs).add(ingredient);
        }
        for (int i = 0; i < recipe.fluidInputs.length; i++) {
            var fluid = recipe.fluidInputs[i];
            if (fluid == null || fluid.isEmpty()) continue;
            ((recipe.isCatalystFluidInput(i) || recipe.isPresenceFluidInput(i)) ? catalysts : inputs)
                    .add(ingredients.fluidIngredient(recipe, i));
        }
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
    /** Retain SlotWidget identity, recipe context, shortcuts and tooltips at the fitted coordinates. */
    private static final class FittedSlot extends dev.emi.emi.api.widget.SlotWidget {
        private final float scale, offset;
        private boolean drawing;

        private FittedSlot(EmiIngredient ingredient, int x, int y, float scale, float offset) {
            super(ingredient, x, y);
            this.scale = scale;
            this.offset = offset;
            drawBack(false);
        }

        @Override
        public dev.emi.emi.api.widget.Bounds getBounds() {
            var raw = super.getBounds();
            if (drawing) return raw;
            int left = (int) Math.floor(offset + raw.x() * scale), top = (int) Math.floor(raw.y() * scale);
            return new dev.emi.emi.api.widget.Bounds(
                    left,
                    top,
                    (int) Math.ceil(offset + raw.right() * scale) - left,
                    (int) Math.ceil(raw.bottom() * scale) - top);
        }

        @Override
        public boolean mouseClicked(int mouseX, int mouseY, int button) {
            if ((button == 0 || button == 1)
                    && getBounds().contains(mouseX, mouseY)
                    && stack instanceof MaterialUnitEmiIngredient unit
                    && unit.openSources()) return true;
            return super.mouseClicked(mouseX, mouseY, button);
        }

        @Override
        public void render(net.minecraft.client.gui.GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            graphics.pose().pushPose();
            drawing = true;
            try {
                graphics.pose().translate(offset, 0, 0);
                graphics.pose().scale(scale, scale, 1);
                super.render(
                        graphics, (int) Math.floor((mouseX - offset) / scale), (int) Math.floor(mouseY / scale), delta);
            } finally {
                drawing = false;
                graphics.pose().popPose();
            }
        }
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
            var ingredient = input
                    ? ingredients.ingredient(map, recipe, i, true)
                    : EmiStack.of(items[i]).setChance(chance / 10000f);
            var slot = widgets.add(new FittedSlot(ingredient, p.x() - 1, p.y() - 1, scale, offset));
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
                    ingredient = EmiIngredient.of(options, fluids[i].amount());
                }
            } else if (input && recipe.fluidTag(i) != null) {
                ingredient = EmiIngredient.of(recipe.fluidTag(i), fluids[i].amount());
            } else ingredient = displayFluid(fluids[i]);
            var slot = widgets.add(new FittedSlot(ingredient, p.x() - 1, p.y() - 1, scale, offset));
            if (input && (recipe.isCatalystFluidInput(i) || recipe.isPresenceFluidInput(i)))
                slot.catalyst(true)
                        .appendTooltip(Component.translatable(
                                recipe.isPresenceFluidInput(i) ? "gt6ce.jei.fluid_presence" : "gt6ce.jei.catalyst"));
            if (!input && allowRecipeTree) slot.recipeContext(this);
        }
    }
}

package gregtech.compat.emi;

import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.api.widget.GeneratedSlotWidget;
import dev.emi.emi.api.widget.SlotWidget;
import dev.emi.emi.api.widget.WidgetHolder;
import gregtech.client.gui.RecipeGuiLayout;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.recipe.ArcWelderRecipes;
import gregtech.content.recipe.ArcWelderRecipes.TemplateVariant;
import gregtech.content.recipe.ArcWelderRecipes.ViewerTemplate;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeMap;
import gregtech.platform.Mc;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.function.Function;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * Deterministic aggregated EMI display for dynamic EU Arc Welder rule templates.
 *
 * <p>Registers one entry per {@code (template, gasRoute)} (~52 entries total, plus the 13 static
 * non-dense structural wall rows) instead of expanding ~4,500 static pages. Input slots, output
 * slots, and the rendered {@link RecipeGuiLayout} energy/duration header cycle strictly in lockstep
 * across weldable materials starting from the representative entry, while {@link #getInputs()} and
 * {@link #getOutputs()} index every weldable material so {@code R}/{@code U} lookups always find
 * the matching template.</p>
 */
final class ArcWelderEmiRecipe implements EmiRecipe {
    private final EmiRecipeCategory category;
    private final RecipeMap map;
    private final ResourceLocation id;
    private final List<TemplateVariant> variants;
    private final List<EmiIngredient> inputs;
    private final List<EmiIngredient> catalysts;
    private final List<EmiStack> outputs;
    private final int unique;
    private final int displayWidth;
    private final int displayHeight;
    private int cachedLayoutIndex = -1;
    private RecipeGuiLayout cachedLayout;

    private ArcWelderEmiRecipe(
            EmiRecipeCategory category,
            RecipeMap map,
            ViewerTemplate template,
            MachineEmiIngredients ingredients) {
        this.category = category;
        this.map = map;
        this.variants = template.variants();
        this.id = Mc.gregtechId("/arc_welder/"
                + template.id()
                + "/"
                + template.gas().name().toLowerCase(Locale.ROOT));
        this.unique = id.hashCode();

        Recipe first = variants.get(0).recipe();
        var layout = new RecipeGuiLayout(map, first);
        this.displayWidth = layout.width();
        this.displayHeight = layout.height();

        var indexedInputs = new ArrayList<EmiIngredient>();
        var indexedCatalysts = new ArrayList<EmiIngredient>();
        for (int slot = 0; slot < first.itemInputs.length; slot++) {
            var sample = first.itemInputs[slot];
            if (sample == null || sample.isEmpty()) continue;
            if (first.isCatalystInput(slot)) {
                indexedCatalysts.add(EmiStack.of(sample));
                continue;
            }
            var slotStacks = new LinkedHashSet<EmiStack>();
            for (TemplateVariant variant : variants) {
                Recipe r = variant.recipe();
                if (slot < r.itemInputs.length && r.itemInputs[slot] != null && !r.itemInputs[slot].isEmpty()) {
                    var stack = r.itemInputs[slot];
                    slotStacks.add(EmiStack.of(stack.copyWithCount(1)));
                    for (var alias : gregtech.engine.material.MaterialDisplayBinding.alternatives(stack)) {
                        slotStacks.add(EmiStack.of(alias.copyWithCount(1)));
                    }
                }
            }
            if (!slotStacks.isEmpty()) {
                indexedInputs.add(new MachineEmiIngredient(List.copyOf(slotStacks), sample.getCount()));
            }
        }
        for (int f = 0; f < first.fluidInputs.length; f++) {
            var fluid = first.fluidInputs[f];
            if (fluid == null || fluid.isEmpty()) continue;
            indexedInputs.add(ingredients.fluidIngredient(first, f));
        }

        var indexedOutputs = new LinkedHashSet<EmiStack>();
        for (TemplateVariant variant : variants) {
            Recipe r = variant.recipe();
            for (var out : r.itemOutputs) {
                if (out != null && !out.isEmpty()) {
                    indexedOutputs.add(EmiStack.of(out));
                }
            }
        }

        this.inputs = List.copyOf(indexedInputs);
        this.catalysts = List.copyOf(indexedCatalysts);
        this.outputs = List.copyOf(indexedOutputs);
    }

    static int register(EmiRegistry registry, EmiRecipeCategory category, MachineEmiIngredients ingredients) {
        var templates = ArcWelderRecipes.viewerTemplates();
        for (ViewerTemplate template : templates) {
            registry.addRecipe(new ArcWelderEmiRecipe(category, MachineRecipeMaps.ArcWelder, template, ingredients));
        }
        return templates.size();
    }

    private int activeIndex() {
        return variants.size() <= 1 ? 0 : (int) Math.floorMod(System.currentTimeMillis() / 1000L, variants.size());
    }

    private RecipeGuiLayout activeLayout() {
        int idx = activeIndex();
        if (cachedLayout == null || cachedLayoutIndex != idx) {
            cachedLayout = new RecipeGuiLayout(map, variants.get(idx).recipe());
            cachedLayoutIndex = idx;
        }
        return cachedLayout;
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
        return false;
    }

    @Override
    public int getDisplayWidth() {
        return displayWidth;
    }

    @Override
    public int getDisplayHeight() {
        return displayHeight;
    }

    @Override
    public void addWidgets(WidgetHolder widgets) {
        Recipe representative = variants.get(0).recipe();
        var baseLayout = new RecipeGuiLayout(map, representative);
        float scale = Math.min(
                1f,
                Math.min(
                        widgets.getWidth() / (float) baseLayout.width(),
                        widgets.getHeight() / (float) baseLayout.height()));
        float offset = (widgets.getWidth() - baseLayout.width() * scale) / 2f;

        widgets.addDrawable(0, 0, widgets.getWidth(), widgets.getHeight(), (graphics, mouseX, mouseY, delta) -> {
            var liveLayout = activeLayout();
            graphics.pose().pushPose();
            try {
                graphics.pose().translate(offset, 0, 0);
                graphics.pose().scale(scale, scale, 1);
                liveLayout.draw(graphics);
            } finally {
                graphics.pose().popPose();
            }
        });

        // Item inputs
        for (int i = 0; i < representative.itemInputs.length; i++) {
            var sample = representative.itemInputs[i];
            if (sample == null || sample.isEmpty()) continue;
            var p = baseLayout.point(true, false, i);
            final int slotIdx = i;
            if (representative.isCatalystInput(i)) {
                var slot = widgets.add(new FittedSlot(EmiStack.of(sample), p.x() - 1, p.y() - 1, scale, offset));
                slot.catalyst(true).appendTooltip(Component.translatable("gt6ce.jei.catalyst"));
            } else {
                widgets.add(new FittedGeneratedSlot(
                        random -> EmiStack.of(variants.get(activeIndex()).recipe().itemInputs[slotIdx]),
                        unique,
                        p.x() - 1,
                        p.y() - 1,
                        scale,
                        offset));
            }
        }

        // Fluid input (shared across all variants of a template)
        for (int i = 0; i < representative.fluidInputs.length; i++) {
            var fluid = representative.fluidInputs[i];
            if (fluid == null || fluid.isEmpty()) continue;
            var p = baseLayout.point(true, true, i);
            EmiIngredient fluidWidgetIngredient;
            if (representative.hasFluidAlternatives(i)) {
                var choices = representative.viewerFluidInputAlternatives(i);
                if (choices.size() == 1) fluidWidgetIngredient = displayFluid(choices.get(0));
                else {
                    var options = choices.stream()
                            .map(member -> displayFluid(member).setAmount(1))
                            .toList();
                    fluidWidgetIngredient = EmiIngredient.of(options, fluid.getAmount());
                }
            } else {
                fluidWidgetIngredient = displayFluid(fluid);
            }
            widgets.add(new FittedSlot(fluidWidgetIngredient, p.x() - 1, p.y() - 1, scale, offset));
        }

        // Item output
        for (int i = 0; i < representative.itemOutputs.length; i++) {
            var sample = representative.itemOutputs[i];
            if (sample == null || sample.isEmpty()) continue;
            var p = baseLayout.point(false, false, i);
            final int outIdx = i;
            widgets.add(new FittedGeneratedSlot(
                            random -> EmiStack.of(variants.get(activeIndex()).recipe().itemOutputs[outIdx]),
                            unique,
                            p.x() - 1,
                            p.y() - 1,
                            scale,
                            offset))
                    .recipeContext(this);
        }
    }

//? if >=1.21.1 {
    /*private static EmiStack displayFluid(net.neoforged.neoforge.fluids.FluidStack stack) {
*///?} else {
    private static EmiStack displayFluid(net.minecraftforge.fluids.FluidStack stack) {
//?}
        var nativeStack = MachineEmiRecipe.fluid(stack);
        var client = net.minecraft.client.Minecraft.getInstance();
        if (client.level == null) return nativeStack;
        var display = gregtech.engine.fluid.FluidDisplayBinding.display(stack, client.level.registryAccess());
        return display.isEmpty() ? nativeStack : new FluidDisplayEmiStack(nativeStack, EmiStack.of(display));
    }

    private static final class FittedSlot extends SlotWidget {
        private final float scale;
        private final float offset;
        private boolean drawing;

        private FittedSlot(EmiIngredient ingredient, int x, int y, float scale, float offset) {
            super(ingredient, x, y);
            this.scale = scale;
            this.offset = offset;
            drawBack(false);
        }

        @Override
        public Bounds getBounds() {
            var raw = super.getBounds();
            if (drawing) return raw;
            int left = (int) Math.floor(offset + raw.x() * scale);
            int top = (int) Math.floor(raw.y() * scale);
            return new Bounds(
                    left,
                    top,
                    (int) Math.ceil(offset + raw.right() * scale) - left,
                    (int) Math.ceil(raw.bottom() * scale) - top);
        }

        @Override
        public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            graphics.pose().pushPose();
            drawing = true;
            try {
                graphics.pose().translate(offset, 0, 0);
                graphics.pose().scale(scale, scale, 1);
                super.render(
                        graphics,
                        (int) Math.floor((mouseX - offset) / scale),
                        (int) Math.floor(mouseY / scale),
                        delta);
            } finally {
                drawing = false;
                graphics.pose().popPose();
            }
        }
    }

    private static final class FittedGeneratedSlot extends GeneratedSlotWidget {
        private final float scale;
        private final float offset;
        private boolean drawing;

        private FittedGeneratedSlot(
                Function<Random, EmiIngredient> generator, int unique, int x, int y, float scale, float offset) {
            super(generator, unique, x, y);
            this.scale = scale;
            this.offset = offset;
            drawBack(false);
        }

        @Override
        public Bounds getBounds() {
            var raw = super.getBounds();
            if (drawing) return raw;
            int left = (int) Math.floor(offset + raw.x() * scale);
            int top = (int) Math.floor(raw.y() * scale);
            return new Bounds(
                    left,
                    top,
                    (int) Math.ceil(offset + raw.right() * scale) - left,
                    (int) Math.ceil(raw.bottom() * scale) - top);
        }

        @Override
        public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            graphics.pose().pushPose();
            drawing = true;
            try {
                graphics.pose().translate(offset, 0, 0);
                graphics.pose().scale(scale, scale, 1);
                super.render(
                        graphics,
                        (int) Math.floor((mouseX - offset) / scale),
                        (int) Math.floor(mouseY / scale),
                        delta);
            } finally {
                drawing = false;
                graphics.pose().popPose();
            }
        }
    }
}

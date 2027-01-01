package gregtech.compat.emi;

import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.WidgetHolder;
import gregtech.client.gui.RecipeGuiLayout;
import gregtech.compat.dynamic.CycleSpec;
import gregtech.compat.dynamic.ViewerCycleClock;
import gregtech.compat.dynamic.machine.DynamicMachineFamily;
import gregtech.compat.dynamic.machine.MachineDisplaySpec;
import gregtech.content.recipe.CrucibleDisplayItems;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidContainerDisplayBinding;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.LongSupplier;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Unified aggregated EMI display for a {@link MachineDisplaySpec} template owned by a
 * {@link DynamicMachineFamily}.
 *
 * <p>All variants in one template must share the same slot layout (non-empty item/fluid slot
 * positions) and slot catalyst/presence flags. Input slots (including variable catalysts), output
 * slots, and the rendered {@link RecipeGuiLayout} energy/duration header cycle strictly in lockstep
 * across variants via {@link ViewerCycleClock} and {@link EmiSlots}, while {@link #getInputs()},
 * {@link #getCatalysts()}, and {@link #getOutputs()} reuse {@link MachineEmiRecipe}'s slot
 * candidate resolution across every variant so {@code R}/{@code U} lookups match ordinary machine
 * pages. Per-variant differences in {@code viewerInputNote} or exclusive-output chance tooltips are
 * shown in full when {@link MachineEmiFocusLookup} expands a focused {@link MachineEmiRecipe}.</p>
 */
final class UnifiedMachineEmiRecipe implements EmiRecipe {
    private final EmiRecipeCategory category;
    private final MachineDisplaySpec spec;
    private final RecipeMap map;
    private final List<Recipe> variants;
    private final CycleSpec cycle;
    private final MachineIngredientResolver ingredients;
    private final LongSupplier clock;
    private final List<EmiIngredient> inputs;
    private final List<EmiIngredient> catalysts;
    private final List<EmiStack> outputs;
    private int displayWidth = -1;
    private int displayHeight = -1;
    private int cachedLayoutIndex = -1;
    private RecipeGuiLayout cachedLayout;

    UnifiedMachineEmiRecipe(
            EmiRecipeCategory category, MachineDisplaySpec spec, MachineIngredientResolver ingredients) {
        this(category, spec, ingredients, ViewerCycleClock.WALL_CLOCK_SECONDS);
    }

    UnifiedMachineEmiRecipe(
            EmiRecipeCategory category,
            MachineDisplaySpec spec,
            MachineIngredientResolver ingredients,
            LongSupplier clock) {
        this.category = Objects.requireNonNull(category, "category");
        this.spec = Objects.requireNonNull(spec, "spec");
        this.map = spec.recipeMap();
        this.variants = spec.variants();
        this.cycle = spec.cycleSpec();
        this.ingredients = Objects.requireNonNull(ingredients, "ingredients");
        this.clock = Objects.requireNonNull(clock, "clock");

        Recipe first = spec.representative();

        var indexedInputs = new ArrayList<EmiIngredient>();
        var indexedCatalysts = new ArrayList<EmiIngredient>();
        for (int slot = 0; slot < first.itemInputs.length; slot++) {
            var sample = first.itemInputs[slot];
            if (sample == null || sample.isEmpty()) continue;
            boolean catalystSlot = first.isCatalystInput(slot);
            var slotStacks = new ArrayList<EmiStack>();
            for (Recipe r : variants) {
                if (slot < r.itemInputs.length && r.itemInputs[slot] != null && !r.itemInputs[slot].isEmpty()) {
                    var resolved = MachineEmiRecipe.resolveItemInput(map, r, slot, ingredients);
                    slotStacks.addAll(resolved.getEmiStacks());
                }
            }
            if (!slotStacks.isEmpty()) {
                (catalystSlot ? indexedCatalysts : indexedInputs).add(EmiSlots.candidates(slotStacks, 1));
            }
        }
        if (allVariantsShareFluidInputs(variants)) {
            ingredients.addFluidInputs(first, indexedInputs, indexedCatalysts);
        } else {
            indexVaryingFluidInputs(variants, first, indexedInputs, indexedCatalysts);
        }

        boolean crucible = CrucibleDisplayItems.isCrucible(map);
        var indexedOutputs = new ArrayList<EmiStack>();
        for (Recipe r : variants) {
            for (int slot = 0; slot < r.itemOutputs.length; slot++) {
                var out = r.itemOutputs[slot];
                if (out != null && !out.isEmpty()) {
                    indexedOutputs.add(EmiStack.of(out).setChance(r.getOutputChance(slot) / 10000f));
                    if (crucible) {
                        for (var alias : CrucibleDisplayItems.aliases(out)) {
                            indexedOutputs.add(EmiStack.of(alias));
                        }
                    }
                }
            }
            for (var fluidOut : r.fluidOutputs) {
                if (fluidOut != null && !fluidOut.isEmpty()) {
                    indexedOutputs.add(MachineEmiRecipe.fluid(fluidOut));
                }
            }
        }

        this.inputs = List.copyOf(indexedInputs);
        this.catalysts = List.copyOf(indexedCatalysts);
        this.outputs = EmiSlots.distinct(indexedOutputs);
    }

    /**
     * Collects order-preserving deduplicated fluid and container {@link EmiStack}s per fluid input
     * slot across variants via {@link EmiSlots#candidates(List, long)} so each variant retains its
     * own fluid amount and visual-key deduplication stays aligned with {@link EmiSlots#distinct}.
     */
    private static void indexVaryingFluidInputs(
            List<Recipe> variants,
            Recipe first,
            List<EmiIngredient> indexedInputs,
            List<EmiIngredient> indexedCatalysts) {
        for (int slot = 0; slot < first.fluidInputs.length; slot++) {
            FluidAmount sample = normalizedFluid(first.fluidInputs[slot]);
            if (sample == null) continue;
            var fluids = new ArrayList<EmiStack>();
            var containers = new ArrayList<EmiStack>();
            boolean catalystSlot = first.isCatalystFluidInput(slot) || first.isPresenceFluidInput(slot);
            for (Recipe r : variants) {
                if (slot >= r.fluidInputs.length) continue;
                FluidAmount f = normalizedFluid(r.fluidInputs[slot]);
                if (f == null) continue;
                for (FluidAmount member : r.viewerFluidInputAlternatives(slot)) {
                    if (member == null || member.isEmpty()) continue;
                    fluids.add(EmiBridge.fluidStack(member));
                    for (var container : FluidContainerDisplayBinding.containers(member)) {
                        containers.add(EmiStack.of(container));
                    }
                }
            }
            if (!fluids.isEmpty()) {
                (catalystSlot ? indexedCatalysts : indexedInputs).add(EmiSlots.candidates(fluids, 1));
            }
            if (!containers.isEmpty()) {
                indexedCatalysts.add(EmiSlots.candidates(containers, 1));
            }
        }
    }

    static int register(
            EmiRegistry registry,
            EmiRecipeCategory category,
            DynamicMachineFamily family,
            MachineIngredientResolver ingredients) {
        var templates = family.viewerTemplates();
        for (MachineDisplaySpec template : templates) {
            registry.addRecipe(new UnifiedMachineEmiRecipe(category, template, ingredients));
        }
        return templates.size();
    }

    String familyId() {
        return spec.familyId();
    }

    RecipeMap recipeMap() {
        return map;
    }

    private int activeIndex() {
        return cycle.frameIndex(0, clock.getAsLong());
    }

    private RecipeGuiLayout activeLayout() {
        int idx = activeIndex();
        if (cachedLayout == null || cachedLayoutIndex != idx) {
            cachedLayout = new RecipeGuiLayout(map, variants.get(idx));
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
        return spec.id();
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

    private void ensureDisplaySize() {
        if (displayWidth < 0 || displayHeight < 0) {
            var layout = new RecipeGuiLayout(map, spec.representative());
            displayWidth = layout.width();
            displayHeight = layout.height();
        }
    }

    @Override
    public int getDisplayWidth() {
        ensureDisplaySize();
        return displayWidth;
    }

    @Override
    public int getDisplayHeight() {
        ensureDisplaySize();
        return displayHeight;
    }

    @Override
    public void addWidgets(WidgetHolder widgets) {
        Recipe representative = spec.representative();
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

        // Item inputs (both consumed inputs and catalysts cycle in lockstep when frames vary)
        for (int i = 0; i < representative.itemInputs.length; i++) {
            var sample = representative.itemInputs[i];
            if (sample == null || sample.isEmpty()) continue;
            var p = baseLayout.point(true, false, i);
            widgets.add(createItemInputSlot(i, p.x() - 1, p.y() - 1, scale, offset));
        }

        // Fluid inputs
        for (int i = 0; i < representative.fluidInputs.length; i++) {
            FluidAmount fluid = normalizedFluid(representative.fluidInputs[i]);
            if (fluid == null) continue;
            var p = baseLayout.point(true, true, i);
            BaseEmiSlotWidget slot;
            if (sameFluidInputAcrossVariants(variants, i, representative)) {
                slot = widgets.add(EmiSlots.fitted(
                        fluidInputWidget(representative, i, fluid), p.x() - 1, p.y() - 1, scale, offset));
            } else {
                // Keep each correlated frame a concrete EmiStack so SyncedCycleSlotWidget never
                // nests a MachineEmiIngredient with duplicate "Accepts" tooltips or nested clocks.
                var frames = new ArrayList<EmiIngredient>(variants.size());
                for (Recipe r : variants) {
                    FluidAmount f = i < r.fluidInputs.length ? normalizedFluid(r.fluidInputs[i]) : null;
                    frames.add(f == null ? EmiStack.EMPTY : EmiBridge.displayFluid(f));
                }
                slot = widgets.add(
                        EmiSlots.fittedCorrelated(cycle, 0, frames, true, p.x() - 1, p.y() - 1, scale, offset, clock));
            }
            if (representative.isCatalystFluidInput(i) || representative.isPresenceFluidInput(i)) {
                slot.catalyst(true)
                        .appendTooltip(Component.translatable(
                                representative.isPresenceFluidInput(i)
                                        ? "gt6ce.jei.fluid_presence"
                                        : "gt6ce.jei.catalyst"));
            }
        }

        // Item outputs
        boolean exclusiveOutput = gregtech.engine.addon.ExclusiveOutputMaps.enabled(map);
        for (int i = 0; i < representative.itemOutputs.length; i++) {
            var sample = representative.itemOutputs[i];
            if (sample == null || sample.isEmpty()) continue;
            var p = baseLayout.point(false, false, i);
            widgets.add(createItemOutputSlot(i, exclusiveOutput, p.x() - 1, p.y() - 1, scale, offset));
        }

        // Fluid outputs
        for (int i = 0; i < representative.fluidOutputs.length; i++) {
            FluidAmount fluid = normalizedFluid(representative.fluidOutputs[i]);
            if (fluid == null) continue;
            var p = baseLayout.point(false, true, i);
            var frames = new ArrayList<EmiIngredient>(variants.size());
            for (Recipe r : variants) {
                FluidAmount f = i < r.fluidOutputs.length ? normalizedFluid(r.fluidOutputs[i]) : null;
                frames.add(f == null ? EmiStack.EMPTY : EmiBridge.displayFluid(f));
            }
            widgets.add(EmiSlots.fittedCorrelated(cycle, 0, frames, false, p.x() - 1, p.y() - 1, scale, offset, clock));
        }
    }

    /** Creates the interactive slot widget for one item input (or catalyst) slot. */
    BaseEmiSlotWidget createItemInputSlot(int slotIndex, int x, int y, float scale, float offset) {
        Recipe representative = spec.representative();
        BaseEmiSlotWidget slot;
        if (sameItemInputAcrossVariants(variants, slotIndex, representative)) {
            slot = EmiSlots.fitted(
                    MachineEmiRecipe.displayItemInput(map, representative, slotIndex, ingredients),
                    x,
                    y,
                    scale,
                    offset);
        } else {
            var frames = new ArrayList<EmiIngredient>(variants.size());
            for (Recipe r : variants) {
                var stack = slotIndex < r.itemInputs.length ? r.itemInputs[slotIndex] : null;
                frames.add(stack == null || stack.isEmpty() ? EmiStack.EMPTY : EmiStack.of(stack));
            }
            slot = EmiSlots.fittedCorrelated(cycle, 0, frames, true, x, y, scale, offset, clock);
        }
        if (representative.isCatalystInput(slotIndex)) {
            slot.catalyst(true).appendTooltip(Component.translatable("gt6ce.jei.catalyst"));
        }
        String sharedNote = uniformViewerInputNote(variants, slotIndex);
        if (!sharedNote.isEmpty()) {
            slot.appendTooltip(Component.translatable(sharedNote));
        }
        return slot;
    }

    /** Creates the synchronized output slot widget for one item output slot. */
    BaseEmiSlotWidget createItemOutputSlot(
            int slotIndex, boolean exclusiveOutput, int x, int y, float scale, float offset) {
        Recipe representative = spec.representative();
        var frames = new ArrayList<EmiIngredient>(variants.size());
        int sharedChance = representative.getOutputChance(slotIndex);
        boolean uniformChance = true;
        for (Recipe r : variants) {
            var stack = slotIndex < r.itemOutputs.length ? r.itemOutputs[slotIndex] : null;
            int chance = r.getOutputChance(slotIndex);
            if (chance != sharedChance) uniformChance = false;
            frames.add(
                    stack == null || stack.isEmpty()
                            ? EmiStack.EMPTY
                            : EmiStack.of(stack).setChance(chance / 10000f));
        }
        var slot = EmiSlots.fittedCorrelated(cycle, 0, frames, false, x, y, scale, offset, clock);
        if (exclusiveOutput && uniformChance) {
            slot.appendTooltip(Component.translatable("gt6ce.jei.chance", sharedChance / 100.0));
        }
        return slot;
    }

    private static EmiIngredient fluidInputWidget(Recipe recipe, int index, FluidAmount fluid) {
        if (recipe.hasFluidAlternatives(index)) {
            var choices = recipe.viewerFluidInputAlternatives(index);
            if (choices.size() == 1) {
                return EmiBridge.displayFluid(choices.get(0));
            }
            var options = choices.stream()
                    .map(member -> EmiBridge.displayFluid(member).setAmount(1))
                    .toList();
            return EmiSlots.candidates(options, fluid.amount());
        }
        if (recipe.fluidTag(index) != null) {
            return EmiIngredient.of(recipe.fluidTag(index), fluid.amount());
        }
        return EmiBridge.displayFluid(fluid);
    }

    private static String uniformViewerInputNote(List<Recipe> variants, int slot) {
        String note = variants.get(0).viewerInputNote(slot);
        if (note.isEmpty()) {
            return "";
        }
        for (int i = 1; i < variants.size(); i++) {
            if (!note.equals(variants.get(i).viewerInputNote(slot))) {
                return "";
            }
        }
        return note;
    }

    private static boolean sameItemSlotSpec(Recipe a, Recipe b, int slot) {
        ItemStack sa = slot < a.itemInputs.length ? a.itemInputs[slot] : null;
        ItemStack sb = slot < b.itemInputs.length ? b.itemInputs[slot] : null;
        boolean emptyA = sa == null || sa.isEmpty();
        boolean emptyB = sb == null || sb.isEmpty();
        if (emptyA || emptyB) {
            return emptyA == emptyB;
        }
        if (!ItemStack.matches(sa, sb)) {
            return false;
        }
        if (a.isCatalystInput(slot) != b.isCatalystInput(slot)
                || a.allowsViewerAliases(slot) != b.allowsViewerAliases(slot)
                || !Objects.equals(a.itemChoices(slot), b.itemChoices(slot))
                || !Objects.equals(a.materialInputDisplay(slot), b.materialInputDisplay(slot))) {
            return false;
        }
        List<ItemStack> altA = a.viewerInputAlternatives(slot);
        List<ItemStack> altB = b.viewerInputAlternatives(slot);
        if (altA.size() != altB.size()) {
            return false;
        }
        for (int i = 0; i < altA.size(); i++) {
            ItemStack x = altA.get(i);
            ItemStack y = altB.get(i);
            if (!ItemStack.matches(x, y)) {
                return false;
            }
        }
        return true;
    }

    private static boolean sameItemInputAcrossVariants(List<Recipe> variants, int slot, Recipe first) {
        for (int i = 1; i < variants.size(); i++) {
            if (!sameItemSlotSpec(first, variants.get(i), slot)) {
                return false;
            }
        }
        return true;
    }

    private static @Nullable FluidAmount normalizedFluid(@Nullable FluidAmount fluid) {
        return fluid == null || fluid.isEmpty() ? null : fluid;
    }

    private static boolean sameFluidSlotSpec(Recipe a, Recipe b, int slot) {
        FluidAmount fa = slot < a.fluidInputs.length ? normalizedFluid(a.fluidInputs[slot]) : null;
        FluidAmount fb = slot < b.fluidInputs.length ? normalizedFluid(b.fluidInputs[slot]) : null;
        if (!Objects.equals(fa, fb)) {
            return false;
        }
        if (fa == null) {
            return true;
        }
        return Objects.equals(a.fluidChoices(slot), b.fluidChoices(slot))
                && a.isCatalystFluidInput(slot) == b.isCatalystFluidInput(slot)
                && a.isPresenceFluidInput(slot) == b.isPresenceFluidInput(slot);
    }

    private static boolean allVariantsShareFluidInputs(List<Recipe> variants) {
        if (variants.size() <= 1) {
            return true;
        }
        Recipe first = variants.get(0);
        for (int i = 1; i < variants.size(); i++) {
            Recipe other = variants.get(i);
            int maxSlots = Math.max(first.fluidInputs.length, other.fluidInputs.length);
            for (int s = 0; s < maxSlots; s++) {
                if (!sameFluidSlotSpec(first, other, s)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean sameFluidInputAcrossVariants(List<Recipe> variants, int slot, Recipe first) {
        for (int i = 1; i < variants.size(); i++) {
            if (!sameFluidSlotSpec(first, variants.get(i), slot)) {
                return false;
            }
        }
        return true;
    }
}

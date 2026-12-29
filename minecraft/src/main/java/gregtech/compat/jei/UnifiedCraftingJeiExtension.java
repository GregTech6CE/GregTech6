package gregtech.compat.jei;

import gregtech.compat.common.dynamic.CraftingDisplaySpec;
import gregtech.compat.common.dynamic.CycleSpec;
import gregtech.compat.common.dynamic.GridShape;
import gregtech.compat.common.dynamic.SlotSpec;
import gregtech.compat.common.dynamic.TransferPolicy;
import gregtech.compat.common.dynamic.ViewerCycleClock;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.ingredient.ICraftingGridHelper;
import mezz.jei.api.gui.ingredient.IRecipeSlotDrawable;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import org.jetbrains.annotations.Nullable;

/**
 * Version-neutral crafting extension helper for {@link DynamicSummaryJeiRecipe}, invoked by both
 * 1.20.1 Forge and 1.21.1 NeoForge {@code ToolCraftingDisplay} registrations.
 *
 * <p>Matches JEI's {@code CraftingGridHelper} slot placement across all grid dimensions, keeps real
 * input slots empty for {@link TransferPolicy#DISPLAY_ONLY} and cycled views so neither vanilla nor
 * GT advanced crafting tables can pull mismatched placeholders, preserves native JEI multi-candidate
 * and {@code #tag} badges/tooltips on uncorrelated slots, and drives jitter-free synchronized
 * multi-slot playback from {@link CycleSpec} via {@code createDisplayOverrides()}.</p>
 */
final class UnifiedCraftingJeiExtension {
    private static final long MIN_ADVANCE_NANOS = 500_000_000L;
    private static final Map<IRecipeSlotDrawable, LayoutStepState> LAYOUT_STEPS =
            Collections.synchronizedMap(new WeakHashMap<>());

    private static final class LayoutStepState {
        long step;
        long lastAdvanceNanos;

        LayoutStepState(long step, long lastAdvanceNanos) {
            this.step = step;
            this.lastAdvanceNanos = lastAdvanceNanos;
        }
    }

    private UnifiedCraftingJeiExtension() {}

    static int width(DynamicSummaryJeiRecipe recipe) {
        return layoutDimensions(recipe.spec())[0];
    }

    static int height(DynamicSummaryJeiRecipe recipe) {
        return layoutDimensions(recipe.spec())[1];
    }

    static void layout(
            DynamicSummaryJeiRecipe recipe,
            IRecipeLayoutBuilder builder,
            ICraftingGridHelper grid,
            IFocusGroup focuses) {
        CraftingDisplaySpec spec = recipe.spec();
        boolean useDisplayOverrides = usesDisplayOverrides(spec);
        GridShape shape = spec.shape();

        if (shape instanceof GridShape.Shapeless shapeless) {
            builder.setShapeless();
            if (useDisplayOverrides) {
                grid.createAndSetInputs(builder, Collections.nCopies(shapeless.slotCount(), List.of()), 0, 0);
                grid.createAndSetOutputs(builder, List.of());
                return;
            }
            var slotInputs = new ArrayList<List<ItemStack>>(shapeless.slotCount());
            for (SlotSpec slot : spec.inputs()) {
                slotInputs.add(resolveStaticStacks(slot));
            }
            grid.createAndSetInputs(builder, slotInputs, 0, 0);
            grid.createAndSetOutputs(builder, staticOutputs(spec));
            return;
        }

        int[] dims = layoutDimensions(spec);
        int width = dims[0];
        int height = dims[1];
        if (useDisplayOverrides) {
            grid.createAndSetInputs(builder, Collections.nCopies(width * height, List.of()), width, height);
            grid.createAndSetOutputs(builder, List.of());
            return;
        }
        var slotInputs = new ArrayList<List<ItemStack>>(width * height);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                slotInputs.add(resolveStaticStacks(spec.inputs().get(y * 3 + x)));
            }
        }
        grid.createAndSetInputs(builder, slotInputs, width, height);
        grid.createAndSetOutputs(builder, staticOutputs(spec));
    }

    static void onDisplayedIngredientsUpdate(
            DynamicSummaryJeiRecipe recipe, List<IRecipeSlotDrawable> recipeSlots, IFocusGroup focuses) {
        long step = nextLayoutStep(recipeSlots, ViewerCycleClock.currentStep(), System.nanoTime());
        applyDisplayOverrides(recipe.spec(), recipeSlots, step);
    }

    /**
     * Advances a layout's correlated cycle step monotonically on JEI's 20-tick {@code CycleTicker}
     * updates so tick jitter never skips or duplicates frames and holding Shift pauses and resumes
     * cleanly from the exact next frame.
     */
    static long nextLayoutStep(List<IRecipeSlotDrawable> recipeSlots, long initialStep, long nowNanos) {
        if (recipeSlots.isEmpty()) {
            return initialStep;
        }
        IRecipeSlotDrawable key = recipeSlots.get(0);
        synchronized (LAYOUT_STEPS) {
            LayoutStepState state = LAYOUT_STEPS.get(key);
            if (state == null) {
                LAYOUT_STEPS.put(key, new LayoutStepState(initialStep, nowNanos));
                return initialStep;
            }
            if (nowNanos - state.lastAdvanceNanos >= MIN_ADVANCE_NANOS) {
                state.step++;
                state.lastAdvanceNanos = nowNanos;
            }
            return state.step;
        }
    }

    static void applyDisplayOverrides(CraftingDisplaySpec spec, List<IRecipeSlotDrawable> recipeSlots, long step) {
        if (!usesDisplayOverrides(spec)) {
            return;
        }
        var inputSlots = slotsWithRole(recipeSlots, RecipeIngredientRole.INPUT);
        var outputSlot = firstSlotWithRole(recipeSlots, RecipeIngredientRole.OUTPUT);
        for (IRecipeSlotDrawable slot : inputSlots) {
            slot.clearDisplayOverrides();
        }
        if (outputSlot != null) {
            outputSlot.clearDisplayOverrides();
        }

        CycleSpec.CorrelatedFrames.Frame frame = null;
        if (spec.cycle() instanceof CycleSpec.CorrelatedFrames correlated && correlated.frameCount() > 0) {
            frame = correlated.frame(spec.id().hashCode(), step);
        }

        List<SlotSpec> inputs = spec.inputs();
        for (int i = 0; i < inputs.size(); i++) {
            int gridIndex = displayGridIndex(spec, i);
            if (gridIndex < 0 || gridIndex >= inputSlots.size()) {
                continue;
            }
            List<ItemStack> overrideStacks = resolveOverrideStacks(inputs.get(i), frame);
            if (overrideStacks.size() == 1) {
                inputSlots.get(gridIndex).createDisplayOverrides().addItemStack(overrideStacks.get(0));
            } else if (!overrideStacks.isEmpty()) {
                inputSlots.get(gridIndex).createDisplayOverrides().addItemStacks(overrideStacks);
            }
        }

        if (outputSlot != null) {
            ItemStack output = frame != null ? frame.output() : spec.output();
            if (!output.isEmpty()) {
                outputSlot.createDisplayOverrides().addItemStack(output.copy());
            }
        }
    }

    static long currentStepSeconds() {
        return ViewerCycleClock.currentStep();
    }

    private static boolean usesDisplayOverrides(CraftingDisplaySpec spec) {
        return spec.transferPolicy() == TransferPolicy.DISPLAY_ONLY || spec.cycle() != null;
    }

    static int[] layoutDimensions(CraftingDisplaySpec spec) {
        GridShape shape = spec.shape();
        if (shape instanceof GridShape.Shapeless) {
            return new int[] {0, 0};
        }
        GridShape.Shaped shaped = (GridShape.Shaped) shape;
        if (shaped.forceFullGrid()) {
            return new int[] {3, 3};
        }
        int width = shaped.width();
        int height = shaped.height();
        List<SlotSpec> inputs = spec.inputs();
        for (int i = 0; i < inputs.size(); i++) {
            if (inputs.get(i).isEmpty()) {
                continue;
            }
            int x = i % 3;
            int y = i / 3;
            if (x >= width || y >= height) {
                return new int[] {3, 3};
            }
        }
        return new int[] {width, height};
    }

    static int displayGridIndex(CraftingDisplaySpec spec, int slotIndex) {
        GridShape shape = spec.shape();
        if (shape instanceof GridShape.Shapeless shapeless) {
            int count = shapeless.slotCount();
            if (slotIndex < 0 || slotIndex >= count) {
                return -1;
            }
            int box = count > 4 ? 3 : count > 1 ? 2 : 1;
            return craftingGridIndex(slotIndex, box, box);
        }
        int[] dims = layoutDimensions(spec);
        int width = dims[0];
        int height = dims[1];
        int x = slotIndex % 3;
        int y = slotIndex / 3;
        if (slotIndex < 0 || x >= width || y >= height) {
            return -1;
        }
        return craftingGridIndex(y * width + x, width, height);
    }

    /**
     * Exact mirror of JEI's {@code CraftingGridHelper.getCraftingIndex(i, width, height)} across
     * both JEI 15 (1.20.1) and JEI 19 (1.21.1).
     */
    static int craftingGridIndex(int compactIndex, int width, int height) {
        if (width == 1) {
            if (height == 3 || height == 2) {
                return compactIndex * 3 + 1;
            }
            return 4;
        }
        if (height == 1) {
            return compactIndex + 3;
        }
        if (width == 2) {
            int idx = compactIndex;
            if (compactIndex > 1) {
                idx++;
                if (compactIndex > 3) {
                    idx++;
                }
            }
            return idx;
        }
        if (height == 2) {
            return compactIndex + 3;
        }
        return compactIndex;
    }

    private static List<ItemStack> staticOutputs(CraftingDisplaySpec spec) {
        return spec.output().isEmpty() ? List.of() : List.of(spec.output().copy());
    }

    private static List<ItemStack> resolveStaticStacks(SlotSpec slot) {
        if (slot instanceof SlotSpec.Empty) {
            return List.of();
        }
        if (slot instanceof SlotSpec.Exact exact) {
            return exact.stack().isEmpty() ? List.of() : List.of(exact.stack().copy());
        }
        if (slot instanceof SlotSpec.Tag tag) {
            return resolveTagStacks(tag);
        }
        if (slot instanceof SlotSpec.Candidates candidates) {
            return copyNonEmpty(candidates.stacks());
        }
        if (slot instanceof SlotSpec.Cycled cycled) {
            return copyNonEmpty(cycled.indexStacks());
        }
        throw new AssertionError("Unhandled SlotSpec: " + slot);
    }

    /**
     * Resolves display-override stacks for one slot. Uncorrelated {@link SlotSpec.Tag} and
     * {@link SlotSpec.Candidates} slots expose their full candidate list so JEI preserves native
     * {@code #tag} tooltips, candidate icon grids, corner badges, and Shift-pause cycling, while
     * correlated {@link SlotSpec.Cycled} slots expose the single synchronized frame stack.
     */
    static List<ItemStack> resolveOverrideStacks(SlotSpec slot, @Nullable CycleSpec.CorrelatedFrames.Frame frame) {
        if (slot instanceof SlotSpec.Empty) {
            return List.of();
        }
        if (slot instanceof SlotSpec.Exact exact) {
            return exact.stack().isEmpty() ? List.of() : List.of(exact.stack().copy());
        }
        if (slot instanceof SlotSpec.Tag tag) {
            return resolveTagStacks(tag);
        }
        if (slot instanceof SlotSpec.Candidates candidates) {
            return copyNonEmpty(candidates.stacks());
        }
        SlotSpec.Cycled cycled = (SlotSpec.Cycled) slot;
        if (frame != null && cycled.cycleSlotIndex() < frame.inputs().size()) {
            ItemStack stack = frame.inputAt(cycled.cycleSlotIndex());
            return stack.isEmpty() ? List.of() : List.of(stack.copy());
        }
        return copyNonEmpty(cycled.indexStacks());
    }

    private static List<ItemStack> resolveTagStacks(SlotSpec.Tag tag) {
        if (!tag.previewStacks().isEmpty()) {
            return copyNonEmpty(tag.previewStacks());
        }
        ItemStack[] items = Ingredient.of(tag.tag()).getItems();
        if (items.length == 0) {
            return List.of();
        }
        var result = new ArrayList<ItemStack>(items.length);
        for (ItemStack item : items) {
            if (!item.isEmpty()) {
                result.add(item.copy());
            }
        }
        return result;
    }

    private static List<ItemStack> copyNonEmpty(List<ItemStack> stacks) {
        if (stacks.isEmpty()) {
            return List.of();
        }
        var result = new ArrayList<ItemStack>(stacks.size());
        for (ItemStack stack : stacks) {
            if (!stack.isEmpty()) {
                result.add(stack.copy());
            }
        }
        return result;
    }

    private static List<IRecipeSlotDrawable> slotsWithRole(
            List<IRecipeSlotDrawable> recipeSlots, RecipeIngredientRole role) {
        var result = new ArrayList<IRecipeSlotDrawable>(9);
        for (IRecipeSlotDrawable slot : recipeSlots) {
            if (slot.getRole() == role) {
                result.add(slot);
            }
        }
        return result;
    }

    private static @Nullable IRecipeSlotDrawable firstSlotWithRole(
            List<IRecipeSlotDrawable> recipeSlots, RecipeIngredientRole role) {
        for (IRecipeSlotDrawable slot : recipeSlots) {
            if (slot.getRole() == role) {
                return slot;
            }
        }
        return null;
    }
}

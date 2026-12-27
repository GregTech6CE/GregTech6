package gregtech.compat.jei;

import gregtech.compat.common.dynamic.CraftingDisplaySpec;
import gregtech.compat.common.dynamic.CycleSpec;
import gregtech.compat.common.dynamic.GridShape;
import gregtech.compat.common.dynamic.SlotSpec;
import gregtech.compat.common.dynamic.TransferPolicy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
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
 * <p>Respects {@link GridShape} geometry (shapeless vs exact shaped dimensions), keeps real input
 * slots empty for {@link TransferPolicy#DISPLAY_ONLY} and cycled views so neither vanilla crafting
 * tables nor GT advanced crafting tables can pull mismatched placeholders, and drives synchronized
 * multi-slot playback from {@link CycleSpec} via {@code createDisplayOverrides()}.</p>
 */
final class UnifiedCraftingJeiExtension {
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
        applyDisplayOverrides(recipe.spec(), recipeSlots, currentStepSeconds());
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
            ItemStack override = resolveOverrideStack(inputs.get(i), frame, step);
            if (!override.isEmpty()) {
                inputSlots.get(gridIndex).createDisplayOverrides().addItemStack(override);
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
        return Math.floorDiv(System.currentTimeMillis(), 1000L);
    }

    private static boolean usesDisplayOverrides(CraftingDisplaySpec spec) {
        return spec.transferPolicy() == TransferPolicy.DISPLAY_ONLY || spec.cycle() != null;
    }

    static int[] layoutDimensions(CraftingDisplaySpec spec) {
        GridShape shape = spec.shape();
        if (shape instanceof GridShape.Shapeless) {
            return new int[] {0, 0};
        }
        if (shape instanceof GridShape.Shaped shaped) {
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
        return new int[] {3, 3};
    }

    static int displayGridIndex(CraftingDisplaySpec spec, int slotIndex) {
        GridShape shape = spec.shape();
        if (shape instanceof GridShape.Shapeless shapeless) {
            int count = shapeless.slotCount();
            if (count == 1) {
                return 0;
            }
            int boxWidth = count <= 4 ? 2 : 3;
            return (slotIndex / boxWidth) * 3 + (slotIndex % boxWidth);
        }
        int[] dims = layoutDimensions(spec);
        int width = dims[0];
        int height = dims[1];
        int x = slotIndex % 3;
        int y = slotIndex / 3;
        if (width == 3 && height == 3) {
            return slotIndex;
        }
        if (x >= width || y >= height) {
            return -1;
        }
        int offsetX = width == 1 ? 1 : 0;
        int offsetY = height == 1 ? 1 : 0;
        return (y + offsetY) * 3 + (x + offsetX);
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
        return List.of();
    }

    private static ItemStack resolveOverrideStack(
            SlotSpec slot, @Nullable CycleSpec.CorrelatedFrames.Frame frame, long step) {
        if (slot instanceof SlotSpec.Empty) {
            return ItemStack.EMPTY;
        }
        if (slot instanceof SlotSpec.Exact exact) {
            return exact.stack().isEmpty() ? ItemStack.EMPTY : exact.stack().copy();
        }
        if (slot instanceof SlotSpec.Tag tag) {
            return pickForStep(resolveTagStacks(tag), step);
        }
        if (slot instanceof SlotSpec.Candidates candidates) {
            return pickForStep(copyNonEmpty(candidates.stacks()), step);
        }
        if (slot instanceof SlotSpec.Cycled cycled) {
            if (frame != null && cycled.cycleSlotIndex() < frame.inputs().size()) {
                ItemStack stack = frame.inputAt(cycled.cycleSlotIndex());
                return stack.isEmpty() ? ItemStack.EMPTY : stack.copy();
            }
            return pickForStep(copyNonEmpty(cycled.indexStacks()), step);
        }
        return ItemStack.EMPTY;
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
            if (item != null && !item.isEmpty()) {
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
            if (stack != null && !stack.isEmpty()) {
                result.add(stack.copy());
            }
        }
        return result;
    }

    private static ItemStack pickForStep(List<ItemStack> stacks, long step) {
        if (stacks.isEmpty()) {
            return ItemStack.EMPTY;
        }
        int index = (int) Math.floorMod(step, (long) stacks.size());
        return stacks.get(index).copy();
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

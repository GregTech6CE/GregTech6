package gregtech.compat.jei;

import gregtech.content.recipe.WireMergeCraftingRecipe;
import gregtech.content.recipe.WireRecipePatterns;
import gregtech.content.recipe.WireSizeRules;
import gregtech.content.recipe.WireSplitCraftingRecipe;
import gregtech.engine.energy.WireSpec;
import gregtech.platform.Mc;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.ingredient.ICraftingGridHelper;
import mezz.jei.api.gui.ingredient.IRecipeSlotDrawable;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.advanced.ISimpleRecipeManagerPlugin;
import mezz.jei.api.registration.IAdvancedRegistration;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
//? if >=1.21.1 {
/*import net.minecraft.world.item.crafting.RecipeHolder;
*///?}

/**
 * JEI dynamic lookup and layout for {@link WireMergeCraftingRecipe} and
 * {@link WireSplitCraftingRecipe} in the vanilla crafting category.
 *
 * <p>Deterministic layouts (unique merge partitions such as {@code 2x = 1x + 1x}, and {@code >1x}
 * splits) populate real slot ingredients so JEI crafting transfer works natively. Multi-partition
 * dynamic layouts use {@code onDisplayedIngredientsUpdate} + {@code createDisplayOverrides()} so
 * each slot renders one stack (or stays blank) per cycle without candidate badges on empty cells or
 * duplicate stacks in slot hover tooltips.</p>
 */
final class WireSizeJeiPlugin {
    private static final ResourceLocation MERGE_ID = Mc.gregtechId("wires/merge");
    private static final ResourceLocation SPLIT_ID = Mc.gregtechId("wires/split");

    private enum MergeViewKind {
        FIXED_TARGET,
        FIXED_BASE
    }

    private record MergeView(MergeViewKind kind, String family, int size, List<int[]> partitions) {}

    private WireSizeJeiPlugin() {}

    static void registerPlugin(IAdvancedRegistration registration) {
        registration.addTypedRecipeManagerPlugin(RecipeTypes.CRAFTING, new Lookup());
    }

    static void layoutMerge(IRecipeLayoutBuilder builder, ICraftingGridHelper grid, IFocusGroup focuses) {
        builder.setShapeless();
        MergeView view = resolveMergeView(focuses);
        if (view == null) {
            grid.createAndSetInputs(builder, Collections.nCopies(WireRecipePatterns.MAX_GRID_SLOTS, List.of()), 3, 3);
            grid.createAndSetOutputs(builder, List.of());
            return;
        }
        if (view.kind() == MergeViewKind.FIXED_TARGET) {
            Item resultItem = WireSizeRules.wireItem(view.family(), view.size());
            if (view.partitions().size() == 1) {
                grid.createAndSetInputs(builder, deterministicInputs(view.family(), view.partitions().get(0)), 3, 3);
            } else {
                grid.createAndSetInputs(
                        builder, Collections.nCopies(WireRecipePatterns.MAX_GRID_SLOTS, List.of()), 3, 3);
            }
            grid.createAndSetOutputs(builder, resultItem == null ? List.of() : List.of(new ItemStack(resultItem)));
            return;
        }
        grid.createAndSetInputs(builder, Collections.nCopies(WireRecipePatterns.MAX_GRID_SLOTS, List.of()), 3, 3);
        Item baseItem = WireSizeRules.wireItem(view.family(), view.size());
        if (baseItem != null) {
            builder.addInvisibleIngredients(RecipeIngredientRole.INPUT).addItemStack(new ItemStack(baseItem));
        }
        grid.createAndSetOutputs(builder, List.of());
    }

    static void updateMerge(List<IRecipeSlotDrawable> recipeSlots, IFocusGroup focuses) {
        MergeView view = resolveMergeView(focuses);
        if (view == null) return;
        if (view.kind() == MergeViewKind.FIXED_TARGET && view.partitions().size() <= 1) return;

        var inputSlots = slotsWithRole(recipeSlots, RecipeIngredientRole.INPUT);
        var outputSlot = firstSlotWithRole(recipeSlots, RecipeIngredientRole.OUTPUT);
        if (inputSlots.size() < WireRecipePatterns.MAX_GRID_SLOTS || outputSlot == null) return;

        if (view.kind() == MergeViewKind.FIXED_TARGET) {
            int[] parts = view.partitions()
                    .get(ThreadLocalRandom.current().nextInt(view.partitions().size()));
            applyMergeInputs(inputSlots, view.family(), parts);
            return;
        }
        var sample = WireRecipePatterns.sampleMergeUsing(
                view.size(), familySizes(view.family()).keySet(), ThreadLocalRandom.current());
        if (sample == null) return;
        Item outItem = WireSizeRules.wireItem(view.family(), sample.outputSize());
        if (outItem != null && applyMergeInputs(inputSlots, view.family(), sample.inputs())) {
            outputSlot.clearDisplayOverrides();
            outputSlot.createDisplayOverrides().addItemStack(new ItemStack(outItem));
        }
    }

    static void layoutSplit(IRecipeLayoutBuilder builder, ICraftingGridHelper grid, IFocusGroup focuses) {
        builder.setShapeless();
        var inputSpec = focusedBareWire(focuses, RecipeIngredientRole.INPUT);
        if (inputSpec != null && inputSpec.size() > WireRecipePatterns.MIN_SIZE) {
            Item big = WireSizeRules.wireItem(inputSpec.id(), inputSpec.size());
            Item oneX = WireSizeRules.wireItem(inputSpec.id(), WireRecipePatterns.MIN_SIZE);
            if (big != null && oneX != null) {
                grid.createAndSetInputs(builder, List.of(List.of(new ItemStack(big))), 0, 0);
                grid.createAndSetOutputs(builder, List.of(new ItemStack(oneX, inputSpec.size())));
            }
            return;
        }
        var outputSpec = focusedBareWire(focuses, RecipeIngredientRole.OUTPUT);
        String family = outputSpec != null ? outputSpec.id() : firstCompleteFamily();
        if (family == null) return;
        Item oneX = WireSizeRules.wireItem(family, WireRecipePatterns.MIN_SIZE);
        if (oneX == null) return;

        var inputs = new ArrayList<ItemStack>();
        int initialCount = 0;
        for (int size = WireRecipePatterns.MIN_SIZE + 1; size <= WireRecipePatterns.MAX_SIZE; size++) {
            Item big = WireSizeRules.wireItem(family, size);
            if (big == null) continue;
            inputs.add(new ItemStack(big));
            if (initialCount == 0) initialCount = size;
        }
        if (inputs.isEmpty()) return;
        // 3x3 keeps the 15 distinct larger wire inputs in slot 0 while output count tracks it via displayOverrides.
        grid.createAndSetInputs(builder, List.of(inputs), 3, 3);
        grid.createAndSetOutputs(builder, List.of(new ItemStack(oneX, initialCount)));
    }

    static void updateSplit(List<IRecipeSlotDrawable> recipeSlots, IFocusGroup focuses) {
        var focusedInput = focusedBareWire(focuses, RecipeIngredientRole.INPUT);
        if (focusedInput != null && focusedInput.size() > WireRecipePatterns.MIN_SIZE) return;

        var inputSlot = firstSlotWithRole(recipeSlots, RecipeIngredientRole.INPUT);
        var outputSlot = firstSlotWithRole(recipeSlots, RecipeIngredientRole.OUTPUT);
        if (inputSlot == null || outputSlot == null) return;

        ItemStack displayed = inputSlot.getDisplayedItemStack().orElse(ItemStack.EMPTY);
        WireSpec spec = WireSizeRules.bareWireSpec(displayed);
        if (spec == null || spec.size() <= WireRecipePatterns.MIN_SIZE) return;
        Item oneX = WireSizeRules.wireItem(spec.id(), WireRecipePatterns.MIN_SIZE);
        if (oneX == null) return;

        outputSlot.clearDisplayOverrides();
        outputSlot.createDisplayOverrides().addItemStack(new ItemStack(oneX, spec.size()));
    }

    private static MergeView resolveMergeView(IFocusGroup focuses) {
        var outputSpec = focusedBareWire(focuses, RecipeIngredientRole.OUTPUT);
        if (outputSpec != null && outputSpec.size() > WireRecipePatterns.MIN_SIZE) {
            var partitions = WireRecipePatterns.mergePartitionsForTarget(
                    outputSpec.size(), familySizes(outputSpec.id()).keySet());
            return new MergeView(MergeViewKind.FIXED_TARGET, outputSpec.id(), outputSpec.size(), partitions);
        }
        var inputSpec = focusedBareWire(focuses, RecipeIngredientRole.INPUT);
        if (inputSpec != null && inputSpec.size() < WireRecipePatterns.MAX_SIZE) {
            return new MergeView(MergeViewKind.FIXED_BASE, inputSpec.id(), inputSpec.size(), List.of());
        }
        String fallback = firstCompleteFamily();
        if (fallback == null) return null;
        var partitions = WireRecipePatterns.mergePartitionsForTarget(2, familySizes(fallback).keySet());
        return new MergeView(MergeViewKind.FIXED_TARGET, fallback, 2, partitions);
    }

    private static List<List<ItemStack>> deterministicInputs(String family, int[] parts) {
        var slots = new ArrayList<List<ItemStack>>(WireRecipePatterns.MAX_GRID_SLOTS);
        for (int i = 0; i < WireRecipePatterns.MAX_GRID_SLOTS; i++) {
            Item wire = i < parts.length ? WireSizeRules.wireItem(family, parts[i]) : null;
            slots.add(wire == null ? List.of() : List.of(new ItemStack(wire)));
        }
        return slots;
    }

    private static boolean applyMergeInputs(List<IRecipeSlotDrawable> inputSlots, String family, int[] parts) {
        Item[] items = new Item[parts.length];
        for (int i = 0; i < parts.length; i++) {
            Item wire = WireSizeRules.wireItem(family, parts[i]);
            if (wire == null) return false;
            items[i] = wire;
        }
        for (int slot = 0; slot < WireRecipePatterns.MAX_GRID_SLOTS; slot++) {
            var drawable = inputSlots.get(slot);
            drawable.clearDisplayOverrides();
            if (slot < items.length) {
                drawable.createDisplayOverrides().addItemStack(new ItemStack(items[slot]));
            }
        }
        return true;
    }

    private static List<IRecipeSlotDrawable> slotsWithRole(
            List<IRecipeSlotDrawable> recipeSlots, RecipeIngredientRole role) {
        var result = new ArrayList<IRecipeSlotDrawable>(WireRecipePatterns.MAX_GRID_SLOTS);
        for (var slot : recipeSlots) {
            if (slot.getRole() == role) result.add(slot);
        }
        return result;
    }

    private static IRecipeSlotDrawable firstSlotWithRole(
            List<IRecipeSlotDrawable> recipeSlots, RecipeIngredientRole role) {
        for (var slot : recipeSlots) {
            if (slot.getRole() == role) return slot;
        }
        return null;
    }

    private static WireSpec focusedBareWire(IFocusGroup focuses, RecipeIngredientRole role) {
        return focuses.getItemStackFocuses(role)
                .map(focus -> WireSizeRules.bareWireSpec(focus.getTypedValue().getIngredient()))
                .filter(spec -> spec != null)
                .findFirst()
                .orElse(null);
    }

    private static String firstCompleteFamily() {
        for (var entry : WireSizeRules.bareWireFamilies().entrySet()) {
            var sizes = entry.getValue();
            if (sizes.containsKey(1) && sizes.containsKey(2)) return entry.getKey();
        }
        return null;
    }

    private static Map<Integer, Item> familySizes(String family) {
        Map<Integer, Item> sizes = WireSizeRules.bareWireFamilies().get(family);
        return sizes == null ? Map.of() : sizes;
    }

    private static boolean canSplitToOne(String family) {
        Map<Integer, Item> sizes = familySizes(family);
        if (!sizes.containsKey(WireRecipePatterns.MIN_SIZE)) return false;
        for (int size = WireRecipePatterns.MIN_SIZE + 1; size <= WireRecipePatterns.MAX_SIZE; size++) {
            if (sizes.containsKey(size)) return true;
        }
        return false;
    }

    private static boolean canMergeTo(String family, int target) {
        return !WireRecipePatterns.mergePartitionsForTarget(target, familySizes(family).keySet())
                .isEmpty();
    }

    private static boolean canMergeUsing(String family, int base) {
        return !WireRecipePatterns.mergeSamplesUsingByTarget(base, familySizes(family).keySet())
                .isEmpty();
    }

    private static boolean canSplitFrom(String family, int size) {
        return size > WireRecipePatterns.MIN_SIZE && familySizes(family).containsKey(WireRecipePatterns.MIN_SIZE);
    }

    private abstract static class BaseLookup<R> implements ISimpleRecipeManagerPlugin<R> {
        protected abstract R resolve(ResourceLocation id, Class<? extends CraftingRecipe> type);

        @Override
        public boolean isHandledInput(ITypedIngredient<?> input) {
            WireSpec spec = specOf(input);
            return spec != null && (canMergeUsing(spec.id(), spec.size()) || canSplitFrom(spec.id(), spec.size()));
        }

        @Override
        public boolean isHandledOutput(ITypedIngredient<?> output) {
            WireSpec spec = specOf(output);
            if (spec == null) return false;
            return spec.size() == WireRecipePatterns.MIN_SIZE
                    ? canSplitToOne(spec.id())
                    : canMergeTo(spec.id(), spec.size());
        }

        @Override
        public List<R> getRecipesForInput(ITypedIngredient<?> input) {
            WireSpec spec = specOf(input);
            if (spec == null) return List.of();
            var result = new ArrayList<R>(2);
            if (canMergeUsing(spec.id(), spec.size())) {
                R merge = resolve(MERGE_ID, WireMergeCraftingRecipe.class);
                if (merge != null) result.add(merge);
            }
            if (canSplitFrom(spec.id(), spec.size())) {
                R split = resolve(SPLIT_ID, WireSplitCraftingRecipe.class);
                if (split != null) result.add(split);
            }
            return result;
        }

        @Override
        public List<R> getRecipesForOutput(ITypedIngredient<?> output) {
            WireSpec spec = specOf(output);
            if (spec == null) return List.of();
            if (spec.size() == WireRecipePatterns.MIN_SIZE) {
                if (!canSplitToOne(spec.id())) return List.of();
                R split = resolve(SPLIT_ID, WireSplitCraftingRecipe.class);
                return split == null ? List.of() : List.of(split);
            }
            if (!canMergeTo(spec.id(), spec.size())) return List.of();
            R merge = resolve(MERGE_ID, WireMergeCraftingRecipe.class);
            return merge == null ? List.of() : List.of(merge);
        }

        @Override
        public List<R> getAllRecipes() {
            return List.of();
        }

        private static WireSpec specOf(ITypedIngredient<?> ingredient) {
            return ingredient
                    .getIngredient(VanillaTypes.ITEM_STACK)
                    .map(WireSizeRules::bareWireSpec)
                    .orElse(null);
        }
    }

    private static final class Lookup
//? if >=1.21.1 {
            /*extends BaseLookup<RecipeHolder<CraftingRecipe>> {
        @SuppressWarnings("unchecked")
        @Override
        protected RecipeHolder<CraftingRecipe> resolve(ResourceLocation id, Class<? extends CraftingRecipe> type) {
            var level = Minecraft.getInstance().level;
            if (level == null) return null;
            var holder = level.getRecipeManager().byKey(id).orElse(null);
            if (holder == null || !type.isInstance(holder.value())) return null;
            return (RecipeHolder<CraftingRecipe>) holder;
        }
*///?} else {
            extends BaseLookup<CraftingRecipe> {
        @Override
        protected CraftingRecipe resolve(ResourceLocation id, Class<? extends CraftingRecipe> type) {
            var level = Minecraft.getInstance().level;
            if (level == null) return null;
            var recipe = level.getRecipeManager().byKey(id).orElse(null);
            return type.isInstance(recipe) ? (CraftingRecipe) recipe : null;
        }
//?}
    }
}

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
 * JEI dynamic lookup and display-override layout for {@link WireMergeCraftingRecipe} and
 * {@link WireSplitCraftingRecipe} in the vanilla crafting category.
 *
 * <p>Uses {@code onDisplayedIngredientsUpdate} + {@code createDisplayOverrides()} so each dynamic
 * slot renders a single stack (or stays blank) per cycle without showing candidate badges on empty
 * cells or duplicate stacks in slot hover tooltips.</p>
 */
final class WireSizeJeiPlugin {
    private static final ResourceLocation MERGE_ID = Mc.gregtechId("wires/merge");
    private static final ResourceLocation SPLIT_ID = Mc.gregtechId("wires/split");

    private WireSizeJeiPlugin() {}

    static void registerPlugin(IAdvancedRegistration registration) {
        registration.addTypedRecipeManagerPlugin(RecipeTypes.CRAFTING, new Lookup());
    }

    static void layoutMerge(IRecipeLayoutBuilder builder, ICraftingGridHelper grid, IFocusGroup focuses) {
        builder.setShapeless();
        grid.createAndSetInputs(builder, Collections.nCopies(WireRecipePatterns.MAX_GRID_SLOTS, List.of()), 3, 3);

        var outputSpec = focusedBareWire(focuses, RecipeIngredientRole.OUTPUT);
        if (outputSpec != null && outputSpec.size() > WireRecipePatterns.MIN_SIZE) {
            Item resultItem = WireSizeRules.wireItem(outputSpec.id(), outputSpec.size());
            grid.createAndSetOutputs(builder, resultItem == null ? List.of() : List.of(new ItemStack(resultItem)));
            return;
        }
        var inputSpec = focusedBareWire(focuses, RecipeIngredientRole.INPUT);
        if (inputSpec != null && inputSpec.size() < WireRecipePatterns.MAX_SIZE) {
            Item baseItem = WireSizeRules.wireItem(inputSpec.id(), inputSpec.size());
            if (baseItem != null) {
                builder.addInvisibleIngredients(RecipeIngredientRole.INPUT).addItemStack(new ItemStack(baseItem));
            }
            grid.createAndSetOutputs(builder, List.of());
            return;
        }
        String fallback = firstCompleteFamily();
        Item targetItem = fallback == null ? null : WireSizeRules.wireItem(fallback, 2);
        grid.createAndSetOutputs(builder, targetItem == null ? List.of() : List.of(new ItemStack(targetItem)));
    }

    static void updateMerge(List<IRecipeSlotDrawable> recipeSlots, IFocusGroup focuses) {
        var inputSlots = slotsWithRole(recipeSlots, RecipeIngredientRole.INPUT);
        var outputSlot = firstSlotWithRole(recipeSlots, RecipeIngredientRole.OUTPUT);
        if (inputSlots.size() < WireRecipePatterns.MAX_GRID_SLOTS || outputSlot == null) return;

        var outputSpec = focusedBareWire(focuses, RecipeIngredientRole.OUTPUT);
        if (outputSpec != null && outputSpec.size() > WireRecipePatterns.MIN_SIZE) {
            var sizes = familySizes(outputSpec.id());
            int[] parts = WireRecipePatterns.sampleMergeForTarget(
                    outputSpec.size(), sizes.keySet(), ThreadLocalRandom.current());
            if (parts != null) applyMergeInputs(inputSlots, outputSpec.id(), parts);
            return;
        }
        var inputSpec = focusedBareWire(focuses, RecipeIngredientRole.INPUT);
        if (inputSpec != null && inputSpec.size() < WireRecipePatterns.MAX_SIZE) {
            var sizes = familySizes(inputSpec.id());
            var sample = WireRecipePatterns.sampleMergeUsing(
                    inputSpec.size(), sizes.keySet(), ThreadLocalRandom.current());
            if (sample == null) return;
            Item outItem = WireSizeRules.wireItem(inputSpec.id(), sample.outputSize());
            if (outItem != null && applyMergeInputs(inputSlots, inputSpec.id(), sample.inputs())) {
                outputSlot.clearDisplayOverrides();
                outputSlot.createDisplayOverrides().addItemStack(new ItemStack(outItem));
            }
            return;
        }
        String fallback = firstCompleteFamily();
        if (fallback != null) {
            int[] parts = WireRecipePatterns.sampleMergeForTarget(
                    2, familySizes(fallback).keySet(), ThreadLocalRandom.current());
            if (parts != null) applyMergeInputs(inputSlots, fallback, parts);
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
        for (var sample : WireRecipePatterns.splitSamples()) {
            Item big = WireSizeRules.wireItem(family, sample.inputSize());
            if (big == null) continue;
            inputs.add(new ItemStack(big));
            if (initialCount == 0) initialCount = sample.outputCount();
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

    private static final class Lookup
//? if >=1.21.1 {
            /*implements ISimpleRecipeManagerPlugin<RecipeHolder<CraftingRecipe>> {
        @SuppressWarnings("unchecked")
        private static RecipeHolder<CraftingRecipe> resolve(ResourceLocation id, Class<? extends CraftingRecipe> type) {
            var level = Minecraft.getInstance().level;
            if (level == null) return null;
            var holder = level.getRecipeManager().byKey(id).orElse(null);
            if (holder == null || !type.isInstance(holder.value())) return null;
            return (RecipeHolder<CraftingRecipe>) holder;
        }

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
        public List<RecipeHolder<CraftingRecipe>> getRecipesForInput(ITypedIngredient<?> input) {
            WireSpec spec = specOf(input);
            if (spec == null) return List.of();
            var result = new ArrayList<RecipeHolder<CraftingRecipe>>(2);
            if (canMergeUsing(spec.id(), spec.size())) {
                var merge = resolve(MERGE_ID, WireMergeCraftingRecipe.class);
                if (merge != null) result.add(merge);
            }
            if (canSplitFrom(spec.id(), spec.size())) {
                var split = resolve(SPLIT_ID, WireSplitCraftingRecipe.class);
                if (split != null) result.add(split);
            }
            return result;
        }

        @Override
        public List<RecipeHolder<CraftingRecipe>> getRecipesForOutput(ITypedIngredient<?> output) {
            WireSpec spec = specOf(output);
            if (spec == null) return List.of();
            if (spec.size() == WireRecipePatterns.MIN_SIZE) {
                if (!canSplitToOne(spec.id())) return List.of();
                var split = resolve(SPLIT_ID, WireSplitCraftingRecipe.class);
                return split == null ? List.of() : List.of(split);
            }
            if (!canMergeTo(spec.id(), spec.size())) return List.of();
            var merge = resolve(MERGE_ID, WireMergeCraftingRecipe.class);
            return merge == null ? List.of() : List.of(merge);
        }

        @Override
        public List<RecipeHolder<CraftingRecipe>> getAllRecipes() {
            return List.of();
        }
*///?} else {
            implements ISimpleRecipeManagerPlugin<CraftingRecipe> {
        private static CraftingRecipe resolve(ResourceLocation id, Class<? extends CraftingRecipe> type) {
            var level = Minecraft.getInstance().level;
            if (level == null) return null;
            var recipe = level.getRecipeManager().byKey(id).orElse(null);
            return type.isInstance(recipe) ? (CraftingRecipe) recipe : null;
        }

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
        public List<CraftingRecipe> getRecipesForInput(ITypedIngredient<?> input) {
            WireSpec spec = specOf(input);
            if (spec == null) return List.of();
            var result = new ArrayList<CraftingRecipe>(2);
            if (canMergeUsing(spec.id(), spec.size())) {
                var merge = resolve(MERGE_ID, WireMergeCraftingRecipe.class);
                if (merge != null) result.add(merge);
            }
            if (canSplitFrom(spec.id(), spec.size())) {
                var split = resolve(SPLIT_ID, WireSplitCraftingRecipe.class);
                if (split != null) result.add(split);
            }
            return result;
        }

        @Override
        public List<CraftingRecipe> getRecipesForOutput(ITypedIngredient<?> output) {
            WireSpec spec = specOf(output);
            if (spec == null) return List.of();
            if (spec.size() == WireRecipePatterns.MIN_SIZE) {
                if (!canSplitToOne(spec.id())) return List.of();
                var split = resolve(SPLIT_ID, WireSplitCraftingRecipe.class);
                return split == null ? List.of() : List.of(split);
            }
            if (!canMergeTo(spec.id(), spec.size())) return List.of();
            var merge = resolve(MERGE_ID, WireMergeCraftingRecipe.class);
            return merge == null ? List.of() : List.of(merge);
        }

        @Override
        public List<CraftingRecipe> getAllRecipes() {
            return List.of();
        }
//?}

        private static WireSpec specOf(ITypedIngredient<?> ingredient) {
            return ingredient
                    .getIngredient(VanillaTypes.ITEM_STACK)
                    .map(WireSizeRules::bareWireSpec)
                    .orElse(null);
        }
    }
}

package gregtech.compat.emi;

import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiCraftingRecipe;
import dev.emi.emi.api.recipe.EmiPatternCraftingRecipe;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.handler.StandardRecipeHandler;
import dev.emi.emi.api.render.EmiTexture;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.GeneratedSlotWidget;
import dev.emi.emi.api.widget.SlotWidget;
import dev.emi.emi.api.widget.WidgetHolder;
import gregtech.content.recipe.WireMergeCraftingRecipe;
import gregtech.content.recipe.WireRecipePatterns;
import gregtech.content.recipe.WireSizeRules;
import gregtech.content.recipe.WireSplitCraftingRecipe;
import gregtech.platform.Mc;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Function;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeManager;

/**
 * Dynamic EMI crafting displays for bare electric wire merging and splitting.
 *
 * <p>1x R cycles sequential splits {@code 2x..16x -> 2..16 x 1x}; >1x R uses a deterministic
 * {@link EmiCraftingRecipe} when only one merge partition exists (e.g. {@code 2x = 1x + 1x},
 * enabling crafting transfer and recipe tree under 2x R and 1x U) or rolls random merge partitions
 * otherwise; <16x U rolls random merges containing that wire; >1x U shows the deterministic split
 * to 1x with crafting transfer enabled via {@link SplitTransferHandler} without polluting 1x R or
 * the recipe tree.</p>
 */
final class WireSizeEmiRecipes {
    private static final ResourceLocation MERGE_ID = WireSizeRules.MERGE_RECIPE_ID;
    private static final ResourceLocation SPLIT_ID = WireSizeRules.SPLIT_RECIPE_ID;

    private WireSizeEmiRecipes() {}

    static void register(EmiRegistry registry) {
        RecipeManager manager = registry.getRecipeManager();
        boolean hasMerge = isActiveRecipe(manager, MERGE_ID, WireMergeCraftingRecipe.class);
        boolean hasSplit = isActiveRecipe(manager, SPLIT_ID, WireSplitCraftingRecipe.class);
        if (!hasMerge && !hasSplit) return;

        if (hasSplit) {
            registry.addRecipeHandler(MenuType.CRAFTING, new SplitTransferHandler<>(CraftingMenu.class, 9, 10));
            registry.addRecipeHandler(null, new SplitTransferHandler<>(InventoryMenu.class, 4, 9));
        }

        for (var entry : WireSizeRules.bareWireFamilies().entrySet()) {
            String family = entry.getKey();
            Map<Integer, Item> sizes = entry.getValue();
            Item oneX = sizes.get(WireRecipePatterns.MIN_SIZE);

            var largerSizes = new ArrayList<Integer>();
            for (int size = WireRecipePatterns.MIN_SIZE + 1; size <= WireRecipePatterns.MAX_SIZE; size++) {
                if (sizes.containsKey(size)) largerSizes.add(size);
            }
            if (largerSizes.isEmpty()) continue;

            if (hasSplit && oneX != null) {
                // 1x R: sequential rolling split 2x..16x -> 2..16 x 1x
                registry.addRecipe(new SplitToOneRecipe(
                        oneX, sizes, List.copyOf(largerSizes), Mc.gregtechId("/wire_split_r/" + family)));
            }

            for (int target : largerSizes) {
                if (hasMerge) {
                    var validPartitions = WireRecipePatterns.mergePartitionsForTarget(target, sizes.keySet());
                    if (validPartitions.size() == 1) {
                        // Single valid partition (e.g. 2x = 1x + 1x): deterministic recipe keeps + transfer.
                        var inputs = new ArrayList<EmiIngredient>(validPartitions.get(0).length);
                        for (int part : validPartitions.get(0)) {
                            inputs.add(EmiStack.of(sizes.get(part)));
                        }
                        registry.addRecipe(new EmiCraftingRecipe(
                                List.copyOf(inputs),
                                EmiStack.of(sizes.get(target)),
                                Mc.gregtechId("/wire_merge_r/" + family + "/" + target),
                                true));
                    } else if (!validPartitions.isEmpty()) {
                        // >1x R: random merge combinations summing to target
                        registry.addRecipe(new MergeToTargetRecipe(
                                sizes,
                                target,
                                validPartitions,
                                Mc.gregtechId("/wire_merge_r/" + family + "/" + target)));
                    }
                }
                if (hasSplit && oneX != null) {
                    // >1x U: deterministic split target -> target x 1x
                    registry.addRecipe(new SplitFromSizeRecipe(
                            sizes.get(target),
                            oneX,
                            target,
                            Mc.gregtechId("/wire_split_u/" + family + "/" + target)));
                }
            }

            if (hasMerge) {
                for (int base = WireRecipePatterns.MIN_SIZE; base < WireRecipePatterns.MAX_SIZE; base++) {
                    if (!sizes.containsKey(base)) continue;
                    var validTargets = WireRecipePatterns.mergeSamplesUsingByTarget(base, sizes.keySet());
                    if (validTargets.isEmpty()) continue;
                    // <16x U: random merge combinations containing base
                    registry.addRecipe(new MergeFromBaseRecipe(
                            sizes, base, validTargets, Mc.gregtechId("/wire_merge_u/" + family + "/" + base)));
                }
            }
        }
    }

    private static boolean isActiveRecipe(
            RecipeManager manager, ResourceLocation id, Class<? extends CraftingRecipe> type) {
        if (manager == null) return false;
//? if >=1.21.1 {
        /*return manager.byKey(id).map(holder -> type.isInstance(holder.value())).orElse(false);
*///?} else {
        return manager.byKey(id).map(type::isInstance).orElse(false);
//?}
    }

    private static final class SplitToOneRecipe extends EmiPatternCraftingRecipe {
        private final Item oneX;
        private final Map<Integer, Item> sizes;
        private final List<Integer> largerSizes;
        private int lastToken;
        private int stepIndex = -1;

        SplitToOneRecipe(Item oneX, Map<Integer, Item> sizes, List<Integer> largerSizes, ResourceLocation id) {
            super(List.of(), EmiStack.of(oneX), id, true);
            this.oneX = oneX;
            this.sizes = sizes;
            this.largerSizes = largerSizes;
        }

        /**
         * Advances strictly sequentially per unique EMI second token so input and output slots
         * sharing the same {@code unique} seed always resolve the exact same wire size.
         */
        private int sizeFor(Random random) {
            int token = random.nextInt();
            if (stepIndex < 0 || token != lastToken) {
                lastToken = token;
                stepIndex = (stepIndex + 1) % largerSizes.size();
            }
            return largerSizes.get(stepIndex);
        }

        @Override
        public SlotWidget getInputWidget(int slot, int x, int y) {
            if (slot != 0) return new SlotWidget(EmiStack.EMPTY, x, y);
            return new GeneratedSlotWidget(
                    random -> EmiStack.of(sizes.get(sizeFor(random))), unique, x, y);
        }

        @Override
        public SlotWidget getOutputWidget(int x, int y) {
            return new GeneratedSlotWidget(random -> EmiStack.of(oneX, sizeFor(random)), unique, x, y);
        }

        @Override
        public boolean canFit(int width, int height) {
            return width * height >= 1;
        }
    }

    private abstract static class DynamicMergeRecipe extends EmiPatternCraftingRecipe {
        protected final Map<Integer, Item> sizes;

        DynamicMergeRecipe(
                List<EmiIngredient> inputs, EmiStack output, Map<Integer, Item> sizes, ResourceLocation id) {
            super(inputs, output, id, true);
            this.sizes = sizes;
        }

        protected final SlotWidget mergeInputWidget(int slot, int x, int y, Function<Random, int[]> partsSupplier) {
            return new GeneratedSlotWidget(
                    random -> {
                        int[] parts = partsSupplier.apply(random);
                        return slot >= parts.length ? EmiStack.EMPTY : EmiStack.of(sizes.get(parts[slot]));
                    },
                    unique,
                    x,
                    y);
        }

        @Override
        public boolean canFit(int width, int height) {
            return width * height >= 2;
        }
    }

    private static final class MergeToTargetRecipe extends DynamicMergeRecipe {
        private final int target;
        private final List<int[]> partitions;

        MergeToTargetRecipe(Map<Integer, Item> sizes, int target, List<int[]> partitions, ResourceLocation id) {
            super(List.of(), EmiStack.of(sizes.get(target)), sizes, id);
            this.target = target;
            this.partitions = partitions;
        }

        @Override
        public SlotWidget getInputWidget(int slot, int x, int y) {
            return mergeInputWidget(slot, x, y, random -> partitions.get(random.nextInt(partitions.size())));
        }

        @Override
        public SlotWidget getOutputWidget(int x, int y) {
            return new SlotWidget(EmiStack.of(sizes.get(target)), x, y);
        }
    }

    private static final class MergeFromBaseRecipe extends DynamicMergeRecipe {
        private final int base;
        private final List<List<WireRecipePatterns.MergeSample>> samplesByTarget;

        MergeFromBaseRecipe(
                Map<Integer, Item> sizes,
                int base,
                List<List<WireRecipePatterns.MergeSample>> samplesByTarget,
                ResourceLocation id) {
            super(List.of(EmiStack.of(sizes.get(base))), EmiStack.EMPTY, sizes, id);
            this.base = base;
            this.samplesByTarget = samplesByTarget;
        }

        private WireRecipePatterns.MergeSample pick(Random random) {
            var bucket = samplesByTarget.get(random.nextInt(samplesByTarget.size()));
            return bucket.get(random.nextInt(bucket.size()));
        }

        @Override
        public List<EmiStack> getOutputs() {
            return List.of();
        }

        @Override
        public SlotWidget getInputWidget(int slot, int x, int y) {
            if (slot == 0) return new SlotWidget(EmiStack.of(sizes.get(base)), x, y);
            return mergeInputWidget(slot, x, y, random -> pick(random).inputs());
        }

        @Override
        public SlotWidget getOutputWidget(int x, int y) {
            return new GeneratedSlotWidget(
                    random -> EmiStack.of(sizes.get(pick(random).outputSize())), unique, x, y);
        }

        @Override
        public void addWidgets(WidgetHolder widgets) {
            widgets.addTexture(EmiTexture.EMPTY_ARROW, 60, 18);
            widgets.addTexture(EmiTexture.SHAPELESS, 97, 0);
            for (int i = 0; i < 9; i++) {
                widgets.add(getInputWidget(i, (i % 3) * 18, (i / 3) * 18));
            }
            // Omit recipeContext(this): getOutputs() is intentionally empty, so attaching recipeContext
            // would let EMI's view-stack-tree keybind invoke BoM.setGoal(this) and crash MaterialTree.
            widgets.add(getOutputWidget(92, 14).large(true));
        }
    }

    /** Identifies U-only wire split recipes that allow crafting transfer without recipe-tree support. */
    static boolean isSplitTransferRecipe(EmiRecipe recipe) {
        return recipe instanceof SplitFromSizeRecipe;
    }

    private static final class SplitFromSizeRecipe extends EmiCraftingRecipe {
        private final EmiStack inputStack;
        private final EmiStack displayOutput;

        SplitFromSizeRecipe(Item wire, Item oneX, int size, ResourceLocation id) {
            super(List.of(EmiStack.of(wire)), EmiStack.of(oneX, size), id, true);
            this.inputStack = EmiStack.of(wire);
            this.displayOutput = EmiStack.of(oneX, size);
        }

        @Override
        public List<EmiStack> getOutputs() {
            return List.of();
        }

        @Override
        public boolean supportsRecipeTree() {
            return false;
        }

        @Override
        public boolean canFit(int width, int height) {
            return width * height >= 1;
        }

        @Override
        public void addWidgets(WidgetHolder widgets) {
            widgets.addTexture(EmiTexture.EMPTY_ARROW, 60, 18);
            widgets.addTexture(EmiTexture.SHAPELESS, 97, 0);
            for (int i = 0; i < 9; i++) {
                widgets.addSlot(i == 0 ? inputStack : EmiStack.EMPTY, (i % 3) * 18, (i / 3) * 18);
            }
            // Omit recipeContext(this) so EMI's view-stack-tree keybind cannot invoke BoM.setGoal(this)
            // while getOutputs() is empty.
            widgets.addSlot(displayOutput, 92, 14).large(true);
        }
    }

    /**
     * Enables EMI crafting transfer ({@code +}) for {@link SplitFromSizeRecipe} without enabling
     * {@link EmiRecipe#supportsRecipeTree()}, which would otherwise expose a recipe-tree button on
     * an empty-output U-only recipe.
     */
    private static final class SplitTransferHandler<T extends AbstractContainerMenu> implements StandardRecipeHandler<T> {
        private final Class<T> menuClass;
        private final int craftingSlots;
        private final int inventoryStart;

        SplitTransferHandler(Class<T> menuClass, int craftingSlots, int inventoryStart) {
            this.menuClass = menuClass;
            this.craftingSlots = craftingSlots;
            this.inventoryStart = inventoryStart;
        }

        private boolean accepts(AbstractContainerMenu handler) {
            return menuClass.isInstance(handler) && handler.slots.size() >= inventoryStart + 36;
        }

        @Override
        public List<Slot> getInputSources(T handler) {
            if (!accepts(handler)) return List.of();
            var slots = new ArrayList<Slot>(craftingSlots + 36);
            for (int i = 1; i <= craftingSlots; i++) slots.add(handler.getSlot(i));
            for (int i = inventoryStart; i < inventoryStart + 36; i++) slots.add(handler.getSlot(i));
            return slots;
        }

        @Override
        public List<Slot> getCraftingSlots(T handler) {
            if (!accepts(handler)) return List.of();
            var slots = new ArrayList<Slot>(craftingSlots);
            for (int i = 1; i <= craftingSlots; i++) slots.add(handler.getSlot(i));
            return slots;
        }

        @Override
        public Slot getOutputSlot(T handler) {
            return accepts(handler) ? handler.getSlot(0) : null;
        }

        @Override
        public boolean supportsRecipe(EmiRecipe recipe) {
            return isSplitTransferRecipe(recipe);
        }
    }
}

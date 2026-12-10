package gregtech.compat.emi;

import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiCraftingRecipe;
import dev.emi.emi.api.recipe.EmiPatternCraftingRecipe;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.GeneratedSlotWidget;
import dev.emi.emi.api.widget.SlotWidget;
import gregtech.content.recipe.WireRecipePatterns;
import gregtech.content.recipe.WireSizeRules;
import gregtech.platform.Mc;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

/**
 * Dynamic EMI crafting displays for bare electric wire merging and splitting.
 *
 * <p>Each wire query shows one focused page per role without leaking across R/U lookups:
 * 1x R cycles sequential splits {@code 2x..16x -> 2..16 x 1x}; >1x R rolls random merge
 * partitions; <16x U rolls random merges containing that wire; >1x U shows the deterministic
 * split to 1x.</p>
 */
final class WireSizeEmiRecipes {
    private WireSizeEmiRecipes() {}

    static void register(EmiRegistry registry) {
        for (var entry : WireSizeRules.bareWireFamilies().entrySet()) {
            String family = entry.getKey();
            Map<Integer, Item> sizes = entry.getValue();
            Item oneX = sizes.get(WireRecipePatterns.MIN_SIZE);
            if (oneX == null) continue;

            var largerSizes = new ArrayList<Integer>();
            for (int size = WireRecipePatterns.MIN_SIZE + 1; size <= WireRecipePatterns.MAX_SIZE; size++) {
                if (sizes.containsKey(size)) largerSizes.add(size);
            }
            if (largerSizes.isEmpty()) continue;

            // 1x R: sequential rolling split 2x..16x -> 2..16 x 1x
            registry.addRecipe(new SplitToOneRecipe(
                    oneX, sizes, List.copyOf(largerSizes), Mc.gregtechId("/wire_split_r/" + family)));

            for (int target : largerSizes) {
                var validPartitions = WireRecipePatterns.mergePartitionsForTarget(target, sizes.keySet());
                if (!validPartitions.isEmpty()) {
                    // >1x R: random merge combinations summing to target
                    registry.addRecipe(new MergeToTargetRecipe(
                            sizes, target, validPartitions, Mc.gregtechId("/wire_merge_r/" + family + "/" + target)));
                }
                // >1x U: deterministic split target -> target x 1x
                registry.addRecipe(new SplitFromSizeRecipe(
                        sizes.get(target), oneX, target, Mc.gregtechId("/wire_split_u/" + family + "/" + target)));
            }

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
                    random -> {
                        Item wire = sizes.get(sizeFor(random));
                        return wire == null ? EmiStack.EMPTY : EmiStack.of(wire);
                    },
                    unique,
                    x,
                    y);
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

    private static final class MergeToTargetRecipe extends EmiPatternCraftingRecipe {
        private final Map<Integer, Item> sizes;
        private final int target;
        private final List<int[]> partitions;

        MergeToTargetRecipe(Map<Integer, Item> sizes, int target, List<int[]> partitions, ResourceLocation id) {
            super(List.of(), EmiStack.of(sizes.get(target)), id, true);
            this.sizes = sizes;
            this.target = target;
            this.partitions = partitions;
        }

        @Override
        public SlotWidget getInputWidget(int slot, int x, int y) {
            return new GeneratedSlotWidget(
                    random -> {
                        int[] parts = partitions.get(random.nextInt(partitions.size()));
                        if (slot >= parts.length) return EmiStack.EMPTY;
                        Item wire = sizes.get(parts[slot]);
                        return wire == null ? EmiStack.EMPTY : EmiStack.of(wire);
                    },
                    unique,
                    x,
                    y);
        }

        @Override
        public SlotWidget getOutputWidget(int x, int y) {
            return new SlotWidget(EmiStack.of(sizes.get(target)), x, y);
        }

        @Override
        public boolean canFit(int width, int height) {
            return width * height >= 2;
        }
    }

    private static final class MergeFromBaseRecipe extends EmiPatternCraftingRecipe {
        private final Map<Integer, Item> sizes;
        private final int base;
        private final List<List<WireRecipePatterns.MergeSample>> samplesByTarget;

        MergeFromBaseRecipe(
                Map<Integer, Item> sizes,
                int base,
                List<List<WireRecipePatterns.MergeSample>> samplesByTarget,
                ResourceLocation id) {
            super(List.of(EmiStack.of(sizes.get(base))), EmiStack.EMPTY, id, true);
            this.sizes = sizes;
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
            return new GeneratedSlotWidget(
                    random -> {
                        var sample = pick(random);
                        if (slot >= sample.inputs().length) return EmiStack.EMPTY;
                        Item wire = sizes.get(sample.inputs()[slot]);
                        return wire == null ? EmiStack.EMPTY : EmiStack.of(wire);
                    },
                    unique,
                    x,
                    y);
        }

        @Override
        public SlotWidget getOutputWidget(int x, int y) {
            return new GeneratedSlotWidget(
                    random -> {
                        var sample = pick(random);
                        Item wire = sizes.get(sample.outputSize());
                        return wire == null ? EmiStack.EMPTY : EmiStack.of(wire);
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

    private static final class SplitFromSizeRecipe extends EmiCraftingRecipe {
        SplitFromSizeRecipe(Item wire, Item oneX, int size, ResourceLocation id) {
            super(List.of(EmiStack.of(wire)), EmiStack.of(oneX, size), id, true);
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
    }
}

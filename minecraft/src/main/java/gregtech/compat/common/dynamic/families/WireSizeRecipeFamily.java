package gregtech.compat.common.dynamic.families;

import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.compat.common.dynamic.CraftingDisplaySpec;
import gregtech.compat.common.dynamic.CycleSpec;
import gregtech.compat.common.dynamic.DynamicRecipeFamily;
import gregtech.compat.common.dynamic.FocusQuery;
import gregtech.compat.common.dynamic.GridShape;
import gregtech.compat.common.dynamic.SlotSpec;
import gregtech.compat.common.dynamic.TransferPolicy;
import gregtech.content.recipe.WireMergeCraftingRecipe;
import gregtech.content.recipe.WireRecipePatterns;
import gregtech.content.recipe.WireSizeRules;
import gregtech.content.recipe.WireSplitCraftingRecipe;
import gregtech.engine.energy.WireSpec;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeManager;
import org.jetbrains.annotations.Nullable;

/**
 * Unified dynamic crafting family for bare electric wire merging and splitting across EMI and JEI.
 *
 * <p>Deterministic cases (single-partition merges such as {@code 2x = 1x + 1x}, single-source
 * {@code 1x} splits, {@code >1x -> N * 1x} splits on {@code U}, and single-sample merges such as
 * {@code 15x + 1x -> 16x} on {@code U}) emit {@link TransferPolicy#FULL_CRAFTING_AND_PATTERN} specs
 * so crafting transfer and AE2 pattern encoding work on both viewers. Multi-partition merges and
 * multi-size {@code 1x} splits emit {@link TransferPolicy#DISPLAY_ONLY} lockstep-cycled specs. EMI
 * preloads at most two compact fallback summaries instead of thousands of per-wire static rows.</p>
 */
public final class WireSizeRecipeFamily implements DynamicRecipeFamily {
    public static final String FAMILY_ID = "wire_size";

    private static final String PREFERRED_SUMMARY_FAMILY = "copper";
    private static final int[][] SUMMARY_MERGE_SAMPLES = {
        {1, 1},
        {1, 1, 1},
        {2, 2},
        {1, 1, 2},
        {4, 4},
        {2, 2, 4},
        {8, 8},
        {4, 4, 4, 4}
    };

    @Override
    public String familyId() {
        return FAMILY_ID;
    }

    @Override
    public boolean hidesNativeRecipe(ResourceLocation id, @Nullable RecipeManager manager) {
        if (WireSizeRules.MERGE_RECIPE_ID.equals(id)) {
            return hasMerge(manager);
        }
        if (WireSizeRules.SPLIT_RECIPE_ID.equals(id)) {
            return hasSplit(manager);
        }
        return false;
    }

    @Override
    public List<CraftingDisplaySpec> staticEmiSpecs(@Nullable RecipeManager manager) {
        boolean merge = hasMerge(manager);
        boolean split = hasSplit(manager);
        if (!merge && !split) {
            return List.of();
        }
        Map<String, Map<Integer, Item>> families = WireSizeRules.bareWireFamilies();
        if (families.isEmpty()) {
            return List.of();
        }
        var specs = new ArrayList<CraftingDisplaySpec>(2);
        if (split) {
            CraftingDisplaySpec splitSummary = buildSplitSummary(families);
            if (splitSummary != null) {
                specs.add(splitSummary);
            }
        }
        if (merge) {
            CraftingDisplaySpec mergeSummary = buildMergeSummary(families);
            if (mergeSummary != null) {
                specs.add(mergeSummary);
            }
        }
        return specs.isEmpty() ? List.of() : List.copyOf(specs);
    }

    @Override
    public LookupResult lookup(FocusQuery query, @Nullable RecipeManager manager) {
        ItemStack focus = ToolFamilySupport.singleItemFocus(query);
        if (focus == null) {
            return LookupResult.EMPTY;
        }
        WireSpec wire = WireSizeRules.bareWireSpec(focus);
        if (wire == null) {
            return LookupResult.EMPTY;
        }
        Map<Integer, Item> sizes = WireSizeRules.bareWireFamilies().get(wire.id());
        if (sizes == null || sizes.isEmpty()) {
            return LookupResult.EMPTY;
        }

        boolean merge = hasMerge(manager);
        boolean split = hasSplit(manager);
        if (!merge && !split) {
            return LookupResult.EMPTY;
        }

        var specs = new ArrayList<CraftingDisplaySpec>(2);
        if (query.isOutput()) {
            if (wire.size() == WireRecipePatterns.MIN_SIZE) {
                if (split) {
                    CraftingDisplaySpec spec = splitToOneSpec(wire.id(), sizes);
                    if (spec != null) specs.add(spec);
                }
            } else if (merge) {
                CraftingDisplaySpec spec = mergeToTargetSpec(wire.id(), sizes, wire.size());
                if (spec != null) specs.add(spec);
            }
        } else {
            if (split && wire.size() > WireRecipePatterns.MIN_SIZE) {
                CraftingDisplaySpec spec = splitFromSizeSpec(wire.id(), sizes, wire.size());
                if (spec != null) specs.add(spec);
            }
            if (merge && wire.size() < WireRecipePatterns.MAX_SIZE) {
                CraftingDisplaySpec spec = mergeFromBaseSpec(wire.id(), sizes, wire.size());
                if (spec != null) specs.add(spec);
            }
        }
        return LookupResult.exact(specs);
    }

    static boolean hasMerge(@Nullable RecipeManager manager) {
        return manager != null
                && RecipeLookupCompat.byKey(manager, WireSizeRules.MERGE_RECIPE_ID) instanceof WireMergeCraftingRecipe;
    }

    static boolean hasSplit(@Nullable RecipeManager manager) {
        return manager != null
                && RecipeLookupCompat.byKey(manager, WireSizeRules.SPLIT_RECIPE_ID) instanceof WireSplitCraftingRecipe;
    }

    private static @Nullable CraftingDisplaySpec splitToOneSpec(String family, Map<Integer, Item> sizes) {
        Item oneX = sizes.get(WireRecipePatterns.MIN_SIZE);
        if (oneX == null) {
            return null;
        }
        List<Integer> largerSizes = largerSizes(sizes);
        if (largerSizes.isEmpty()) {
            return null;
        }
        ResourceLocation id = ToolFamilySupport.syntheticId("wire_split_r/" + family);
        if (largerSizes.size() == 1) {
            int onlySize = largerSizes.get(0);
            Item big = sizes.get(onlySize);
            if (big == null) return null;
            return new CraftingDisplaySpec(
                    id,
                    FAMILY_ID,
                    GridShape.shapeless(1),
                    List.of(SlotSpec.Exact.of(new ItemStack(big))),
                    new ItemStack(oneX, onlySize),
                    List.of(),
                    TransferPolicy.FULL_CRAFTING_AND_PATTERN,
                    false,
                    true,
                    null,
                    null);
        }

        var frames = new ArrayList<CycleSpec.CorrelatedFrames.Frame>(largerSizes.size());
        var largerStacks = new ArrayList<ItemStack>(largerSizes.size());
        for (int size : largerSizes) {
            Item big = sizes.get(size);
            if (big == null) continue;
            ItemStack in = new ItemStack(big);
            largerStacks.add(in);
            frames.add(new CycleSpec.CorrelatedFrames.Frame(List.of(in), new ItemStack(oneX, size)));
        }
        if (frames.isEmpty()) {
            return null;
        }
        return new CraftingDisplaySpec(
                id,
                FAMILY_ID,
                GridShape.shapeless(1),
                List.of(new SlotSpec.Cycled(0, largerStacks, false)),
                frames.get(0).output(),
                List.of(new ItemStack(oneX)),
                TransferPolicy.DISPLAY_ONLY,
                false,
                true,
                new CycleSpec.CorrelatedFrames(frames),
                null);
    }

    private static @Nullable CraftingDisplaySpec splitFromSizeSpec(String family, Map<Integer, Item> sizes, int size) {
        Item wire = sizes.get(size);
        Item oneX = sizes.get(WireRecipePatterns.MIN_SIZE);
        if (wire == null || oneX == null || size <= WireRecipePatterns.MIN_SIZE) {
            return null;
        }
        return new CraftingDisplaySpec(
                ToolFamilySupport.syntheticId("wire_split_u/" + family + "/" + size),
                FAMILY_ID,
                GridShape.shapeless(1),
                List.of(SlotSpec.Exact.of(new ItemStack(wire))),
                new ItemStack(oneX, size),
                List.of(),
                TransferPolicy.FULL_CRAFTING_AND_PATTERN,
                false,
                false,
                null,
                null);
    }

    private static @Nullable CraftingDisplaySpec mergeToTargetSpec(
            String family, Map<Integer, Item> sizes, int target) {
        Item targetItem = sizes.get(target);
        if (targetItem == null) {
            return null;
        }
        List<int[]> partitions = WireRecipePatterns.mergePartitionsForTarget(target, sizes.keySet());
        if (partitions.isEmpty()) {
            return null;
        }
        ResourceLocation id = ToolFamilySupport.syntheticId("wire_merge_r/" + family + "/" + target);
        ItemStack output = new ItemStack(targetItem);
        if (partitions.size() == 1) {
            int[] parts = partitions.get(0);
            var inputs = new ArrayList<SlotSpec>(parts.length);
            for (int part : parts) {
                Item wire = sizes.get(part);
                if (wire == null) return null;
                inputs.add(SlotSpec.Exact.of(new ItemStack(wire)));
            }
            return new CraftingDisplaySpec(
                    id,
                    FAMILY_ID,
                    GridShape.shapeless(inputs.size()),
                    inputs,
                    output,
                    List.of(),
                    TransferPolicy.FULL_CRAFTING_AND_PATTERN,
                    false,
                    true,
                    null,
                    null);
        }

        int slotCount = 0;
        for (int[] parts : partitions) {
            if (parts.length > slotCount) slotCount = parts.length;
        }
        var frames = new ArrayList<CycleSpec.CorrelatedFrames.Frame>(partitions.size());
        for (int[] parts : partitions) {
            var frameInputs = new ArrayList<ItemStack>(slotCount);
            boolean valid = true;
            for (int slot = 0; slot < slotCount; slot++) {
                if (slot < parts.length) {
                    Item wire = sizes.get(parts[slot]);
                    if (wire == null) {
                        valid = false;
                        break;
                    }
                    frameInputs.add(new ItemStack(wire));
                } else {
                    frameInputs.add(ItemStack.EMPTY);
                }
            }
            if (valid) {
                frames.add(new CycleSpec.CorrelatedFrames.Frame(frameInputs, output));
            }
        }
        if (frames.isEmpty()) {
            return null;
        }
        var inputs = new ArrayList<SlotSpec>(slotCount);
        for (int slot = 0; slot < slotCount; slot++) {
            inputs.add(new SlotSpec.Cycled(slot, List.of(), false));
        }
        return new CraftingDisplaySpec(
                id,
                FAMILY_ID,
                GridShape.shapeless(slotCount),
                inputs,
                output,
                List.of(output),
                TransferPolicy.DISPLAY_ONLY,
                false,
                true,
                new CycleSpec.CorrelatedFrames(frames),
                null);
    }

    private static @Nullable CraftingDisplaySpec mergeFromBaseSpec(String family, Map<Integer, Item> sizes, int base) {
        Item baseItem = sizes.get(base);
        if (baseItem == null) {
            return null;
        }
        List<List<WireRecipePatterns.MergeSample>> byTarget =
                WireRecipePatterns.mergeSamplesUsingByTarget(base, sizes.keySet());
        if (byTarget.isEmpty()) {
            return null;
        }
        List<WireRecipePatterns.MergeSample> samples = interleaveSamples(byTarget);
        if (samples.isEmpty()) {
            return null;
        }

        ResourceLocation id = ToolFamilySupport.syntheticId("wire_merge_u/" + family + "/" + base);
        if (samples.size() == 1) {
            var sample = samples.get(0);
            Item outItem = sizes.get(sample.outputSize());
            if (outItem == null) return null;
            var inputs = new ArrayList<SlotSpec>(sample.inputs().length);
            for (int part : sample.inputs()) {
                Item wire = sizes.get(part);
                if (wire == null) return null;
                inputs.add(SlotSpec.Exact.of(new ItemStack(wire)));
            }
            return new CraftingDisplaySpec(
                    id,
                    FAMILY_ID,
                    GridShape.shapeless(inputs.size()),
                    inputs,
                    new ItemStack(outItem),
                    List.of(),
                    TransferPolicy.FULL_CRAFTING_AND_PATTERN,
                    false,
                    false,
                    null,
                    null);
        }

        int slotCount = 0;
        for (var sample : samples) {
            if (sample.inputs().length > slotCount) slotCount = sample.inputs().length;
        }
        int cycledColumns = slotCount - 1;
        var frames = new ArrayList<CycleSpec.CorrelatedFrames.Frame>(samples.size());
        for (var sample : samples) {
            Item outItem = sizes.get(sample.outputSize());
            if (outItem == null) continue;
            var extraInputs = new ArrayList<ItemStack>(cycledColumns);
            boolean valid = true;
            for (int slot = 1; slot < slotCount; slot++) {
                if (slot < sample.inputs().length) {
                    Item wire = sizes.get(sample.inputs()[slot]);
                    if (wire == null) {
                        valid = false;
                        break;
                    }
                    extraInputs.add(new ItemStack(wire));
                } else {
                    extraInputs.add(ItemStack.EMPTY);
                }
            }
            if (valid) {
                frames.add(new CycleSpec.CorrelatedFrames.Frame(extraInputs, new ItemStack(outItem)));
            }
        }
        if (frames.isEmpty()) {
            return null;
        }
        var inputs = new ArrayList<SlotSpec>(slotCount);
        inputs.add(SlotSpec.Exact.of(new ItemStack(baseItem)));
        for (int col = 0; col < cycledColumns; col++) {
            inputs.add(new SlotSpec.Cycled(col, List.of(), false));
        }
        return new CraftingDisplaySpec(
                id,
                FAMILY_ID,
                GridShape.shapeless(slotCount),
                inputs,
                frames.get(0).output(),
                List.of(),
                TransferPolicy.DISPLAY_ONLY,
                false,
                false,
                new CycleSpec.CorrelatedFrames(frames),
                null);
    }

    private static @Nullable CraftingDisplaySpec buildSplitSummary(Map<String, Map<Integer, Item>> families) {
        var allLargerInputs = new ArrayList<ItemStack>();
        var allOneXOutputs = new ArrayList<ItemStack>();
        Map<Integer, Item> representative = selectRepresentative(families, true);
        for (Map<Integer, Item> sizes : families.values()) {
            Item oneX = sizes.get(WireRecipePatterns.MIN_SIZE);
            if (oneX == null) continue;
            List<Integer> larger = largerSizes(sizes);
            if (larger.isEmpty()) continue;
            allOneXOutputs.add(new ItemStack(oneX));
            for (int size : larger) {
                Item wire = sizes.get(size);
                if (wire != null) allLargerInputs.add(new ItemStack(wire));
            }
        }
        if (representative == null || allLargerInputs.isEmpty() || allOneXOutputs.isEmpty()) {
            return null;
        }
        Item repOneX = representative.get(WireRecipePatterns.MIN_SIZE);
        if (repOneX == null) {
            return null;
        }
        var frames = new ArrayList<CycleSpec.CorrelatedFrames.Frame>();
        for (int size : largerSizes(representative)) {
            Item wire = representative.get(size);
            if (wire != null) {
                frames.add(new CycleSpec.CorrelatedFrames.Frame(
                        List.of(new ItemStack(wire)), new ItemStack(repOneX, size)));
            }
        }
        if (frames.isEmpty()) {
            return null;
        }
        return new CraftingDisplaySpec(
                ToolFamilySupport.syntheticId("wire_split/summary"),
                FAMILY_ID,
                GridShape.shapeless(1),
                List.of(new SlotSpec.Cycled(0, allLargerInputs, false)),
                frames.get(0).output(),
                allOneXOutputs,
                TransferPolicy.DISPLAY_ONLY,
                false,
                true,
                new CycleSpec.CorrelatedFrames(frames),
                null);
    }

    private static @Nullable CraftingDisplaySpec buildMergeSummary(Map<String, Map<Integer, Item>> families) {
        var allMergeInputs = new ArrayList<ItemStack>();
        var allMergeOutputs = new ArrayList<ItemStack>();
        for (Map<Integer, Item> sizes : families.values()) {
            for (var entry : sizes.entrySet()) {
                int size = entry.getKey();
                Item wire = entry.getValue();
                if (size < WireRecipePatterns.MAX_SIZE && WireRecipePatterns.hasMergeUsing(size, sizes.keySet())) {
                    allMergeInputs.add(new ItemStack(wire));
                }
                if (size > WireRecipePatterns.MIN_SIZE
                        && WireRecipePatterns.hasMergePartitionForTarget(size, sizes.keySet())) {
                    allMergeOutputs.add(new ItemStack(wire));
                }
            }
        }
        Map<Integer, Item> representative = selectRepresentative(families, false);
        if (representative == null || allMergeInputs.isEmpty() || allMergeOutputs.isEmpty()) {
            return null;
        }
        var rawPatterns = new ArrayList<WireRecipePatterns.MergeSample>();
        int maxSlots = 0;
        for (int[] pattern : SUMMARY_MERGE_SAMPLES) {
            int sum = 0;
            boolean valid = true;
            for (int part : pattern) {
                if (!representative.containsKey(part)) {
                    valid = false;
                    break;
                }
                sum += part;
            }
            if (valid && representative.containsKey(sum)) {
                rawPatterns.add(new WireRecipePatterns.MergeSample(pattern, sum));
                if (pattern.length > maxSlots) maxSlots = pattern.length;
            }
        }
        if (rawPatterns.isEmpty()) {
            // Fall back to the first reachable partition in the representative family.
            for (int target = WireRecipePatterns.MIN_SIZE + 1; target <= WireRecipePatterns.MAX_SIZE; target++) {
                if (!representative.containsKey(target)) continue;
                var partitions = WireRecipePatterns.mergePartitionsForTarget(target, representative.keySet());
                if (!partitions.isEmpty()) {
                    int[] first = partitions.get(0);
                    rawPatterns.add(new WireRecipePatterns.MergeSample(first, target));
                    maxSlots = first.length;
                    break;
                }
            }
        }
        if (rawPatterns.isEmpty() || maxSlots < 2) {
            return null;
        }
        var frames = new ArrayList<CycleSpec.CorrelatedFrames.Frame>(rawPatterns.size());
        for (var pattern : rawPatterns) {
            var frameInputs = new ArrayList<ItemStack>(maxSlots);
            for (int slot = 0; slot < maxSlots; slot++) {
                frameInputs.add(
                        slot < pattern.inputs().length
                                ? new ItemStack(representative.get(pattern.inputs()[slot]))
                                : ItemStack.EMPTY);
            }
            frames.add(new CycleSpec.CorrelatedFrames.Frame(
                    frameInputs, new ItemStack(representative.get(pattern.outputSize()))));
        }
        var inputs = new ArrayList<SlotSpec>(maxSlots);
        inputs.add(new SlotSpec.Cycled(0, allMergeInputs, false));
        for (int slot = 1; slot < maxSlots; slot++) {
            inputs.add(new SlotSpec.Cycled(slot, List.of(), false));
        }
        return new CraftingDisplaySpec(
                ToolFamilySupport.syntheticId("wire_merge/summary"),
                FAMILY_ID,
                GridShape.shapeless(maxSlots),
                inputs,
                frames.get(0).output(),
                allMergeOutputs,
                TransferPolicy.DISPLAY_ONLY,
                false,
                true,
                new CycleSpec.CorrelatedFrames(frames),
                null);
    }

    private static @Nullable Map<Integer, Item> selectRepresentative(
            Map<String, Map<Integer, Item>> families, boolean requireSplit) {
        Map<Integer, Item> preferred = families.get(PREFERRED_SUMMARY_FAMILY);
        if (preferred != null && isUsableSummaryFamily(preferred, requireSplit)) {
            return preferred;
        }
        for (Map<Integer, Item> candidate : families.values()) {
            if (isUsableSummaryFamily(candidate, requireSplit)) {
                return candidate;
            }
        }
        return null;
    }

    private static boolean isUsableSummaryFamily(Map<Integer, Item> sizes, boolean requireSplit) {
        if (requireSplit) {
            return sizes.containsKey(WireRecipePatterns.MIN_SIZE)
                    && !largerSizes(sizes).isEmpty();
        }
        for (int target = WireRecipePatterns.MIN_SIZE + 1; target <= WireRecipePatterns.MAX_SIZE; target++) {
            if (sizes.containsKey(target) && WireRecipePatterns.hasMergePartitionForTarget(target, sizes.keySet())) {
                return true;
            }
        }
        return false;
    }

    private static List<Integer> largerSizes(Map<Integer, Item> sizes) {
        var result = new ArrayList<Integer>();
        for (int size = WireRecipePatterns.MIN_SIZE + 1; size <= WireRecipePatterns.MAX_SIZE; size++) {
            if (sizes.containsKey(size)) result.add(size);
        }
        return result;
    }

    /** Round-robins across reachable target sizes so previews showcase every target size early. */
    private static List<WireRecipePatterns.MergeSample> interleaveSamples(
            List<List<WireRecipePatterns.MergeSample>> byTarget) {
        int maxBucket = 0;
        int total = 0;
        for (var bucket : byTarget) {
            total += bucket.size();
            if (bucket.size() > maxBucket) maxBucket = bucket.size();
        }
        var interleaved = new ArrayList<WireRecipePatterns.MergeSample>(total);
        for (int depth = 0; depth < maxBucket; depth++) {
            for (var bucket : byTarget) {
                if (depth < bucket.size()) {
                    interleaved.add(bucket.get(depth));
                }
            }
        }
        return interleaved;
    }
}

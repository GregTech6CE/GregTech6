package gregtech.compat.dynamic.crafting.families;

import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.compat.dynamic.CycleSpec;
import gregtech.compat.dynamic.DynamicLookupRegistry;
import gregtech.compat.dynamic.FocusQuery;
import gregtech.compat.dynamic.crafting.CraftingDisplaySpec;
import gregtech.compat.dynamic.crafting.DynamicCraftingFamily;
import gregtech.compat.dynamic.crafting.GridShape;
import gregtech.compat.dynamic.crafting.RemainderSpec;
import gregtech.compat.dynamic.crafting.SlotSpec;
import gregtech.compat.dynamic.crafting.TransferPolicy;
import gregtech.content.item.WoodenBucketItem;
import gregtech.engine.fluid.FluidContainerDisplayBinding;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import org.jetbrains.annotations.Nullable;

/**
 * Supplemental crafting lookup mapping filled {@link WoodenBucketItem} output queries ({@code R})
 * to the corresponding empty wooden bucket's crafting recipe while keeping the displayed result
 * as the real empty bucket and keeping recipe trees (BoM) disabled.
 */
public final class WoodenBucketLookupCraftingFamily implements DynamicCraftingFamily {
    public static final String FAMILY_ID = "wooden_bucket_lookup";

    private record RawBucketMatch(RecipeLookupCompat.CraftingEntry entry, WoodenBucketItem bucket, ItemStack output) {}

    private record BucketEntry(String bandId, ItemStack emptyOutput, CraftingDisplaySpec spec) {}

    private record BucketIndex(
            WeakReference<RecipeManager> owner,
            WeakReference<HolderLookup.Provider> registries,
            long generation,
            Map<String, List<BucketEntry>> byBand,
            List<BucketEntry> allEntries) {}

    private final AtomicLong cacheGeneration = new AtomicLong();
    private volatile @Nullable BucketIndex index;

    @Override
    public String familyId() {
        return FAMILY_ID;
    }

    @Override
    public void invalidateCache() {
        cacheGeneration.incrementAndGet();
        index = null;
    }

    @Override
    public List<CraftingDisplaySpec> staticEmiSpecs(@Nullable RecipeManager manager) {
        return staticEmiSpecs(manager, DynamicLookupRegistry.nonNullRegistries(null));
    }

    @Override
    public List<CraftingDisplaySpec> staticEmiSpecs(@Nullable RecipeManager manager, HolderLookup.Provider registries) {
        if (manager == null) {
            return List.of();
        }
        BucketIndex current = bucketIndex(manager, registries);
        if (current.allEntries().isEmpty()) {
            return List.of();
        }
        CraftingDisplaySpec summary = buildSummary(current.allEntries());
        return summary == null ? List.of() : List.of(summary);
    }

    @Override
    public LookupResult lookup(FocusQuery query, @Nullable RecipeManager manager) {
        return lookup(query, manager, DynamicLookupRegistry.nonNullRegistries(null));
    }

    @Override
    public LookupResult lookup(FocusQuery query, @Nullable RecipeManager manager, HolderLookup.Provider registries) {
        if (manager == null || !query.isOutput()) {
            return LookupResult.EMPTY;
        }
        ItemStack focus = ToolFamilySupport.singleItemFocus(query);
        if (focus == null) {
            return LookupResult.EMPTY;
        }
        if (!(focus.getItem() instanceof WoodenBucketItem bucket)
                || bucket.content().empty()) {
            return LookupResult.EMPTY;
        }
        List<BucketEntry> matches =
                bucketIndex(manager, registries).byBand().get(bucket.band().id());
        if (matches == null || matches.isEmpty()) {
            return LookupResult.EMPTY;
        }
        var specs = new ArrayList<CraftingDisplaySpec>(matches.size());
        for (BucketEntry entry : matches) {
            specs.add(entry.spec());
        }
        return LookupResult.exact(specs);
    }

    private BucketIndex bucketIndex(RecipeManager manager, HolderLookup.Provider registries) {
        long generation = cacheGeneration.get();
        BucketIndex cached = index;
        if (cached != null
                && cached.generation() == generation
                && cached.owner().get() == manager
                && cached.registries().get() == registries) {
            return cached;
        }
        var rawMatches = new ArrayList<RawBucketMatch>();
        for (var entry : RecipeLookupCompat.craftingEntries(manager)) {
            ItemStack output = ToolFamilySupport.resultItem(entry.recipe(), registries);
            if (output.getItem() instanceof WoodenBucketItem bucket
                    && bucket.content().empty()) {
                rawMatches.add(new RawBucketMatch(entry, bucket, output.copy()));
            }
        }
        rawMatches.sort(Comparator.comparing(match -> match.entry().id().toString()));

        var byBand = new LinkedHashMap<String, List<BucketEntry>>();
        var all = new ArrayList<BucketEntry>(rawMatches.size());
        var countsByBand = new LinkedHashMap<String, Integer>();
        for (var match : rawMatches) {
            String bandId = match.bucket().band().id();
            int ordinal = countsByBand.merge(bandId, 1, Integer::sum);
            String path =
                    ordinal == 1 ? "wooden_bucket_lookup/" + bandId : "wooden_bucket_lookup/" + bandId + "/" + ordinal;
            CraftingDisplaySpec spec = toDisplaySpec(
                    ToolFamilySupport.syntheticId(path),
                    match.entry().recipe(),
                    match.output().copy());
            if (spec == null) continue;
            var bucketEntry = new BucketEntry(bandId, match.output().copy(), spec);
            byBand.computeIfAbsent(bandId, ignored -> new ArrayList<>()).add(bucketEntry);
            all.add(bucketEntry);
        }
        byBand.replaceAll((band, list) -> List.copyOf(list));
        var built = new BucketIndex(
                new WeakReference<>(manager),
                new WeakReference<>(registries),
                generation,
                byBand.isEmpty() ? Map.of() : Map.copyOf(byBand),
                all.isEmpty() ? List.of() : List.copyOf(all));
        if (cacheGeneration.get() == generation) {
            index = built;
        }
        return built;
    }

    private static @Nullable CraftingDisplaySpec toDisplaySpec(
            ResourceLocation id, CraftingRecipe recipe, ItemStack emptyBucket) {
        List<Ingredient> ingredients = recipe.getIngredients();
        if (ingredients.isEmpty()) {
            return null;
        }
        RemainderSpec remainder = RemainderSpec.ofBacking(recipe);
        if (recipe instanceof ShapedRecipe shaped) {
            int width = shaped.getWidth();
            int height = shaped.getHeight();
            if (width < 1 || width > 3 || height < 1 || height > 3 || ingredients.size() < width * height) {
                return null;
            }
            var compact = new ArrayList<SlotSpec>(width * height);
            boolean anyNonEmpty = false;
            for (int i = 0; i < width * height; i++) {
                SlotSpec slot = ToolFamilySupport.slotFromIngredient(ingredients.get(i), false);
                if (slot.isEmpty() && ingredients.get(i) != Ingredient.EMPTY) return null;
                compact.add(slot);
                if (!slot.isEmpty()) anyNonEmpty = true;
            }
            if (!anyNonEmpty) return null;
            return new CraftingDisplaySpec(
                    id,
                    FAMILY_ID,
                    GridShape.shaped(width, height),
                    GridShape.toNineGrid(width, height, compact, SlotSpec.EMPTY),
                    emptyBucket,
                    List.of(),
                    TransferPolicy.FULL_CRAFTING_AND_PATTERN,
                    false,
                    true,
                    null,
                    remainder);
        }
        if (recipe instanceof ShapelessRecipe) {
            var inputs = new ArrayList<SlotSpec>(ingredients.size());
            for (Ingredient ingredient : ingredients) {
                SlotSpec slot = ToolFamilySupport.slotFromIngredient(ingredient, false);
                if (slot.isEmpty()) return null;
                inputs.add(slot);
            }
            if (inputs.isEmpty() || inputs.size() > 9) return null;
            return new CraftingDisplaySpec(
                    id,
                    FAMILY_ID,
                    GridShape.shapeless(inputs.size()),
                    inputs,
                    emptyBucket,
                    List.of(),
                    TransferPolicy.FULL_CRAFTING_AND_PATTERN,
                    false,
                    true,
                    null,
                    remainder);
        }

        // Unknown custom CraftingRecipe subclasses have no provable shaped layout: never guess a
        // grid width or truncate inputs while claiming FULL_CRAFTING_AND_PATTERN transfer.
        var inputs = new ArrayList<SlotSpec>(ingredients.size());
        for (Ingredient ingredient : ingredients) {
            SlotSpec slot = ToolFamilySupport.slotFromIngredient(ingredient, false);
            if (slot.isEmpty() && ingredient != Ingredient.EMPTY) return null;
            if (!slot.isEmpty()) inputs.add(slot);
        }
        if (inputs.isEmpty() || inputs.size() > 9) return null;
        return new CraftingDisplaySpec(
                id,
                FAMILY_ID,
                GridShape.shapeless(inputs.size()),
                inputs,
                emptyBucket,
                List.of(),
                TransferPolicy.DISPLAY_ONLY,
                false,
                true,
                null,
                remainder);
    }

    private static @Nullable CraftingDisplaySpec buildSummary(List<BucketEntry> entries) {
        var filledOutputs = new ArrayList<ItemStack>();
        for (BucketEntry entry : entries) {
            for (ItemStack variant : FluidContainerDisplayBinding.bucketVariants(entry.emptyOutput())) {
                if (variant.getItem() instanceof WoodenBucketItem b
                        && !b.content().empty()) {
                    filledOutputs.add(variant.copy());
                }
            }
        }
        if (filledOutputs.isEmpty()) {
            return null;
        }

        int maxWidth = 1;
        int maxHeight = 1;
        var frames = new ArrayList<CycleSpec.CorrelatedFrames.Frame>(entries.size());
        for (BucketEntry entry : entries) {
            CraftingDisplaySpec spec = entry.spec();
            List<ItemStack> nine = new ArrayList<>(9);
            if (spec.shape() instanceof GridShape.Shaped shaped) {
                if (shaped.width() > maxWidth) maxWidth = shaped.width();
                if (shaped.height() > maxHeight) maxHeight = shaped.height();
                for (int i = 0; i < 9; i++) {
                    nine.add(representativeStack(spec.inputs().get(i)));
                }
            } else {
                int count = spec.inputs().size();
                if (count > 3) maxHeight = Math.max(maxHeight, (count + 2) / 3);
                maxWidth = Math.max(maxWidth, Math.min(3, count));
                for (int i = 0; i < 9; i++) {
                    nine.add(i < count ? representativeStack(spec.inputs().get(i)) : ItemStack.EMPTY);
                }
            }
            frames.add(new CycleSpec.CorrelatedFrames.Frame(
                    nine, entry.emptyOutput().copy()));
        }
        if (frames.isEmpty()) {
            return null;
        }

        CycleSpec.CorrelatedFrames.Frame firstFrame = frames.get(0);
        var inputs = ToolFamilySupport.nineGrid();
        for (int i = 0; i < 9; i++) {
            boolean everPopulated = false;
            for (var frame : frames) {
                if (!frame.inputAt(i).isEmpty()) {
                    everPopulated = true;
                    break;
                }
            }
            if (!everPopulated) continue;
            // Keep indexStacks restricted to the first representative frame so this fallback
            // summary does not spam every metal plate's U lookup across all 30+ band materials.
            ItemStack rep = firstFrame.inputAt(i);
            inputs.set(i, new SlotSpec.Cycled(i, rep.isEmpty() ? List.of() : List.of(rep), false));
        }

        return new CraftingDisplaySpec(
                ToolFamilySupport.syntheticId("wooden_bucket_lookup/summary"),
                FAMILY_ID,
                GridShape.shaped(maxWidth, maxHeight),
                inputs,
                firstFrame.output(),
                filledOutputs,
                TransferPolicy.DISPLAY_ONLY,
                false,
                true,
                new CycleSpec.CorrelatedFrames(frames),
                null);
    }

    private static ItemStack representativeStack(SlotSpec slot) {
        if (slot instanceof SlotSpec.Exact exact) {
            return exact.stack().copy();
        }
        if (slot instanceof SlotSpec.Tag tag) {
            return tag.previewStacks().isEmpty()
                    ? ItemStack.EMPTY
                    : tag.previewStacks().get(0).copy();
        }
        if (slot instanceof SlotSpec.Candidates candidates) {
            return candidates.stacks().isEmpty()
                    ? ItemStack.EMPTY
                    : candidates.stacks().get(0).copy();
        }
        return ItemStack.EMPTY;
    }
}

package gregtech.compat.dynamic.crafting.families;

import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.compat.dynamic.CycleSpec;
import gregtech.compat.dynamic.FocusQuery;
import gregtech.compat.dynamic.crafting.CraftingDisplaySpec;
import gregtech.compat.dynamic.crafting.DynamicCraftingFamily;
import gregtech.compat.dynamic.crafting.GridShape;
import gregtech.compat.dynamic.crafting.RemainderSpec;
import gregtech.compat.dynamic.crafting.SlotSpec;
import gregtech.compat.dynamic.crafting.TransferPolicy;
import gregtech.content.item.ElectricToolItem;
import gregtech.content.recipe.HandMaterialRules;
import gregtech.content.recipe.HandMaterialRules.Entry;
import gregtech.content.recipe.HandMaterialRules.SlotMatcher;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeManager;
import org.jetbrains.annotations.Nullable;

/**
 * Unified dynamic crafting family for {@link HandMaterialRules} ({@code gt6ce:hand_material}).
 *
 * <p>EMI pre-registers one compact synchronized {@code DISPLAY_ONLY} summary per template instead
 * of ~5,400 per-material static recipes. Both EMI and JEI resolve concrete material outputs and
 * inputs to exact {@code FULL_CRAFTING_AND_PATTERN} specs backed by transient vanilla recipes
 * (preserving single consumer tags for AE2 fuzzy encoding and live backend tool remainders), while
 * shared inputs (tools, rubber plates, empty shafts, iron pickaxe heads) resolve to compact
 * template summaries bound to their static summary IDs so EMI resource-pack filtering stays
 * authoritative.</p>
 */
public final class HandMaterialCraftingFamily implements DynamicCraftingFamily {
    public static final String FAMILY_ID = "hand_material";

    private sealed interface GroupHit permits GroupHit.Exact, GroupHit.FullSummary, GroupHit.SubsetSummary {
        record Exact(Entry entry) implements GroupHit {}

        record FullSummary(String templateId) implements GroupHit {}

        record SubsetSummary(String templateId, List<Entry> entries) implements GroupHit {}
    }

    private record ViewerIndex(
            long generation,
            WeakReference<RecipeManager> owner,
            Map<String, List<Entry>> templateSnapshot,
            Map<String, CraftingDisplaySpec> summaries,
            Map<Item, List<GroupHit>> byInput) {}

    private final AtomicLong cacheGeneration = new AtomicLong();
    private volatile @Nullable ViewerIndex viewerIndex;

    @Override
    public String familyId() {
        return FAMILY_ID;
    }

    @Override
    public boolean hidesNativeRecipe(ResourceLocation id, @Nullable RecipeManager manager) {
        return HandMaterialRules.RECIPE_ID.equals(id) && HandMaterialRules.isActive(manager);
    }

    @Override
    public void invalidateCache() {
        cacheGeneration.incrementAndGet();
        viewerIndex = null;
    }

    @Override
    public List<CraftingDisplaySpec> staticEmiSpecs(@Nullable RecipeManager manager) {
        if (!HandMaterialRules.isActive(manager)) {
            return List.of();
        }
        ViewerIndex index = viewerIndex(manager);
        return index.summaries().isEmpty()
                ? List.of()
                : List.copyOf(index.summaries().values());
    }

    @Override
    public LookupResult lookup(FocusQuery query, @Nullable RecipeManager manager) {
        if (!HandMaterialRules.isActive(manager)) {
            return LookupResult.EMPTY;
        }
        ItemStack focus = ToolFamilySupport.singleItemFocus(query);
        if (focus == null) {
            return LookupResult.EMPTY;
        }
        CraftingRecipe backing = backingRecipe(manager);
        if (backing == null) {
            return LookupResult.EMPTY;
        }
        return query.isOutput() ? lookupOutput(focus.getItem(), backing) : lookupInput(focus, manager, backing);
    }

    /** Deterministic static summary ID for {@code templateId} (used for EMI filter binding). */
    public static ResourceLocation summaryId(String templateId) {
        return ToolFamilySupport.syntheticId("hand_material/summary/" + templateId);
    }

    private static LookupResult lookupOutput(Item focusItem, CraftingRecipe backing) {
        List<Entry> matches = HandMaterialRules.entriesForOutput(focusItem);
        if (matches.isEmpty()) {
            return LookupResult.EMPTY;
        }
        var toolCache = new HashMap<SlotMatcher.Tool, SlotSpec>();
        var tagPreviewCache = new HashMap<TagKey<Item>, List<ItemStack>>();
        var specs = new ArrayList<CraftingDisplaySpec>(matches.size());
        var seen = new HashSet<ResourceLocation>(matches.size());
        for (Entry entry : matches) {
            CraftingDisplaySpec spec = exactSpec(entry, backing, toolCache, tagPreviewCache);
            if (spec != null && seen.add(spec.id())) {
                specs.add(spec);
            }
        }
        return LookupResult.exact(specs);
    }

    private LookupResult lookupInput(ItemStack focus, @Nullable RecipeManager manager, CraftingRecipe backing) {
        // Empty/unpowered electric tools cannot act as crafting catalysts for hand-material recipes.
        if (focus.getItem() instanceof ElectricToolItem electric && !electric.isPoweredUsable(focus)) {
            return LookupResult.EMPTY;
        }
        ViewerIndex index = viewerIndex(manager);
        Item focusItem = focus.getItem();
        List<GroupHit> hits = index.byInput().get(focusItem);
        if (hits == null || hits.isEmpty()) {
            return LookupResult.EMPTY;
        }
        boolean validateElectricMode = focus.getItem() instanceof ElectricToolItem;
        var toolCache = new HashMap<SlotMatcher.Tool, SlotSpec>();
        var tagPreviewCache = new HashMap<TagKey<Item>, List<ItemStack>>();
        var exact = new ArrayList<CraftingDisplaySpec>();
        var summaries = new ArrayList<CraftingDisplaySpec>();
        var seen = new HashSet<ResourceLocation>(hits.size());

        for (GroupHit hit : hits) {
            if (hit instanceof GroupHit.Exact exactHit) {
                if (validateElectricMode && !matchesFocusedInput(exactHit.entry(), focus)) continue;
                CraftingDisplaySpec spec = exactSpec(exactHit.entry(), backing, toolCache, tagPreviewCache);
                if (spec != null) {
                    spec = ToolFamilySupport.pinFocusedSlot(spec, focus);
                    if (seen.add(spec.id())) exact.add(spec);
                }
            } else if (hit instanceof GroupHit.FullSummary full) {
                if (validateElectricMode) {
                    List<Entry> groupEntries = index.templateSnapshot().getOrDefault(full.templateId(), List.of());
                    List<Entry> filtered = filterMatchingEntries(groupEntries, focus);
                    if (filtered.isEmpty()) continue;
                    if (filtered.size() == 1) {
                        CraftingDisplaySpec spec = exactSpec(filtered.get(0), backing, toolCache, tagPreviewCache);
                        if (spec != null) {
                            spec = ToolFamilySupport.pinFocusedSlot(spec, focus);
                            if (seen.add(spec.id())) exact.add(spec);
                        }
                        continue;
                    }
                    if (filtered.size() < groupEntries.size()) {
                        CraftingDisplaySpec sub = buildSummary(
                                full.templateId(), filtered, summaryId(full.templateId()), toolCache, tagPreviewCache);
                        if (sub != null) {
                            sub = ToolFamilySupport.pinFocusedSlot(sub, focus);
                            if (seen.add(sub.id())) summaries.add(sub);
                        }
                        continue;
                    }
                }
                CraftingDisplaySpec base = index.summaries().get(full.templateId());
                if (base != null) {
                    CraftingDisplaySpec pinned = ToolFamilySupport.pinFocusedSlot(base, focus)
                            .withRequiredStaticSummaryId(summaryId(full.templateId()));
                    if (seen.add(pinned.id())) summaries.add(pinned);
                }
            } else if (hit instanceof GroupHit.SubsetSummary subset) {
                List<Entry> matched =
                        validateElectricMode ? filterMatchingEntries(subset.entries(), focus) : subset.entries();
                if (matched.isEmpty()) continue;
                if (matched.size() == 1) {
                    CraftingDisplaySpec spec = exactSpec(matched.get(0), backing, toolCache, tagPreviewCache);
                    if (spec != null) {
                        spec = ToolFamilySupport.pinFocusedSlot(spec, focus);
                        if (seen.add(spec.id())) exact.add(spec);
                    }
                    continue;
                }
                CraftingDisplaySpec sub = buildSummary(
                        subset.templateId(), matched, summaryId(subset.templateId()), toolCache, tagPreviewCache);
                if (sub != null) {
                    sub = ToolFamilySupport.pinFocusedSlot(sub, focus);
                    if (seen.add(sub.id())) summaries.add(sub);
                }
            }
        }

        exact.addAll(summaries);
        return exact.isEmpty() ? LookupResult.EMPTY : LookupResult.exact(exact);
    }

    private static List<Entry> filterMatchingEntries(List<Entry> entries, ItemStack focus) {
        var matched = new ArrayList<Entry>(entries.size());
        for (Entry entry : entries) {
            if (matchesFocusedInput(entry, focus)) matched.add(entry);
        }
        return matched;
    }

    private static boolean matchesFocusedInput(Entry entry, ItemStack focus) {
        for (SlotMatcher slot : entry.slots()) {
            if (slot instanceof SlotMatcher.Tool tool) {
                if (HandMaterialRules.toolIngredient(tool).test(focus)) return true;
            } else if (slot instanceof SlotMatcher.ExactItem exact) {
                if (focus.is(exact.item())) return true;
            } else if (slot instanceof SlotMatcher.Tag tag) {
                if (focus.is(tag.tag())) return true;
            }
        }
        return false;
    }

    private ViewerIndex viewerIndex(@Nullable RecipeManager manager) {
        long generation = cacheGeneration.get();
        Map<String, List<Entry>> templateSnapshot = HandMaterialRules.entriesByTemplate();
        ViewerIndex cached = viewerIndex;
        if (cached != null
                && cached.generation() == generation
                && cached.owner().get() == manager
                && cached.templateSnapshot() == templateSnapshot) {
            return cached;
        }
        ViewerIndex built = buildViewerIndex(generation, manager, templateSnapshot);
        if (cacheGeneration.get() == generation) {
            viewerIndex = built;
        }
        return built;
    }

    private static ViewerIndex buildViewerIndex(
            long generation, @Nullable RecipeManager manager, Map<String, List<Entry>> byTemplate) {
        var toolCache = new HashMap<SlotMatcher.Tool, SlotSpec>();
        var tagPreviewCache = new HashMap<TagKey<Item>, List<ItemStack>>();
        var summaries = new LinkedHashMap<String, CraftingDisplaySpec>(byTemplate.size());
        var byInputMutable = new HashMap<Item, List<GroupHit>>();
        var entryItems = new HashSet<Item>();

        for (var group : byTemplate.entrySet()) {
            String templateId = group.getKey();
            List<Entry> entries = group.getValue();
            if (entries.isEmpty()) continue;

            CraftingDisplaySpec summary = buildSummary(templateId, entries, null, toolCache, tagPreviewCache);
            if (summary != null) {
                summaries.put(templateId, summary);
            }

            var perGroup = new LinkedHashMap<Item, List<Entry>>();
            for (Entry entry : entries) {
                entryItems.clear();
                for (SlotMatcher slot : entry.slots()) {
                    collectMatchingItems(slot, toolCache, tagPreviewCache, entryItems);
                }
                for (Item item : entryItems) {
                    perGroup.computeIfAbsent(item, ignored -> new ArrayList<>()).add(entry);
                }
            }
            for (var itemEntry : perGroup.entrySet()) {
                List<Entry> matched = itemEntry.getValue();
                GroupHit hit;
                if (matched.size() == 1) {
                    hit = new GroupHit.Exact(matched.get(0));
                } else if (matched.size() == entries.size()) {
                    hit = new GroupHit.FullSummary(templateId);
                } else {
                    hit = new GroupHit.SubsetSummary(templateId, List.copyOf(matched));
                }
                byInputMutable
                        .computeIfAbsent(itemEntry.getKey(), ignored -> new ArrayList<>())
                        .add(hit);
            }
        }

        var frozenByInput = new HashMap<Item, List<GroupHit>>(byInputMutable.size());
        for (var entry : byInputMutable.entrySet()) {
            frozenByInput.put(entry.getKey(), List.copyOf(entry.getValue()));
        }
        return new ViewerIndex(
                generation,
                new WeakReference<>(manager),
                byTemplate,
                Collections.unmodifiableMap(summaries),
                Map.copyOf(frozenByInput));
    }

    private static @Nullable CraftingDisplaySpec exactSpec(
            Entry entry,
            CraftingRecipe backing,
            Map<SlotMatcher.Tool, SlotSpec> toolCache,
            Map<TagKey<Item>, List<ItemStack>> tagPreviewCache) {
        if (entry.output().isEmpty()) {
            return null;
        }
        var compact = new ArrayList<SlotSpec>(entry.slots().size());
        boolean anyNonEmpty = false;
        for (SlotMatcher matcher : entry.slots()) {
            SlotSpec slot = toSlotSpec(matcher, toolCache, tagPreviewCache);
            if (slot.isEmpty() && !(matcher instanceof SlotMatcher.Empty)) {
                return null;
            }
            if (!slot.isEmpty()) anyNonEmpty = true;
            compact.add(slot);
        }
        if (!anyNonEmpty) {
            return null;
        }

        GridShape shape;
        List<SlotSpec> inputs;
        if (entry.shaped()) {
            shape = GridShape.shaped(entry.width(), entry.height());
            inputs = GridShape.toNineGrid(entry.width(), entry.height(), compact, SlotSpec.EMPTY);
        } else {
            shape = GridShape.shapeless(compact.size());
            inputs = List.copyOf(compact);
        }
        return new CraftingDisplaySpec(
                exactRecipeId(entry),
                FAMILY_ID,
                shape,
                inputs,
                entry.output().copy(),
                List.of(),
                TransferPolicy.FULL_CRAFTING_AND_PATTERN,
                false,
                true,
                null,
                entry.hasToolSlot() ? RemainderSpec.ofBacking(backing) : null,
                summaryId(entry.templateId()));
    }

    /** Returns the canonical synthetic viewer ID shared by exact lookups and MaterialAtlas previews. */
    public static ResourceLocation exactRecipeId(Entry entry) {
        return ToolFamilySupport.syntheticId("hand_material/" + entry.path());
    }

    private static @Nullable CraftingDisplaySpec buildSummary(
            String templateId,
            List<Entry> entries,
            @Nullable ResourceLocation requiredSummaryId,
            Map<SlotMatcher.Tool, SlotSpec> toolCache,
            Map<TagKey<Item>, List<ItemStack>> tagPreviewCache) {
        if (entries.isEmpty()) {
            return null;
        }
        Entry first = entries.get(0);
        int slotCount = first.slots().size();
        boolean[] varying = new boolean[slotCount];
        for (Entry entry : entries) {
            for (int slot = 0; slot < slotCount; slot++) {
                if (!Objects.equals(first.slots().get(slot), entry.slots().get(slot))) {
                    varying[slot] = true;
                }
            }
        }
        int[] cycleIndex = new int[slotCount];
        int cycledSlots = 0;
        for (int slot = 0; slot < slotCount; slot++) {
            cycleIndex[slot] = varying[slot] ? cycledSlots++ : -1;
        }
        boolean cycling = entries.size() > 1 && cycledSlots > 0;

        var compact = new ArrayList<SlotSpec>(slotCount);
        for (int slot = 0; slot < slotCount; slot++) {
            if (cycling && varying[slot]) {
                var indexStacks = collectIndexStacks(entries, slot, tagPreviewCache);
                if (indexStacks.isEmpty()) return null;
                compact.add(new SlotSpec.Cycled(cycleIndex[slot], indexStacks, false));
            } else {
                SlotMatcher matcher = first.slots().get(slot);
                SlotSpec converted = toSlotSpec(matcher, toolCache, tagPreviewCache);
                if (converted.isEmpty() && !(matcher instanceof SlotMatcher.Empty)) {
                    return null;
                }
                compact.add(converted);
            }
        }

        CycleSpec cycle = null;
        var indexOutputs = new ArrayList<ItemStack>();
        var seenOutputs = new LinkedHashSet<Item>();
        if (cycling) {
            var frames = new ArrayList<CycleSpec.CorrelatedFrames.Frame>(entries.size());
            for (Entry entry : entries) {
                var frameInputs = new ArrayList<ItemStack>(cycledSlots);
                boolean frameValid = true;
                for (int slot = 0; slot < slotCount; slot++) {
                    if (!varying[slot]) continue;
                    ItemStack rep = representativeStack(entry.slots().get(slot), tagPreviewCache);
                    if (rep.isEmpty()) {
                        frameValid = false;
                        break;
                    }
                    frameInputs.add(rep);
                }
                if (!frameValid || entry.output().isEmpty()) continue;
                ItemStack out = entry.output().copy();
                frames.add(new CycleSpec.CorrelatedFrames.Frame(frameInputs, out));
                if (seenOutputs.add(out.getItem())) {
                    indexOutputs.add(out.copy());
                }
            }
            if (frames.isEmpty()) {
                return null;
            }
            cycle = new CycleSpec.CorrelatedFrames(frames);
        } else {
            for (Entry entry : entries) {
                if (!entry.output().isEmpty() && seenOutputs.add(entry.output().getItem())) {
                    indexOutputs.add(entry.output().copy());
                }
            }
        }

        GridShape shape;
        List<SlotSpec> inputs;
        if (first.shaped()) {
            shape = GridShape.shaped(first.width(), first.height());
            inputs = GridShape.toNineGrid(first.width(), first.height(), compact, SlotSpec.EMPTY);
        } else {
            shape = GridShape.shapeless(slotCount);
            inputs = List.copyOf(compact);
        }

        ItemStack leadOutput = cycle instanceof CycleSpec.CorrelatedFrames correlated
                ? correlated.frames().get(0).output()
                : first.output().copy();
        return new CraftingDisplaySpec(
                summaryId(templateId),
                FAMILY_ID,
                shape,
                inputs,
                leadOutput,
                indexOutputs,
                TransferPolicy.DISPLAY_ONLY,
                false,
                true,
                cycle,
                null,
                requiredSummaryId);
    }

    private static SlotSpec toSlotSpec(
            SlotMatcher matcher,
            Map<SlotMatcher.Tool, SlotSpec> toolCache,
            Map<TagKey<Item>, List<ItemStack>> tagPreviewCache) {
        if (matcher instanceof SlotMatcher.Empty) {
            return SlotSpec.EMPTY;
        }
        if (matcher instanceof SlotMatcher.ExactItem exact) {
            return exact.item() == Items.AIR ? SlotSpec.EMPTY : SlotSpec.Exact.of(new ItemStack(exact.item()));
        }
        if (matcher instanceof SlotMatcher.Tag tag) {
            List<ItemStack> previews = tagPreviews(tag, tagPreviewCache);
            return previews.isEmpty() ? SlotSpec.EMPTY : new SlotSpec.Tag(tag.tag(), previews, false);
        }
        if (matcher instanceof SlotMatcher.Tool tool) {
            return toolCache.computeIfAbsent(
                    tool, key -> ToolFamilySupport.slotFromIngredient(HandMaterialRules.toolIngredient(key), true));
        }
        return SlotSpec.EMPTY;
    }

    private static List<ItemStack> tagPreviews(
            SlotMatcher.Tag tag, Map<TagKey<Item>, List<ItemStack>> tagPreviewCache) {
        List<ItemStack> bound = tagPreviewCache.computeIfAbsent(tag.tag(), key -> {
            var stacks = new ArrayList<ItemStack>();
            var seen = new LinkedHashSet<Item>();
            for (var holder : BuiltInRegistries.ITEM.getTagOrEmpty(key)) {
                Item item = holder.value();
                if (item != Items.AIR && item != Items.BARRIER && seen.add(item)) {
                    stacks.add(new ItemStack(item));
                }
            }
            return stacks.isEmpty() ? List.of() : List.copyOf(stacks);
        });
        if (!bound.isEmpty() || BuiltInRegistries.ITEM.getTagNames().findAny().isPresent()) {
            return bound;
        }
        return tag.representative() != null && tag.representative() != Items.AIR
                ? List.of(new ItemStack(tag.representative()))
                : List.of();
    }

    private static ItemStack representativeStack(
            SlotMatcher matcher, Map<TagKey<Item>, List<ItemStack>> tagPreviewCache) {
        if (matcher instanceof SlotMatcher.ExactItem exact) {
            return exact.item() == Items.AIR ? ItemStack.EMPTY : new ItemStack(exact.item());
        }
        if (matcher instanceof SlotMatcher.Tag tag) {
            if (tag.representative() != null
                    && tag.representative() != Items.AIR
                    && tag.representative().builtInRegistryHolder().is(tag.tag())) {
                return new ItemStack(tag.representative());
            }
            List<ItemStack> previews = tagPreviews(tag, tagPreviewCache);
            return previews.isEmpty() ? ItemStack.EMPTY : previews.get(0).copy();
        }
        return ItemStack.EMPTY;
    }

    private static List<ItemStack> collectIndexStacks(
            List<Entry> entries, int slot, Map<TagKey<Item>, List<ItemStack>> tagPreviewCache) {
        var seen = new LinkedHashSet<Item>();
        var stacks = new ArrayList<ItemStack>();
        for (Entry entry : entries) {
            SlotMatcher matcher = entry.slots().get(slot);
            if (matcher instanceof SlotMatcher.ExactItem exact) {
                if (exact.item() != Items.AIR && seen.add(exact.item())) {
                    stacks.add(new ItemStack(exact.item()));
                }
            } else if (matcher instanceof SlotMatcher.Tag tag) {
                for (ItemStack preview : tagPreviews(tag, tagPreviewCache)) {
                    if (!preview.isEmpty() && seen.add(preview.getItem())) {
                        stacks.add(preview.copy());
                    }
                }
            }
        }
        return stacks;
    }

    private static void collectMatchingItems(
            SlotMatcher matcher,
            Map<SlotMatcher.Tool, SlotSpec> toolCache,
            Map<TagKey<Item>, List<ItemStack>> tagPreviewCache,
            HashSet<Item> out) {
        if (matcher instanceof SlotMatcher.ExactItem exact) {
            if (exact.item() != Items.AIR) out.add(exact.item());
            return;
        }
        if (matcher instanceof SlotMatcher.Tag tag) {
            for (ItemStack preview : tagPreviews(tag, tagPreviewCache)) {
                if (!preview.isEmpty()) out.add(preview.getItem());
            }
            return;
        }
        if (matcher instanceof SlotMatcher.Tool tool) {
            SlotSpec spec = toSlotSpec(tool, toolCache, tagPreviewCache);
            if (spec instanceof SlotSpec.Exact exact) {
                out.add(exact.stack().getItem());
            } else if (spec instanceof SlotSpec.Candidates candidates) {
                for (ItemStack candidate : candidates.stacks()) {
                    if (!candidate.isEmpty()) out.add(candidate.getItem());
                }
            } else if (spec instanceof SlotSpec.Tag tag) {
                for (ItemStack preview : tag.previewStacks()) {
                    if (!preview.isEmpty()) out.add(preview.getItem());
                }
            }
        }
    }

    private static @Nullable CraftingRecipe backingRecipe(@Nullable RecipeManager manager) {
        if (manager == null) return null;
        return RecipeLookupCompat.byKey(manager, HandMaterialRules.RECIPE_ID) instanceof CraftingRecipe crafting
                ? crafting
                : null;
    }
}

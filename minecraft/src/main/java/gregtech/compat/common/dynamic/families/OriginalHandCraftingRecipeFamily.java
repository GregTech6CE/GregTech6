package gregtech.compat.common.dynamic.families;

import gregtech.compat.common.dynamic.CraftingDisplaySpec;
import gregtech.compat.common.dynamic.CycleSpec;
import gregtech.compat.common.dynamic.DynamicRecipeFamily;
import gregtech.compat.common.dynamic.FocusQuery;
import gregtech.compat.common.dynamic.GridShape;
import gregtech.compat.common.dynamic.RemainderSpec;
import gregtech.compat.common.dynamic.SlotSpec;
import gregtech.compat.common.dynamic.TransferPolicy;
import gregtech.content.item.ElectricToolItem;
import gregtech.content.recipe.OriginalHandCraftingRecipe;
import gregtech.content.recipe.OriginalHandCraftingRules;
import gregtech.content.recipe.OriginalHandCraftingRules.Entry;
import gregtech.content.recipe.OriginalHandCraftingRules.SlotMatcher;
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
import java.util.Set;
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
 * Unified dynamic crafting family for {@link OriginalHandCraftingRules}
 * ({@code gt6ce:original_hand_crafting/*}).
 *
 * <p>EMI pre-registers one compact synchronized {@code DISPLAY_ONLY} summary per active template
 * (~36 templates) instead of ~5,150 per-material runtime recipes. Both EMI and JEI resolve concrete
 * material outputs and inputs to exact {@code FULL_CRAFTING_AND_PATTERN} specs backed by transient
 * vanilla recipes (preserving single consumer tags for AE2 fuzzy encoding and live backend tool
 * remainders), while shared inputs (tools, steel groups, crafting tables, chests, circuits, gold
 * cables) resolve to compact template summaries bound to their static summary IDs with focused-slot
 * pinning and electric tool mode validation.</p>
 */
public final class OriginalHandCraftingRecipeFamily implements DynamicRecipeFamily {
    public static final String FAMILY_ID = "original_hand_crafting";

    private sealed interface GroupHit permits GroupHit.Exact, GroupHit.FullSummary, GroupHit.SubsetSummary {
        record Exact(Entry entry) implements GroupHit {}

        record FullSummary(String templateId) implements GroupHit {}

        record SubsetSummary(String templateId, List<Entry> entries) implements GroupHit {}
    }

    private record ViewerIndex(
            long generation,
            WeakReference<RecipeManager> owner,
            Map<String, List<Entry>> templateSnapshot,
            Map<String, Set<String>> activeDisabledSets,
            Map<String, List<Entry>> activeEntriesByTemplate,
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
        return OriginalHandCraftingRules.isTemplateRecipe(manager, id);
    }

    @Override
    public void invalidateCache() {
        cacheGeneration.incrementAndGet();
        viewerIndex = null;
    }

    @Override
    public List<CraftingDisplaySpec> staticEmiSpecs(@Nullable RecipeManager manager) {
        Map<String, OriginalHandCraftingRecipe> activeTemplates = OriginalHandCraftingRules.activeTemplates(manager);
        if (activeTemplates.isEmpty()) {
            return List.of();
        }
        ViewerIndex index = viewerIndex(manager, activeTemplates);
        return index.summaries().isEmpty()
                ? List.of()
                : List.copyOf(index.summaries().values());
    }

    @Override
    public LookupResult lookup(FocusQuery query, @Nullable RecipeManager manager) {
        ItemStack focus = ToolFamilySupport.singleItemFocus(query);
        if (focus == null) {
            return LookupResult.EMPTY;
        }
        if (query.isOutput()) {
            return lookupOutput(focus.getItem(), manager);
        }
        Map<String, OriginalHandCraftingRecipe> activeTemplates = OriginalHandCraftingRules.activeTemplates(manager);
        if (activeTemplates.isEmpty()) {
            return LookupResult.EMPTY;
        }
        return lookupInput(focus, manager, activeTemplates);
    }

    /** Deterministic static summary ID for {@code templateId} (used for EMI filter binding). */
    public static ResourceLocation summaryId(String templateId) {
        return ToolFamilySupport.syntheticId("original_hand_crafting/summary/" + templateId);
    }

    private static LookupResult lookupOutput(Item focusItem, @Nullable RecipeManager manager) {
        List<Entry> matches = OriginalHandCraftingRules.entriesForOutput(focusItem);
        if (matches.isEmpty()) {
            return LookupResult.EMPTY;
        }
        var toolCache = new HashMap<SlotMatcher.Tool, SlotSpec>();
        var tagPreviewCache = new HashMap<TagKey<Item>, List<ItemStack>>();
        var specs = new ArrayList<CraftingDisplaySpec>(matches.size());
        var seen = new HashSet<ResourceLocation>(matches.size());
        for (Entry entry : matches) {
            OriginalHandCraftingRecipe backing = OriginalHandCraftingRules.activeRecipe(manager, entry.templateId());
            if (backing == null || backing.isMaterialDisabled(entry.material())) continue;
            CraftingDisplaySpec spec = exactSpec(entry, backing, toolCache, tagPreviewCache);
            if (spec != null && seen.add(spec.id())) {
                specs.add(spec);
            }
        }
        return specs.isEmpty() ? LookupResult.EMPTY : LookupResult.exact(specs);
    }

    private LookupResult lookupInput(
            ItemStack focus, @Nullable RecipeManager manager, Map<String, OriginalHandCraftingRecipe> activeTemplates) {
        // Empty/unpowered electric tools cannot act as crafting catalysts.
        if (focus.getItem() instanceof ElectricToolItem electric && !electric.isPoweredUsable(focus)) {
            return LookupResult.EMPTY;
        }
        ViewerIndex index = viewerIndex(manager, activeTemplates);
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
                OriginalHandCraftingRecipe backing =
                        activeTemplates.get(exactHit.entry().templateId());
                if (backing == null
                        || backing.isMaterialDisabled(exactHit.entry().material())) continue;
                CraftingDisplaySpec spec = exactSpec(exactHit.entry(), backing, toolCache, tagPreviewCache);
                if (spec != null) {
                    spec = ToolFamilySupport.pinFocusedSlot(spec, focus);
                    if (seen.add(spec.id())) exact.add(spec);
                }
            } else if (hit instanceof GroupHit.FullSummary full) {
                if (validateElectricMode) {
                    List<Entry> groupEntries =
                            index.activeEntriesByTemplate().getOrDefault(full.templateId(), List.of());
                    List<Entry> filtered = filterMatchingEntries(groupEntries, focus);
                    if (filtered.isEmpty()) continue;
                    if (filtered.size() == 1) {
                        OriginalHandCraftingRecipe backing = activeTemplates.get(full.templateId());
                        if (backing != null) {
                            CraftingDisplaySpec spec = exactSpec(filtered.get(0), backing, toolCache, tagPreviewCache);
                            if (spec != null) {
                                spec = ToolFamilySupport.pinFocusedSlot(spec, focus);
                                if (seen.add(spec.id())) exact.add(spec);
                            }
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
                    OriginalHandCraftingRecipe backing = activeTemplates.get(subset.templateId());
                    if (backing != null) {
                        CraftingDisplaySpec spec = exactSpec(matched.get(0), backing, toolCache, tagPreviewCache);
                        if (spec != null) {
                            spec = ToolFamilySupport.pinFocusedSlot(spec, focus);
                            if (seen.add(spec.id())) exact.add(spec);
                        }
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

    static boolean matchesFocusedInput(Entry entry, ItemStack focus) {
        for (SlotMatcher slot : entry.slots()) {
            if (slot instanceof SlotMatcher.Tool tool) {
                if (OriginalHandCraftingRules.toolIngredient(tool).test(focus)) return true;
            } else if (slot instanceof SlotMatcher.ExactItem exact) {
                if (focus.is(exact.item())) return true;
            } else if (slot instanceof SlotMatcher.Tag tag) {
                if (focus.is(tag.tag())) return true;
            } else if (slot instanceof SlotMatcher.TagWithExtras tagWithExtras) {
                if (focus.is(tagWithExtras.tag()) || tagWithExtras.extraItems().contains(focus.getItem())) {
                    return true;
                }
            } else if (slot instanceof SlotMatcher.Items items) {
                if (items.items().contains(focus.getItem())) return true;
            }
        }
        return false;
    }

    private ViewerIndex viewerIndex(
            @Nullable RecipeManager manager, Map<String, OriginalHandCraftingRecipe> activeTemplates) {
        long generation = cacheGeneration.get();
        Map<String, List<Entry>> templateSnapshot = OriginalHandCraftingRules.entriesByTemplate();
        var activeDisabledSets = new LinkedHashMap<String, Set<String>>(activeTemplates.size());
        for (var entry : activeTemplates.entrySet()) {
            activeDisabledSets.put(entry.getKey(), entry.getValue().disabledHeadMaterialSet());
        }
        ViewerIndex cached = viewerIndex;
        if (cached != null
                && cached.generation() == generation
                && cached.owner().get() == manager
                && cached.templateSnapshot() == templateSnapshot
                && cached.activeDisabledSets().equals(activeDisabledSets)) {
            return cached;
        }
        ViewerIndex built = buildViewerIndex(
                generation, manager, templateSnapshot, Collections.unmodifiableMap(activeDisabledSets));
        if (cacheGeneration.get() == generation) {
            viewerIndex = built;
        }
        return built;
    }

    private static ViewerIndex buildViewerIndex(
            long generation,
            @Nullable RecipeManager manager,
            Map<String, List<Entry>> byTemplate,
            Map<String, Set<String>> activeDisabledSets) {
        var toolCache = new HashMap<SlotMatcher.Tool, SlotSpec>();
        var tagPreviewCache = new HashMap<TagKey<Item>, List<ItemStack>>();
        var summaries = new LinkedHashMap<String, CraftingDisplaySpec>(activeDisabledSets.size());
        var activeEntriesByTemplate = new LinkedHashMap<String, List<Entry>>(activeDisabledSets.size());
        var byInputMutable = new HashMap<Item, List<GroupHit>>();
        var entryItems = new HashSet<Item>();

        for (var activeEntry : activeDisabledSets.entrySet()) {
            String templateId = activeEntry.getKey();
            Set<String> disabled = activeEntry.getValue();
            List<Entry> rawEntries = byTemplate.get(templateId);
            if (rawEntries == null || rawEntries.isEmpty()) continue;
            List<Entry> entries;
            if (disabled.isEmpty()) {
                entries = rawEntries;
            } else {
                var filtered = new ArrayList<Entry>(rawEntries.size());
                for (Entry entry : rawEntries) {
                    if (!OriginalHandCraftingRules.isMaterialDisabled(entry.material(), disabled)) {
                        filtered.add(entry);
                    }
                }
                entries = filtered.isEmpty() ? List.of() : List.copyOf(filtered);
            }
            if (entries.isEmpty()) continue;
            activeEntriesByTemplate.put(templateId, entries);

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
                activeDisabledSets,
                Collections.unmodifiableMap(activeEntriesByTemplate),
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

        GridShape shape = GridShape.shaped(entry.width(), entry.height());
        List<SlotSpec> inputs = GridShape.toNineGrid(entry.width(), entry.height(), compact, SlotSpec.EMPTY);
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
        return ToolFamilySupport.syntheticId("original_hand_crafting/" + entry.path());
    }

    static @Nullable CraftingDisplaySpec buildSummary(
            String templateId, List<Entry> entries, @Nullable ResourceLocation requiredSummaryId) {
        return buildSummary(templateId, entries, requiredSummaryId, new HashMap<>(), new HashMap<>());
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

        GridShape shape = GridShape.shaped(first.width(), first.height());
        List<SlotSpec> inputs = GridShape.toNineGrid(first.width(), first.height(), compact, SlotSpec.EMPTY);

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
            List<ItemStack> previews = tagPreviews(tag.tag(), tag.representative(), tagPreviewCache);
            return previews.isEmpty() ? SlotSpec.EMPTY : new SlotSpec.Tag(tag.tag(), previews, false);
        }
        if (matcher instanceof SlotMatcher.TagWithExtras tagWithExtras) {
            List<ItemStack> previews =
                    tagPreviews(tagWithExtras.tag(), tagWithExtras.representative(), tagPreviewCache);
            var combined = new ArrayList<ItemStack>(
                    previews.size() + tagWithExtras.extraItems().size());
            var seen = new LinkedHashSet<Item>();
            for (ItemStack preview : previews) {
                if (!preview.isEmpty() && seen.add(preview.getItem())) {
                    combined.add(preview.copy());
                }
            }
            boolean addedExtra = false;
            for (Item extra : tagWithExtras.extraItems()) {
                if (extra != Items.AIR && extra != Items.BARRIER && seen.add(extra)) {
                    combined.add(new ItemStack(extra));
                    addedExtra = true;
                }
            }
            if (!addedExtra) {
                return previews.isEmpty() ? SlotSpec.EMPTY : new SlotSpec.Tag(tagWithExtras.tag(), previews, false);
            }
            return ToolFamilySupport.slotOf(combined, false);
        }
        if (matcher instanceof SlotMatcher.Items items) {
            var stacks = new ArrayList<ItemStack>(items.items().size());
            for (Item item : items.items()) {
                if (item != Items.AIR && item != Items.BARRIER) {
                    stacks.add(new ItemStack(item));
                }
            }
            return ToolFamilySupport.slotOf(stacks, false);
        }
        if (matcher instanceof SlotMatcher.Tool tool) {
            return toolCache.computeIfAbsent(
                    tool,
                    key -> ToolFamilySupport.slotFromIngredient(OriginalHandCraftingRules.toolIngredient(key), true));
        }
        return SlotSpec.EMPTY;
    }

    private static List<ItemStack> tagPreviews(
            TagKey<Item> tag, @Nullable Item representative, Map<TagKey<Item>, List<ItemStack>> tagPreviewCache) {
        List<ItemStack> bound = tagPreviewCache.computeIfAbsent(tag, key -> {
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
        return representative != null && representative != Items.AIR
                ? List.of(new ItemStack(representative))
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
            List<ItemStack> previews = tagPreviews(tag.tag(), null, tagPreviewCache);
            return previews.isEmpty() ? ItemStack.EMPTY : previews.get(0).copy();
        }
        if (matcher instanceof SlotMatcher.TagWithExtras tagWithExtras) {
            if (tagWithExtras.representative() != null
                    && tagWithExtras.representative() != Items.AIR
                    && tagWithExtras.representative().builtInRegistryHolder().is(tagWithExtras.tag())) {
                return new ItemStack(tagWithExtras.representative());
            }
            List<ItemStack> previews = tagPreviews(tagWithExtras.tag(), null, tagPreviewCache);
            if (!previews.isEmpty()) return previews.get(0).copy();
            for (Item extra : tagWithExtras.extraItems()) {
                if (extra != Items.AIR && extra != Items.BARRIER) return new ItemStack(extra);
            }
            return ItemStack.EMPTY;
        }
        if (matcher instanceof SlotMatcher.Items items) {
            for (Item item : items.items()) {
                if (item != Items.AIR && item != Items.BARRIER) return new ItemStack(item);
            }
            return ItemStack.EMPTY;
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
                if (exact.item() != Items.AIR && exact.item() != Items.BARRIER && seen.add(exact.item())) {
                    stacks.add(new ItemStack(exact.item()));
                }
            } else if (matcher instanceof SlotMatcher.Tag tag) {
                for (ItemStack preview : tagPreviews(tag.tag(), tag.representative(), tagPreviewCache)) {
                    if (!preview.isEmpty() && seen.add(preview.getItem())) {
                        stacks.add(preview.copy());
                    }
                }
            } else if (matcher instanceof SlotMatcher.TagWithExtras tagWithExtras) {
                for (ItemStack preview :
                        tagPreviews(tagWithExtras.tag(), tagWithExtras.representative(), tagPreviewCache)) {
                    if (!preview.isEmpty() && seen.add(preview.getItem())) {
                        stacks.add(preview.copy());
                    }
                }
                for (Item extra : tagWithExtras.extraItems()) {
                    if (extra != Items.AIR && extra != Items.BARRIER && seen.add(extra)) {
                        stacks.add(new ItemStack(extra));
                    }
                }
            } else if (matcher instanceof SlotMatcher.Items items) {
                for (Item item : items.items()) {
                    if (item != Items.AIR && item != Items.BARRIER && seen.add(item)) {
                        stacks.add(new ItemStack(item));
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
            if (exact.item() != Items.AIR && exact.item() != Items.BARRIER) out.add(exact.item());
            return;
        }
        if (matcher instanceof SlotMatcher.Tag tag) {
            for (ItemStack preview : tagPreviews(tag.tag(), tag.representative(), tagPreviewCache)) {
                if (!preview.isEmpty()) out.add(preview.getItem());
            }
            return;
        }
        if (matcher instanceof SlotMatcher.TagWithExtras tagWithExtras) {
            for (ItemStack preview :
                    tagPreviews(tagWithExtras.tag(), tagWithExtras.representative(), tagPreviewCache)) {
                if (!preview.isEmpty()) out.add(preview.getItem());
            }
            for (Item extra : tagWithExtras.extraItems()) {
                if (extra != Items.AIR && extra != Items.BARRIER) out.add(extra);
            }
            return;
        }
        if (matcher instanceof SlotMatcher.Items items) {
            for (Item item : items.items()) {
                if (item != Items.AIR && item != Items.BARRIER) out.add(item);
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
}

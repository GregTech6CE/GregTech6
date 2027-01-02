package gregtech.compat.common.dynamic.families;

import gregtech.bridge.platform.Mc;
import gregtech.compat.common.dynamic.CraftingDisplaySpec;
import gregtech.compat.common.dynamic.CycleSpec;
import gregtech.compat.common.dynamic.DynamicRecipeFamily;
import gregtech.compat.common.dynamic.GridShape;
import gregtech.compat.common.dynamic.RemainderSpec;
import gregtech.compat.common.dynamic.SlotSpec;
import gregtech.compat.common.dynamic.TransferPolicy;
import gregtech.content.item.ElectricToolItem;
import gregtech.content.recipe.CraftingTemplateSlots.SlotMatcher;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import org.jetbrains.annotations.Nullable;

/**
 * Shared composition helper for template-backed dynamic crafting viewer families
 * ({@link OriginalHandCraftingRecipeFamily} and {@link StoneCraftingRecipeFamily}):
 * per-template input indexing, compact correlated-frame summaries, exact transferable specs,
 * and electric-tool mode validation with group-level fixed-slot short-circuiting.
 */
final class TemplateCraftingViewerSupport {
    private TemplateCraftingViewerSupport() {}

    /** Lightweight read-only adapter mapping a rule family's entry type into shared viewer logic. */
    interface EntryAdapter<E> {
        String familyId();

        ResourceLocation exactId(E entry);

        ResourceLocation summaryId(String templateId);

        String templateId(E entry);

        boolean shapeless(E entry);

        int width(E entry);

        int height(E entry);

        List<SlotMatcher> slots(E entry);

        boolean hasToolSlot(E entry);

        ItemStack output(E entry);

        Ingredient toolIngredient(SlotMatcher.Tool tool);
    }

    sealed interface GroupHit<E> permits GroupHit.Exact, GroupHit.FullSummary, GroupHit.SubsetSummary {
        record Exact<E>(E entry) implements GroupHit<E> {}

        record FullSummary<E>(String templateId) implements GroupHit<E> {}

        record SubsetSummary<E>(String templateId, List<E> entries) implements GroupHit<E> {}
    }

    /** Per-template invariant/varying slot metadata enabling O(1) electric-tool group validation. */
    record TemplateSlotShape(List<SlotMatcher> fixedSlots, boolean hasVaryingToolSlot) {}

    /** Immutable prebuilt viewer index shared across output/input lookups for one cache generation. */
    record TemplateIndex<E>(
            Map<String, List<E>> activeEntriesByTemplate,
            Map<String, CraftingDisplaySpec> summaries,
            Map<String, TemplateSlotShape> slotShapes,
            Map<Item, List<GroupHit<E>>> byInput) {}

    /** Builds summaries, slot-shape metadata, and reverse input index for active template entries. */
    static <E> TemplateIndex<E> buildIndex(Map<String, List<E>> activeEntriesByTemplate, EntryAdapter<E> adapter) {
        var toolCache = new HashMap<SlotMatcher.Tool, SlotSpec>();
        var tagPreviewCache = new HashMap<TagKey<Item>, List<ItemStack>>();
        var summaries = new LinkedHashMap<String, CraftingDisplaySpec>(activeEntriesByTemplate.size());
        var slotShapes = new LinkedHashMap<String, TemplateSlotShape>(activeEntriesByTemplate.size());
        var frozenActive = new LinkedHashMap<String, List<E>>(activeEntriesByTemplate.size());
        var byInputMutable = new HashMap<Item, List<GroupHit<E>>>();
        var entryItems = new HashSet<Item>();

        for (var templateEntry : activeEntriesByTemplate.entrySet()) {
            String templateId = templateEntry.getKey();
            List<E> entries = templateEntry.getValue();
            if (entries == null || entries.isEmpty()) continue;
            frozenActive.put(templateId, entries);
            slotShapes.put(templateId, analyzeSlotShape(entries, adapter));

            CraftingDisplaySpec summary = buildSummary(templateId, entries, null, toolCache, tagPreviewCache, adapter);
            if (summary != null) {
                summaries.put(templateId, summary);
            }

            var perGroup = new LinkedHashMap<Item, List<E>>();
            for (E entry : entries) {
                entryItems.clear();
                for (SlotMatcher slot : adapter.slots(entry)) {
                    collectMatchingItems(slot, toolCache, tagPreviewCache, adapter, entryItems);
                }
                for (Item item : entryItems) {
                    perGroup.computeIfAbsent(item, ignored -> new ArrayList<>()).add(entry);
                }
            }
            for (var itemEntry : perGroup.entrySet()) {
                List<E> matched = itemEntry.getValue();
                GroupHit<E> hit;
                if (matched.size() == 1) {
                    hit = new GroupHit.Exact<>(matched.get(0));
                } else if (matched.size() == entries.size()) {
                    hit = new GroupHit.FullSummary<>(templateId);
                } else {
                    hit = new GroupHit.SubsetSummary<>(templateId, List.copyOf(matched));
                }
                byInputMutable
                        .computeIfAbsent(itemEntry.getKey(), ignored -> new ArrayList<>())
                        .add(hit);
            }
        }

        var frozenByInput = new HashMap<Item, List<GroupHit<E>>>(byInputMutable.size());
        for (var entry : byInputMutable.entrySet()) {
            frozenByInput.put(entry.getKey(), List.copyOf(entry.getValue()));
        }
        return new TemplateIndex<>(
                Collections.unmodifiableMap(frozenActive),
                Collections.unmodifiableMap(summaries),
                Collections.unmodifiableMap(slotShapes),
                Map.copyOf(frozenByInput));
    }

    /** Resolves exact transferable output specs for concrete output matches. */
    static <E> DynamicRecipeFamily.LookupResult lookupOutput(
            List<E> matches, Function<E, @Nullable CraftingRecipe> backingLookup, EntryAdapter<E> adapter) {
        if (matches.isEmpty()) {
            return DynamicRecipeFamily.LookupResult.EMPTY;
        }
        var toolCache = new HashMap<SlotMatcher.Tool, SlotSpec>();
        var tagPreviewCache = new HashMap<TagKey<Item>, List<ItemStack>>();
        var specs = new ArrayList<CraftingDisplaySpec>(matches.size());
        var seen = new HashSet<ResourceLocation>(matches.size());
        for (E entry : matches) {
            CraftingRecipe backing = backingLookup.apply(entry);
            if (backing == null) continue;
            CraftingDisplaySpec spec = exactSpec(entry, backing, toolCache, tagPreviewCache, adapter);
            if (spec != null && seen.add(spec.id())) {
                specs.add(spec);
            }
        }
        return specs.isEmpty() ? DynamicRecipeFamily.LookupResult.EMPTY : DynamicRecipeFamily.LookupResult.exact(specs);
    }

    /** Resolves exact specs and compact pinned summaries for an input focus. */
    static <E> DynamicRecipeFamily.LookupResult lookupInput(
            ItemStack focus,
            TemplateIndex<E> index,
            Function<E, @Nullable CraftingRecipe> entryBackingLookup,
            Function<String, @Nullable CraftingRecipe> templateBackingLookup,
            EntryAdapter<E> adapter) {
        if (focus.getItem() instanceof ElectricToolItem electric && !electric.isPoweredUsable(focus)) {
            return DynamicRecipeFamily.LookupResult.EMPTY;
        }
        List<GroupHit<E>> hits = index.byInput().get(focus.getItem());
        if (hits == null || hits.isEmpty()) {
            return DynamicRecipeFamily.LookupResult.EMPTY;
        }
        boolean validateElectricMode = focus.getItem() instanceof ElectricToolItem;
        var toolCache = new HashMap<SlotMatcher.Tool, SlotSpec>();
        var tagPreviewCache = new HashMap<TagKey<Item>, List<ItemStack>>();
        var exact = new ArrayList<CraftingDisplaySpec>();
        var summaries = new ArrayList<CraftingDisplaySpec>();
        var seen = new HashSet<ResourceLocation>(hits.size());

        for (GroupHit<E> hit : hits) {
            if (hit instanceof GroupHit.Exact<E> exactHit) {
                if (validateElectricMode && !matchesFocusedInput(exactHit.entry(), focus, adapter)) continue;
                CraftingRecipe backing = entryBackingLookup.apply(exactHit.entry());
                if (backing == null) continue;
                CraftingDisplaySpec spec = exactSpec(exactHit.entry(), backing, toolCache, tagPreviewCache, adapter);
                if (spec != null) {
                    spec = ToolFamilySupport.pinFocusedSlot(spec, focus);
                    if (seen.add(spec.id())) exact.add(spec);
                }
            } else if (hit instanceof GroupHit.FullSummary<E> full) {
                String templateId = full.templateId();
                if (validateElectricMode) {
                    TemplateSlotShape shape = index.slotShapes().get(templateId);
                    boolean fixedMatched = shape != null && matchesAnySlot(shape.fixedSlots(), focus, adapter);
                    if (!fixedMatched) {
                        if (shape != null && !shape.hasVaryingToolSlot()) {
                            continue;
                        }
                        List<E> groupEntries = index.activeEntriesByTemplate().getOrDefault(templateId, List.of());
                        List<E> filtered = filterMatchingEntries(groupEntries, focus, adapter);
                        if (filtered.isEmpty()) continue;
                        if (filtered.size() == 1) {
                            CraftingRecipe backing = templateBackingLookup.apply(templateId);
                            if (backing != null) {
                                CraftingDisplaySpec spec =
                                        exactSpec(filtered.get(0), backing, toolCache, tagPreviewCache, adapter);
                                if (spec != null) {
                                    spec = ToolFamilySupport.pinFocusedSlot(spec, focus);
                                    if (seen.add(spec.id())) exact.add(spec);
                                }
                            }
                            continue;
                        }
                        if (filtered.size() < groupEntries.size()) {
                            CraftingDisplaySpec sub = buildSummary(
                                    templateId,
                                    filtered,
                                    adapter.summaryId(templateId),
                                    toolCache,
                                    tagPreviewCache,
                                    adapter);
                            if (sub != null) {
                                sub = ToolFamilySupport.pinFocusedSlot(sub, focus);
                                if (seen.add(sub.id())) summaries.add(sub);
                            }
                            continue;
                        }
                    }
                }
                CraftingDisplaySpec base = index.summaries().get(templateId);
                if (base != null) {
                    CraftingDisplaySpec pinned = ToolFamilySupport.pinFocusedSlot(base, focus)
                            .withRequiredStaticSummaryId(adapter.summaryId(templateId));
                    if (seen.add(pinned.id())) summaries.add(pinned);
                }
            } else if (hit instanceof GroupHit.SubsetSummary<E> subset) {
                String templateId = subset.templateId();
                List<E> matched;
                if (validateElectricMode) {
                    TemplateSlotShape shape = index.slotShapes().get(templateId);
                    if (shape != null && matchesAnySlot(shape.fixedSlots(), focus, adapter)) {
                        matched = subset.entries();
                    } else if (shape != null && !shape.hasVaryingToolSlot()) {
                        matched = List.of();
                    } else {
                        matched = filterMatchingEntries(subset.entries(), focus, adapter);
                    }
                } else {
                    matched = subset.entries();
                }
                if (matched.isEmpty()) continue;
                if (matched.size() == 1) {
                    CraftingRecipe backing = templateBackingLookup.apply(templateId);
                    if (backing != null) {
                        CraftingDisplaySpec spec =
                                exactSpec(matched.get(0), backing, toolCache, tagPreviewCache, adapter);
                        if (spec != null) {
                            spec = ToolFamilySupport.pinFocusedSlot(spec, focus);
                            if (seen.add(spec.id())) exact.add(spec);
                        }
                    }
                    continue;
                }
                CraftingDisplaySpec sub = buildSummary(
                        templateId, matched, adapter.summaryId(templateId), toolCache, tagPreviewCache, adapter);
                if (sub != null) {
                    sub = ToolFamilySupport.pinFocusedSlot(sub, focus);
                    if (seen.add(sub.id())) summaries.add(sub);
                }
            }
        }

        exact.addAll(summaries);
        return exact.isEmpty() ? DynamicRecipeFamily.LookupResult.EMPTY : DynamicRecipeFamily.LookupResult.exact(exact);
    }

    private static <E> TemplateSlotShape analyzeSlotShape(List<E> entries, EntryAdapter<E> adapter) {
        List<SlotMatcher> firstSlots = adapter.slots(entries.get(0));
        int slotCount = firstSlots.size();
        var fixedSlots = new ArrayList<SlotMatcher>(slotCount);
        boolean hasVaryingTool = false;
        for (int slot = 0; slot < slotCount; slot++) {
            SlotMatcher firstMatcher = firstSlots.get(slot);
            boolean varying = false;
            boolean slotHasTool = firstMatcher instanceof SlotMatcher.Tool;
            for (int i = 1; i < entries.size(); i++) {
                SlotMatcher candidate = adapter.slots(entries.get(i)).get(slot);
                if (!Objects.equals(firstMatcher, candidate)) {
                    varying = true;
                }
                if (candidate instanceof SlotMatcher.Tool) {
                    slotHasTool = true;
                }
            }
            if (!varying) {
                if (!(firstMatcher instanceof SlotMatcher.Empty)) {
                    fixedSlots.add(firstMatcher);
                }
            } else if (slotHasTool) {
                hasVaryingTool = true;
            }
        }
        return new TemplateSlotShape(List.copyOf(fixedSlots), hasVaryingTool);
    }

    private static <E> List<E> filterMatchingEntries(List<E> entries, ItemStack focus, EntryAdapter<E> adapter) {
        var matched = new ArrayList<E>(entries.size());
        for (E entry : entries) {
            if (matchesFocusedInput(entry, focus, adapter)) matched.add(entry);
        }
        return matched;
    }

    private static <E> boolean matchesFocusedInput(E entry, ItemStack focus, EntryAdapter<E> adapter) {
        return matchesAnySlot(adapter.slots(entry), focus, adapter);
    }

    private static <E> boolean matchesAnySlot(List<SlotMatcher> slots, ItemStack focus, EntryAdapter<E> adapter) {
        for (SlotMatcher slot : slots) {
            if (slot instanceof SlotMatcher.Tool tool) {
                if (adapter.toolIngredient(tool).test(focus)) return true;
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

    private static <E> @Nullable CraftingDisplaySpec exactSpec(
            E entry,
            CraftingRecipe backing,
            Map<SlotMatcher.Tool, SlotSpec> toolCache,
            Map<TagKey<Item>, List<ItemStack>> tagPreviewCache,
            EntryAdapter<E> adapter) {
        ItemStack output = adapter.output(entry);
        if (output.isEmpty()) {
            return null;
        }
        List<SlotMatcher> entrySlots = adapter.slots(entry);
        var compact = new ArrayList<SlotSpec>(entrySlots.size());
        boolean anyNonEmpty = false;
        for (SlotMatcher matcher : entrySlots) {
            SlotSpec slot = toSlotSpec(matcher, toolCache, tagPreviewCache, adapter);
            if (slot.isEmpty() && !(matcher instanceof SlotMatcher.Empty)) {
                return null;
            }
            if (!slot.isEmpty()) anyNonEmpty = true;
            compact.add(slot);
        }
        if (!anyNonEmpty) {
            return null;
        }

        boolean shapeless = adapter.shapeless(entry);
        GridShape shape = shapeless
                ? GridShape.shapeless(compact.size())
                : GridShape.shaped(adapter.width(entry), adapter.height(entry));
        List<SlotSpec> inputs = shapeless
                ? List.copyOf(compact)
                : GridShape.toNineGrid(adapter.width(entry), adapter.height(entry), compact, SlotSpec.EMPTY);
        return new CraftingDisplaySpec(
                adapter.exactId(entry),
                adapter.familyId(),
                shape,
                inputs,
                output.copy(),
                List.of(),
                TransferPolicy.FULL_CRAFTING_AND_PATTERN,
                false,
                true,
                null,
                adapter.hasToolSlot(entry) ? RemainderSpec.ofBacking(backing) : null,
                adapter.summaryId(adapter.templateId(entry)));
    }

    private static <E> @Nullable CraftingDisplaySpec buildSummary(
            String templateId,
            List<E> entries,
            @Nullable ResourceLocation requiredSummaryId,
            Map<SlotMatcher.Tool, SlotSpec> toolCache,
            Map<TagKey<Item>, List<ItemStack>> tagPreviewCache,
            EntryAdapter<E> adapter) {
        if (entries.isEmpty()) {
            return null;
        }
        E first = entries.get(0);
        List<SlotMatcher> firstSlots = adapter.slots(first);
        int slotCount = firstSlots.size();
        boolean[] varying = new boolean[slotCount];
        for (E entry : entries) {
            List<SlotMatcher> entrySlots = adapter.slots(entry);
            for (int slot = 0; slot < slotCount; slot++) {
                if (!Objects.equals(firstSlots.get(slot), entrySlots.get(slot))) {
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
                var indexStacks = collectIndexStacks(entries, slot, tagPreviewCache, adapter);
                if (indexStacks.isEmpty()) return null;
                compact.add(new SlotSpec.Cycled(cycleIndex[slot], indexStacks, false));
            } else {
                SlotMatcher matcher = firstSlots.get(slot);
                SlotSpec converted = toSlotSpec(matcher, toolCache, tagPreviewCache, adapter);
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
            for (E entry : entries) {
                List<SlotMatcher> entrySlots = adapter.slots(entry);
                var frameInputs = new ArrayList<ItemStack>(cycledSlots);
                boolean frameValid = true;
                for (int slot = 0; slot < slotCount; slot++) {
                    if (!varying[slot]) continue;
                    ItemStack rep = representativeStack(entrySlots.get(slot), tagPreviewCache);
                    if (rep.isEmpty()) {
                        frameValid = false;
                        break;
                    }
                    frameInputs.add(rep);
                }
                ItemStack rawOut = adapter.output(entry);
                if (!frameValid || rawOut.isEmpty()) continue;
                ItemStack out = rawOut.copy();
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
            for (E entry : entries) {
                ItemStack rawOut = adapter.output(entry);
                if (!rawOut.isEmpty() && seenOutputs.add(rawOut.getItem())) {
                    indexOutputs.add(rawOut.copy());
                }
            }
        }

        boolean shapeless = adapter.shapeless(first);
        GridShape shape = shapeless
                ? GridShape.shapeless(slotCount)
                : GridShape.shaped(adapter.width(first), adapter.height(first));
        List<SlotSpec> inputs = shapeless
                ? List.copyOf(compact)
                : GridShape.toNineGrid(adapter.width(first), adapter.height(first), compact, SlotSpec.EMPTY);

        ItemStack leadOutput = cycle instanceof CycleSpec.CorrelatedFrames correlated
                ? correlated.frames().get(0).output()
                : adapter.output(first).copy();
        return new CraftingDisplaySpec(
                adapter.summaryId(templateId),
                adapter.familyId(),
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

    private static <E> SlotSpec toSlotSpec(
            SlotMatcher matcher,
            Map<SlotMatcher.Tool, SlotSpec> toolCache,
            Map<TagKey<Item>, List<ItemStack>> tagPreviewCache,
            EntryAdapter<E> adapter) {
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
                    tool, key -> ToolFamilySupport.slotFromIngredient(adapter.toolIngredient(key), true));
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
        if (!bound.isEmpty() || Mc.itemTagsBound()) {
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

    private static <E> List<ItemStack> collectIndexStacks(
            List<E> entries, int slot, Map<TagKey<Item>, List<ItemStack>> tagPreviewCache, EntryAdapter<E> adapter) {
        var seen = new LinkedHashSet<Item>();
        var stacks = new ArrayList<ItemStack>();
        for (E entry : entries) {
            SlotMatcher matcher = adapter.slots(entry).get(slot);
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

    private static <E> void collectMatchingItems(
            SlotMatcher matcher,
            Map<SlotMatcher.Tool, SlotSpec> toolCache,
            Map<TagKey<Item>, List<ItemStack>> tagPreviewCache,
            EntryAdapter<E> adapter,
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
            SlotSpec spec = toSlotSpec(tool, toolCache, tagPreviewCache, adapter);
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

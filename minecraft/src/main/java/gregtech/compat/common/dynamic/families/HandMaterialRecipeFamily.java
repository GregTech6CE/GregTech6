package gregtech.compat.common.dynamic.families;

import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.compat.common.ViewerCandidates;
import gregtech.compat.common.dynamic.CraftingDisplaySpec;
import gregtech.compat.common.dynamic.CycleSpec;
import gregtech.compat.common.dynamic.DynamicRecipeFamily;
import gregtech.compat.common.dynamic.FocusQuery;
import gregtech.compat.common.dynamic.GridShape;
import gregtech.compat.common.dynamic.RemainderSpec;
import gregtech.compat.common.dynamic.SlotSpec;
import gregtech.compat.common.dynamic.TransferPolicy;
import gregtech.content.item.ElectricToolItem;
import gregtech.content.recipe.HandMaterialRules;
import gregtech.content.recipe.HandMaterialRules.Entry;
import gregtech.content.recipe.HandMaterialRules.SlotMatcher;
import gregtech.engine.material.ItemMaterialForms;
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
import net.minecraft.resources.ResourceLocation;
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
public final class HandMaterialRecipeFamily implements DynamicRecipeFamily {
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
        var specs = new ArrayList<CraftingDisplaySpec>(matches.size());
        var seen = new HashSet<ResourceLocation>(matches.size());
        for (Entry entry : matches) {
            CraftingDisplaySpec spec = exactSpec(entry, backing, toolCache);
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
        var toolCache = new HashMap<SlotMatcher.Tool, SlotSpec>();
        var exact = new ArrayList<CraftingDisplaySpec>();
        var summaries = new ArrayList<CraftingDisplaySpec>();
        var seen = new HashSet<ResourceLocation>(hits.size());

        boolean checkStack = focus.isDamaged() || ItemMaterialForms.dynamic(focusItem);
        for (GroupHit hit : hits) {
            if (checkStack) {
                hit = recheck(hit, index, focus);
                if (hit == null) continue;
            }
            if (hit instanceof GroupHit.Exact exactHit) {
                CraftingDisplaySpec spec = exactSpec(exactHit.entry(), backing, toolCache);
                if (spec != null) {
                    spec = ToolFamilySupport.pinFocusedSlot(spec, focus);
                    if (seen.add(spec.id())) exact.add(spec);
                }
            } else if (hit instanceof GroupHit.FullSummary full) {
                CraftingDisplaySpec base = index.summaries().get(full.templateId());
                if (base != null) {
                    CraftingDisplaySpec pinned = ToolFamilySupport.pinFocusedSlot(base, focus)
                            .withRequiredStaticSummaryId(summaryId(full.templateId()));
                    if (seen.add(pinned.id())) summaries.add(pinned);
                }
            } else if (hit instanceof GroupHit.SubsetSummary subset) {
                CraftingDisplaySpec sub =
                        buildSummary(subset.templateId(), subset.entries(), summaryId(subset.templateId()), toolCache);
                if (sub != null) {
                    sub = ToolFamilySupport.pinFocusedSlot(sub, focus);
                    if (seen.add(sub.id())) summaries.add(sub);
                }
            }
        }

        exact.addAll(summaries);
        return LookupResult.exact(exact);
    }

    /** An Item narrows the focus index; a damaged or dynamic stack must still match a real slot. */
    private static @Nullable GroupHit recheck(GroupHit hit, ViewerIndex index, ItemStack focus) {
        if (hit instanceof GroupHit.Exact exact)
            return HandMaterialRules.acceptsInput(exact.entry(), focus) ? hit : null;
        String template;
        List<Entry> entries;
        if (hit instanceof GroupHit.FullSummary full) {
            template = full.templateId();
            entries = index.templateSnapshot().get(template);
        } else {
            var subset = (GroupHit.SubsetSummary) hit;
            template = subset.templateId();
            entries = subset.entries();
        }
        var allowed = entries.stream()
                .filter(entry -> HandMaterialRules.acceptsInput(entry, focus))
                .toList();
        if (allowed.isEmpty()) return null;
        if (allowed.size() == entries.size()) return hit;
        if (allowed.size() == 1) return new GroupHit.Exact(allowed.get(0));
        return new GroupHit.SubsetSummary(template, allowed);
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
        var summaries = new LinkedHashMap<String, CraftingDisplaySpec>(byTemplate.size());
        var byInputMutable = new HashMap<Item, List<GroupHit>>();
        var entryItems = new HashSet<Item>();

        for (var group : byTemplate.entrySet()) {
            String templateId = group.getKey();
            List<Entry> entries = group.getValue();
            if (entries.isEmpty()) continue;

            CraftingDisplaySpec summary = buildSummary(templateId, entries, null, toolCache);
            if (summary != null) {
                summaries.put(templateId, summary);
            }

            var perGroup = new LinkedHashMap<Item, List<Entry>>();
            for (Entry entry : entries) {
                entryItems.clear();
                for (SlotMatcher slot : entry.slots()) {
                    collectMatchingItems(slot, toolCache, entryItems);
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
            Entry entry, CraftingRecipe backing, Map<SlotMatcher.Tool, SlotSpec> toolCache) {
        if (entry.output().isEmpty()) {
            return null;
        }
        var compact = new ArrayList<SlotSpec>(entry.slots().size());
        boolean anyNonEmpty = false;
        boolean displayOnly = false;
        for (SlotMatcher matcher : entry.slots()) {
            SlotSpec slot = toSlotSpec(matcher, toolCache);
            if (slot.isEmpty() && !(matcher instanceof SlotMatcher.Empty)) {
                return null;
            }
            if (!slot.isEmpty()) anyNonEmpty = true;
            if (matcher instanceof SlotMatcher.Choice choice && choice.displayOnly()) displayOnly = true;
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
                ToolFamilySupport.syntheticId("hand_material/" + entry.path()),
                FAMILY_ID,
                shape,
                inputs,
                entry.output().copy(),
                List.of(),
                displayOnly ? TransferPolicy.DISPLAY_ONLY : TransferPolicy.FULL_CRAFTING_AND_PATTERN,
                false,
                true,
                null,
                entry.hasToolSlot() ? RemainderSpec.ofBacking(backing) : null,
                summaryId(entry.templateId()));
    }

    private static @Nullable CraftingDisplaySpec buildSummary(
            String templateId,
            List<Entry> entries,
            @Nullable ResourceLocation requiredSummaryId,
            Map<SlotMatcher.Tool, SlotSpec> toolCache) {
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
                var indexStacks = collectIndexStacks(entries, slot);
                if (indexStacks.isEmpty()) return null;
                compact.add(new SlotSpec.Cycled(cycleIndex[slot], indexStacks, false));
            } else {
                SlotMatcher matcher = first.slots().get(slot);
                SlotSpec converted = toSlotSpec(matcher, toolCache);
                if (converted.isEmpty() && !(matcher instanceof SlotMatcher.Empty)) {
                    return null;
                }
                compact.add(converted);
            }
        }

        CycleSpec cycle = null;
        var indexOutputs = new ArrayList<ItemStack>();
        if (cycling) {
            var frames = new ArrayList<CycleSpec.CorrelatedFrames.Frame>(entries.size());
            for (Entry entry : entries) {
                var frameInputs = new ArrayList<ItemStack>(cycledSlots);
                boolean frameValid = true;
                for (int slot = 0; slot < slotCount; slot++) {
                    if (!varying[slot]) continue;
                    ItemStack rep = representativeStack(entry.slots().get(slot));
                    if (rep.isEmpty()) {
                        frameValid = false;
                        break;
                    }
                    frameInputs.add(rep);
                }
                if (!frameValid || entry.output().isEmpty()) continue;
                ItemStack out = entry.output().copy();
                frames.add(new CycleSpec.CorrelatedFrames.Frame(frameInputs, out));
                indexOutputs.add(out.copy());
            }
            if (frames.isEmpty()) {
                return null;
            }
            cycle = new CycleSpec.CorrelatedFrames(frames);
        } else {
            for (Entry entry : entries) {
                if (!entry.output().isEmpty()) indexOutputs.add(entry.output().copy());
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
                ViewerCandidates.distinct(indexOutputs),
                TransferPolicy.DISPLAY_ONLY,
                false,
                true,
                cycle,
                null,
                requiredSummaryId);
    }

    private static SlotSpec toSlotSpec(SlotMatcher matcher, Map<SlotMatcher.Tool, SlotSpec> toolCache) {
        if (matcher instanceof SlotMatcher.Empty) {
            return SlotSpec.EMPTY;
        }
        if (matcher instanceof SlotMatcher.ExactItem exact) {
            return exact.item() == Items.AIR ? SlotSpec.EMPTY : SlotSpec.Exact.of(new ItemStack(exact.item()));
        }
        if (matcher instanceof SlotMatcher.Choice choice) {
            if (choice.candidates().isEmpty()) return SlotSpec.EMPTY;
            var previews = choice.candidates().stream().map(ItemStack::new).toList();
            return choice.tag() == null
                    ? new SlotSpec.Candidates(previews, false)
                    : new SlotSpec.Tag(choice.tag(), previews, false);
        }
        if (matcher instanceof SlotMatcher.Tool tool) {
            return toolCache.computeIfAbsent(
                    tool, key -> ToolFamilySupport.slotFromIngredient(HandMaterialRules.toolIngredient(key), true));
        }
        return SlotSpec.EMPTY;
    }

    private static ItemStack representativeStack(SlotMatcher matcher) {
        if (matcher instanceof SlotMatcher.ExactItem exact) {
            return exact.item() == Items.AIR ? ItemStack.EMPTY : new ItemStack(exact.item());
        }
        if (matcher instanceof SlotMatcher.Choice choice && !choice.candidates().isEmpty()) {
            var item = choice.representative();
            return new ItemStack(
                    item != null && choice.candidates().contains(item)
                            ? item
                            : choice.candidates().get(0));
        }
        return ItemStack.EMPTY;
    }

    private static List<ItemStack> collectIndexStacks(List<Entry> entries, int slot) {
        var items = new LinkedHashSet<Item>();
        for (Entry entry : entries) {
            SlotMatcher matcher = entry.slots().get(slot);
            if (matcher instanceof SlotMatcher.ExactItem exact) {
                if (exact.item() != Items.AIR) items.add(exact.item());
            } else if (matcher instanceof SlotMatcher.Choice choice) {
                items.addAll(choice.candidates());
            }
        }
        return items.stream().map(ItemStack::new).toList();
    }

    private static void collectMatchingItems(
            SlotMatcher matcher, Map<SlotMatcher.Tool, SlotSpec> toolCache, HashSet<Item> out) {
        if (matcher instanceof SlotMatcher.ExactItem exact) {
            if (exact.item() != Items.AIR) out.add(exact.item());
            return;
        }
        if (matcher instanceof SlotMatcher.Choice choice) {
            out.addAll(choice.candidates());
            return;
        }
        if (matcher instanceof SlotMatcher.Tool tool) {
            SlotSpec spec = toSlotSpec(tool, toolCache);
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

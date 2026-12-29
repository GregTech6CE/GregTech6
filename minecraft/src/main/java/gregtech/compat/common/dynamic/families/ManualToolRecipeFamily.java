package gregtech.compat.common.dynamic.families;

import gregtech.api.material.GTMaterial;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.compat.common.MaterialAtlas;
import gregtech.compat.common.dynamic.CraftingDisplaySpec;
import gregtech.compat.common.dynamic.CycleSpec;
import gregtech.compat.common.dynamic.DynamicRecipeFamily;
import gregtech.compat.common.dynamic.FocusQuery;
import gregtech.compat.common.dynamic.GridShape;
import gregtech.compat.common.dynamic.RemainderSpec;
import gregtech.compat.common.dynamic.SlotSpec;
import gregtech.compat.common.dynamic.TransferPolicy;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.item.ElectricToolItem;
import gregtech.content.item.GTToolItem;
import gregtech.content.recipe.GTFlintAndTinderRecipe;
import gregtech.content.recipe.GTToolAssemblyRecipe;
import gregtech.content.recipe.GTToolCraftingRecipe;
import gregtech.content.recipe.GTToolHeadRecipe;
import gregtech.content.recipe.GTToolRecipes;
import gregtech.content.recipe.ToolAssemblyCatalog;
import gregtech.content.recipe.ToolAssemblyCatalog.ToolAssemblyInfo;
import gregtech.content.registry.GTItems;
import gregtech.engine.material.MaterialEquivalence;
import gregtech.engine.material.MaterialFormItem;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import org.jetbrains.annotations.Nullable;

/**
 * Manual tool crafting in the vanilla crafting category: tool heads, one-piece shaped tools,
 * flint and tinder, and the shapeless {@code head + handle} assemblies.
 *
 * <p>EMI registers one compact synchronized summary per tool pattern or assembly instead of one
 * row per material. Focusing a concrete head, tool, or material-specific input (including unified
 * vanilla items like gold/iron nuggets and ingots) resolves exact deterministic rows on demand,
 * shared by EMI and JEI. Focusing a shared input (handles, dyes, wool, flint in multi-material
 * patterns, or tool catalysts) resolves compact aggregated summaries per matching pattern group so
 * JEI keeps full reverse-lookup coverage without expanding thousands of rows.</p>
 */
public final class ManualToolRecipeFamily implements DynamicRecipeFamily {
    public static final String FAMILY_ID = "manual_tools";

    private static final int LOOKUP_CACHE_SIZE = 64;

    private enum Kind {
        ASSEMBLY,
        SHAPED,
        HEAD
    }

    private record SummaryKey(GTToolType type, Kind kind, int index) {}

    private record LookupKey(
            FocusQuery.Role role,
            Item item,
            @Nullable GTMaterial material,
            @Nullable Object dataKey) {}

    private sealed interface GroupHit permits GroupHit.Exact, GroupHit.FullSummary, GroupHit.SubsetSummary {
        record Exact(ToolAssemblyInfo row) implements GroupHit {}

        record FullSummary(SummaryKey key) implements GroupHit {}

        record SubsetSummary(SummaryKey key, List<ToolAssemblyInfo> rows) implements GroupHit {}
    }

    private record InputIndex(Map<SummaryKey, CraftingDisplaySpec> summaries, Map<Item, List<GroupHit>> byItem) {}

    private static volatile @Nullable Map<ResourceLocation, Class<? extends Recipe<?>>> nativeRecipeTypes;
    private static volatile @Nullable Set<MaterialPrefix> headPrefixes;

    private final Map<LookupKey, LookupResult> lookupCache = new LinkedHashMap<>(LOOKUP_CACHE_SIZE, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<LookupKey, LookupResult> eldest) {
            return size() > LOOKUP_CACHE_SIZE;
        }
    };

    /** Recipe manager the cached rows and input index were resolved against; held weakly across reloads. */
    private int cacheGeneration;

    private boolean cacheOwnerBound;
    private WeakReference<RecipeManager> cacheOwner = new WeakReference<>(null);
    private @Nullable InputIndex inputIndex;

    @Override
    public String familyId() {
        return FAMILY_ID;
    }

    @Override
    public boolean hidesNativeRecipe(ResourceLocation id, @Nullable RecipeManager manager) {
        return isNativeActive(id, manager);
    }

    @Override
    public void invalidateCache() {
        synchronized (lookupCache) {
            cacheGeneration++;
            lookupCache.clear();
            inputIndex = null;
            cacheOwnerBound = false;
            cacheOwner = new WeakReference<>(null);
        }
    }

    @Override
    public List<CraftingDisplaySpec> staticEmiSpecs(@Nullable RecipeManager manager) {
        return staticEmiSpecs(manager, ToolAssemblyCatalog.build());
    }

    /**
     * Builds compact static EMI summaries from a pre-built {@link ToolAssemblyCatalog} snapshot so
     * EMI reload does not construct the full catalog twice, and seeds the shared input index.
     */
    public List<CraftingDisplaySpec> staticEmiSpecs(
            @Nullable RecipeManager manager, List<ToolAssemblyInfo> assemblies) {
        InputIndex built = buildInputIndex(manager, assemblies);
        synchronized (lookupCache) {
            cacheGeneration++;
            lookupCache.clear();
            cacheOwnerBound = true;
            cacheOwner = new WeakReference<>(manager);
            inputIndex = built;
        }
        return List.copyOf(built.summaries().values());
    }

    private static InputIndex buildInputIndex(@Nullable RecipeManager manager, List<ToolAssemblyInfo> assemblies) {
        var groups = new LinkedHashMap<SummaryKey, List<ToolAssemblyInfo>>();
        for (var row : assemblies) {
            if (!isNativeActive(nativeIdOf(row), manager)) continue;
            groups.computeIfAbsent(keyOf(row), key -> new ArrayList<>()).add(row);
        }
        var summaries = new LinkedHashMap<SummaryKey, CraftingDisplaySpec>(groups.size());
        var byItemMutable = new HashMap<Item, List<GroupHit>>();
        var rowItems = new HashSet<Item>();
        for (var entry : groups.entrySet()) {
            SummaryKey key = entry.getKey();
            List<ToolAssemblyInfo> groupRows = entry.getValue();
            summaries.put(key, summary(key, groupRows));

            var perGroup = new LinkedHashMap<Item, List<ToolAssemblyInfo>>();
            for (var row : groupRows) {
                rowItems.clear();
                for (var options : row.inputs()) {
                    for (var stack : options) {
                        if (!stack.isEmpty()) rowItems.add(stack.getItem());
                    }
                }
                for (Item item : rowItems) {
                    perGroup.computeIfAbsent(item, ignored -> new ArrayList<>()).add(row);
                }
            }
            for (var itemEntry : perGroup.entrySet()) {
                List<ToolAssemblyInfo> matched = itemEntry.getValue();
                GroupHit hit;
                if (matched.size() == 1) {
                    hit = new GroupHit.Exact(matched.get(0));
                } else if (matched.size() == groupRows.size()) {
                    hit = new GroupHit.FullSummary(key);
                } else {
                    hit = new GroupHit.SubsetSummary(key, List.copyOf(matched));
                }
                byItemMutable
                        .computeIfAbsent(itemEntry.getKey(), ignored -> new ArrayList<>())
                        .add(hit);
            }
        }
        var frozenByItem = new HashMap<Item, List<GroupHit>>(byItemMutable.size());
        for (var entry : byItemMutable.entrySet()) {
            frozenByItem.put(entry.getKey(), List.copyOf(entry.getValue()));
        }
        return new InputIndex(Collections.unmodifiableMap(summaries), Map.copyOf(frozenByItem));
    }

    private InputIndex inputIndex(@Nullable RecipeManager manager) {
        int generation;
        synchronized (lookupCache) {
            if (isSameOwnerLocked(manager) && inputIndex != null) {
                return inputIndex;
            }
            generation = cacheGeneration;
        }
        InputIndex built = buildInputIndex(manager, ToolAssemblyCatalog.build());
        synchronized (lookupCache) {
            if (cacheGeneration != generation) {
                return built;
            }
            if (!isSameOwnerLocked(manager)) {
                cacheGeneration++;
                lookupCache.clear();
                cacheOwnerBound = true;
                cacheOwner = new WeakReference<>(manager);
                inputIndex = built;
                return built;
            }
            if (inputIndex == null) {
                inputIndex = built;
            }
            return inputIndex;
        }
    }

    private boolean isSameOwnerLocked(@Nullable RecipeManager manager) {
        return cacheOwnerBound && cacheOwner.get() == manager;
    }

    /** Returns {@code true} when {@code row}'s backing GT tool recipe is active in {@code manager}. */
    public static boolean isRowActive(ToolAssemblyInfo row, @Nullable RecipeManager manager) {
        return isNativeActive(nativeIdOf(row), manager);
    }

    private static SummaryKey keyOf(ToolAssemblyInfo row) {
        Kind kind = row.headAssembly() ? Kind.ASSEMBLY : row.producesHead() ? Kind.HEAD : Kind.SHAPED;
        return new SummaryKey(row.type(), kind, kind == Kind.ASSEMBLY ? 0 : row.patternIndex());
    }

    private static CraftingDisplaySpec summary(SummaryKey key, List<ToolAssemblyInfo> rows) {
        ToolAssemblyInfo first = rows.get(0);
        int slotCount = first.inputs().size();
        var members = new ArrayList<ToolAssemblyInfo>(rows.size());
        boolean[] varying = new boolean[slotCount];
        for (var row : rows) {
            if (row.inputs().size() != slotCount) continue;
            members.add(row);
            for (int slot = 0; slot < slotCount; slot++) {
                if (!sameFirstItem(first.inputs().get(slot), row.inputs().get(slot))) varying[slot] = true;
            }
        }
        int[] cycleIndex = new int[slotCount];
        int cycledSlots = 0;
        for (int slot = 0; slot < slotCount; slot++) cycleIndex[slot] = varying[slot] ? cycledSlots++ : -1;
        boolean cycling = members.size() > 1 && cycledSlots > 0;

        var readingOrder = new ArrayList<SlotSpec>(slotCount);
        for (int slot = 0; slot < slotCount; slot++) {
            readingOrder.add(
                    cycling && varying[slot]
                            ? new SlotSpec.Cycled(cycleIndex[slot], indexStacks(members, slot), false)
                            : ToolFamilySupport.slotOf(first.inputs().get(slot), false));
        }

        CycleSpec cycle = null;
        List<ItemStack> indexOutputs = List.of();
        if (cycling) {
            var frames = new ArrayList<CycleSpec.CorrelatedFrames.Frame>(members.size());
            var seenOutputItems = new LinkedHashSet<Item>();
            var outputs = new ArrayList<ItemStack>();
            for (var member : members) {
                var inputs = new ArrayList<ItemStack>(cycledSlots);
                for (int slot = 0; slot < slotCount; slot++) {
                    if (varying[slot])
                        inputs.add(member.inputs().get(slot).get(0).copy());
                }
                ItemStack out = member.output();
                frames.add(new CycleSpec.CorrelatedFrames.Frame(inputs, out.copy()));
                if (!out.isEmpty() && seenOutputItems.add(out.getItem())) {
                    outputs.add(out.copy());
                }
            }
            cycle = new CycleSpec.CorrelatedFrames(frames);
            indexOutputs = outputs;
        }
        ResourceLocation id = ToolFamilySupport.syntheticId("tool_summary/"
                + key.type().id()
                + "/"
                + key.kind().name().toLowerCase(Locale.ROOT)
                + "/"
                + key.index());
        return new CraftingDisplaySpec(
                id,
                FAMILY_ID,
                shapeOf(first),
                layout(first, readingOrder),
                first.output().copy(),
                indexOutputs,
                TransferPolicy.DISPLAY_ONLY,
                false,
                true,
                cycle,
                null);
    }

    private static boolean sameFirstItem(List<ItemStack> a, List<ItemStack> b) {
        if (a.isEmpty() || b.isEmpty()) return true;
        return a.get(0).getItem() == b.get(0).getItem();
    }

    /** Distinct stacks one cycled slot shows across the rows, so the slot stays indexable without focus hooks. */
    private static List<ItemStack> indexStacks(List<ToolAssemblyInfo> rows, int slot) {
        var seen = new LinkedHashSet<Item>();
        var stacks = new ArrayList<ItemStack>();
        for (var row : rows) {
            var options = row.inputs().get(slot);
            if (options.isEmpty()) continue;
            ItemStack stack = options.get(0);
            if (!stack.isEmpty() && seen.add(stack.getItem())) stacks.add(stack.copy());
        }
        return stacks;
    }

    @Override
    public LookupResult lookup(FocusQuery query, @Nullable RecipeManager manager) {
        ItemStack focus = ToolFamilySupport.singleItemFocus(query);
        if (focus == null) return LookupResult.EMPTY;
        return query.isOutput() ? lookupOutput(focus, manager) : lookupInput(focus, manager);
    }

    private LookupResult lookupOutput(ItemStack focus, @Nullable RecipeManager manager) {
        GTMaterial material;
        if (focus.getItem() instanceof GTToolItem) {
            material = GTToolHelper.getHead(focus);
        } else if (focus.getItem() instanceof MaterialFormItem form) {
            if (!headPrefixes().contains(form.getPrefix())) return LookupResult.EMPTY;
            material = form.getMaterial();
        } else {
            return LookupResult.EMPTY;
        }
        if (material == null || !material.isValid()) return LookupResult.EMPTY;
        GTMaterial body = material.resolve();
        var key = new LookupKey(FocusQuery.Role.OUTPUT, focus.getItem(), body, null);
        return cached(key, manager, () -> LookupResult.exact(resolveExactOutput(focus.getItem(), body, manager)));
    }

    private LookupResult lookupInput(ItemStack focus, @Nullable RecipeManager manager) {
        // Empty/unpowered electric tools cannot act as crafting catalysts for manual tools.
        if (focus.getItem() instanceof ElectricToolItem electric && !electric.isPoweredUsable(focus)) {
            return LookupResult.EMPTY;
        }
        InputIndex index = inputIndex(manager);
        Item resolvedItem = resolveIndexedItem(focus, index);
        if (resolvedItem == null) return LookupResult.EMPTY;
        List<GroupHit> hits = index.byItem().get(resolvedItem);
        if (hits == null || hits.isEmpty()) return LookupResult.EMPTY;
        ItemStack effectiveFocus = resolvedItem == focus.getItem() ? focus : new ItemStack(resolvedItem);
        var key =
                new LookupKey(FocusQuery.Role.INPUT, resolvedItem, null, ToolFamilySupport.pinCacheKey(effectiveFocus));
        return cached(key, manager, () -> buildInputResult(effectiveFocus, hits, index, manager));
    }

    private static @Nullable Item resolveIndexedItem(ItemStack focus, InputIndex index) {
        Item item = focus.getItem();
        if (index.byItem().containsKey(item)) {
            return item;
        }
        var form = MaterialEquivalence.form(focus);
        if (form == null) {
            return null;
        }
        ItemStack canonical = GTItems.getStack(form.prefix(), form.material(), 1);
        if (!canonical.isEmpty() && index.byItem().containsKey(canonical.getItem())) {
            return canonical.getItem();
        }
        ItemStack registered = GTItems.getCreativeStack(form.prefix(), form.material());
        if (!registered.isEmpty() && index.byItem().containsKey(registered.getItem())) {
            return registered.getItem();
        }
        return null;
    }

    private static LookupResult buildInputResult(
            ItemStack focusStack, List<GroupHit> hits, InputIndex index, @Nullable RecipeManager manager) {
        var exact = new ArrayList<CraftingDisplaySpec>();
        var summaries = new ArrayList<CraftingDisplaySpec>();
        var seen = new HashSet<ResourceLocation>();
        boolean replaceSummaries = false;
        for (var hit : hits) {
            if (hit instanceof GroupHit.Exact exactHit) {
                replaceSummaries = true;
                var spec = ToolFamilySupport.pinFocusedSlot(exactSpec(exactHit.row(), manager), focusStack);
                if (seen.add(spec.id())) exact.add(spec);
            } else if (hit instanceof GroupHit.FullSummary full) {
                var base = index.summaries().get(full.key());
                if (base != null) {
                    var pinned = ToolFamilySupport.pinFocusedSlot(base, focusStack);
                    if (pinned != base) replaceSummaries = true;
                    if (seen.add(pinned.id())) summaries.add(pinned);
                }
            } else if (hit instanceof GroupHit.SubsetSummary subset) {
                replaceSummaries = true;
                var spec = ToolFamilySupport.pinFocusedSlot(summary(subset.key(), subset.rows()), focusStack);
                if (seen.add(spec.id())) summaries.add(spec);
            }
        }
        if (replaceSummaries) {
            exact.addAll(summaries);
            return exact.isEmpty() ? LookupResult.EMPTY : new LookupResult(List.copyOf(exact), true);
        }
        return LookupResult.append(List.copyOf(summaries));
    }

    private LookupResult cached(
            LookupKey key, @Nullable RecipeManager manager, java.util.function.Supplier<LookupResult> loader) {
        LookupResult result;
        int generation;
        synchronized (lookupCache) {
            if (!isSameOwnerLocked(manager)) {
                cacheGeneration++;
                lookupCache.clear();
                inputIndex = null;
                cacheOwnerBound = true;
                cacheOwner = new WeakReference<>(manager);
            }
            generation = cacheGeneration;
            result = lookupCache.get(key);
        }
        if (result == null) {
            result = loader.get();
            synchronized (lookupCache) {
                if (cacheGeneration == generation && isSameOwnerLocked(manager)) {
                    lookupCache.put(key, result);
                }
            }
        }
        return result;
    }

    private static List<CraftingDisplaySpec> resolveExactOutput(
            Item focus, GTMaterial body, @Nullable RecipeManager manager) {
        var specs = new ArrayList<CraftingDisplaySpec>();
        var seen = new HashSet<ResourceLocation>();
        for (var row : ToolAssemblyCatalog.build(candidate -> candidate.resolve() == body)) {
            if (!isNativeActive(nativeIdOf(row), manager)) continue;
            if (row.output().getItem() != focus) continue;
            var spec = exactSpec(row, manager);
            if (seen.add(spec.id())) specs.add(spec);
        }
        return List.copyOf(specs);
    }

    /** One deterministic row: a transient vanilla recipe can back it for transfer and pattern encoding. */
    private static CraftingDisplaySpec exactSpec(ToolAssemblyInfo info, @Nullable RecipeManager manager) {
        var pattern = info.pattern();
        boolean shaped = !info.headAssembly() && pattern != null;
        var readingOrder = new ArrayList<SlotSpec>(info.inputs().size());
        int slot = 0;
        if (shaped) {
            for (int y = 0; y < pattern.height(); y++) {
                for (int x = 0; x < pattern.width(); x++) {
                    char letter = pattern.at(x, y);
                    if (letter == ' ') continue;
                    readingOrder.add(ToolFamilySupport.slotOf(
                            info.inputs().get(slot++), pattern.tools().containsKey(letter)));
                }
            }
        } else {
            for (var options : info.inputs()) readingOrder.add(ToolFamilySupport.slotOf(options, false));
        }
        return new CraftingDisplaySpec(
                MaterialAtlas.toolId(info),
                FAMILY_ID,
                shapeOf(info),
                layout(info, readingOrder),
                info.output().copy(),
                List.of(),
                TransferPolicy.FULL_CRAFTING_AND_PATTERN,
                false,
                true,
                null,
                remainderOf(info, manager));
    }

    private static @Nullable RemainderSpec remainderOf(ToolAssemblyInfo info, @Nullable RecipeManager manager) {
        var pattern = info.pattern();
        if (manager == null
                || info.headAssembly()
                || pattern == null
                || pattern.tools().isEmpty()) return null;
        return RecipeLookupCompat.byKey(manager, nativeIdOf(info)) instanceof CraftingRecipe recipe
                ? RemainderSpec.ofBacking(recipe)
                : null;
    }

    private static GridShape shapeOf(ToolAssemblyInfo info) {
        var pattern = info.pattern();
        if (info.headAssembly() || pattern == null)
            return GridShape.shapeless(info.inputs().size());
        return GridShape.shaped(pattern.width(), pattern.height());
    }

    /** Spreads reading-order slots over the nine-cell row-major grid shaped rows require. */
    private static List<SlotSpec> layout(ToolAssemblyInfo info, List<SlotSpec> readingOrder) {
        var pattern = info.pattern();
        if (info.headAssembly() || pattern == null) return List.copyOf(readingOrder);
        var grid = ToolFamilySupport.nineGrid();
        int slot = 0;
        for (int y = 0; y < pattern.height(); y++) {
            for (int x = 0; x < pattern.width(); x++) {
                if (pattern.at(x, y) == ' ') continue;
                grid.set(y * 3 + x, readingOrder.get(slot++));
            }
        }
        return List.copyOf(grid);
    }

    private static ResourceLocation nativeIdOf(ToolAssemblyInfo info) {
        if (info.headAssembly()) {
            return Mc.gregtechId("tools/" + info.type().id() + "_assembly");
        }
        return Mc.gregtechId(
                nativePath(info.producesHead() ? "tool_heads/" : "tools/", info.type(), info.patternIndex()));
    }

    private static String nativePath(String directory, GTToolType type, int patternIndex) {
        return directory + type.id() + (patternIndex == 0 ? "" : "_" + patternIndex);
    }

    private static boolean isNativeActive(ResourceLocation id, @Nullable RecipeManager manager) {
        Class<? extends Recipe<?>> expected = nativeRecipeTypes().get(id);
        if (expected == null) return false;
        if (manager == null) return true;
        return expected.isInstance(RecipeLookupCompat.byKey(manager, id));
    }

    private static Map<ResourceLocation, Class<? extends Recipe<?>>> nativeRecipeTypes() {
        var types = nativeRecipeTypes;
        if (types == null) {
            var collected = new HashMap<ResourceLocation, Class<? extends Recipe<?>>>();
            for (GTToolType type : GTToolType.values()) {
                int shaped = GTToolRecipes.shaped(type).size();
                Class<? extends Recipe<?>> shapedClass =
                        type == GTToolType.FLINT_AND_TINDER ? GTFlintAndTinderRecipe.class : GTToolCraftingRecipe.class;
                for (int i = 0; i < shaped; i++) {
                    collected.put(Mc.gregtechId(nativePath("tools/", type, i)), shapedClass);
                }
                if (GTToolRecipes.isHeadAssembly(type)) {
                    collected.put(Mc.gregtechId("tools/" + type.id() + "_assembly"), GTToolAssemblyRecipe.class);
                }
                int heads = GTToolRecipes.heads(type).size();
                for (int i = 0; i < heads; i++) {
                    collected.put(Mc.gregtechId(nativePath("tool_heads/", type, i)), GTToolHeadRecipe.class);
                }
            }
            nativeRecipeTypes = types = Map.copyOf(collected);
        }
        return types;
    }

    private static Set<MaterialPrefix> headPrefixes() {
        var prefixes = headPrefixes;
        if (prefixes == null) {
            var collected = new HashSet<MaterialPrefix>();
            for (GTToolType type : GTToolType.values()) {
                if (GTToolRecipes.heads(type).isEmpty()) continue;
                var prefix = GTToolRecipes.headPrefix(type);
                if (prefix != null) collected.add(prefix);
            }
            headPrefixes = prefixes = Set.copyOf(collected);
        }
        return prefixes;
    }
}

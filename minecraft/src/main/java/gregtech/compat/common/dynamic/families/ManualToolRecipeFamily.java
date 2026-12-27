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
import gregtech.content.item.GTToolItem;
import gregtech.content.recipe.GTFlintAndTinderRecipe;
import gregtech.content.recipe.GTToolAssemblyRecipe;
import gregtech.content.recipe.GTToolCraftingRecipe;
import gregtech.content.recipe.GTToolHeadRecipe;
import gregtech.content.recipe.GTToolRecipes;
import gregtech.content.recipe.ToolAssemblyCatalog;
import gregtech.content.recipe.ToolAssemblyCatalog.ToolAssemblyInfo;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.MaterialFormItem;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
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
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import org.jetbrains.annotations.Nullable;

/**
 * Manual tool crafting in the vanilla crafting category: tool heads, one-piece shaped tools,
 * flint and tinder, and the shapeless {@code head + handle} assemblies.
 *
 * <p>EMI registers one compact synchronized summary per tool pattern or assembly instead of one
 * row per material. Focusing a concrete head, tool, material form, or flint resolves exact
 * deterministic rows on demand, shared by EMI and JEI. Focusing a generic catalyst (hammer, file,
 * saw) or a handle shared by hundreds of tools resolves nothing so the summaries stay the only
 * answer.</p>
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
            FocusQuery.Role role, Item item, @Nullable GTMaterial material) {}

    private static volatile @Nullable Map<ResourceLocation, Class<? extends Recipe<?>>> nativeRecipeTypes;
    private static volatile @Nullable Set<MaterialPrefix> headPrefixes;

    private final Map<LookupKey, List<CraftingDisplaySpec>> lookupCache =
            new LinkedHashMap<>(LOOKUP_CACHE_SIZE, 0.75F, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<LookupKey, List<CraftingDisplaySpec>> eldest) {
                    return size() > LOOKUP_CACHE_SIZE;
                }
            };

    /** Recipe manager the cached rows were resolved against; held weakly so reloads can release it. */
    private WeakReference<RecipeManager> cacheOwner = new WeakReference<>(null);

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
            lookupCache.clear();
            cacheOwner = new WeakReference<>(null);
        }
    }

    @Override
    public List<CraftingDisplaySpec> staticEmiSpecs(@Nullable RecipeManager manager) {
        return staticEmiSpecs(manager, ToolAssemblyCatalog.build());
    }

    /**
     * Builds compact static EMI summaries from a pre-built {@link ToolAssemblyCatalog} snapshot so
     * EMI reload does not construct the full catalog twice.
     */
    public List<CraftingDisplaySpec> staticEmiSpecs(
            @Nullable RecipeManager manager, List<ToolAssemblyInfo> assemblies) {
        synchronized (lookupCache) {
            lookupCache.clear();
            cacheOwner = new WeakReference<>(manager);
        }
        var groups = new LinkedHashMap<SummaryKey, List<ToolAssemblyInfo>>();
        for (var row : assemblies) {
            if (!isNativeActive(nativeIdOf(row), manager)) continue;
            groups.computeIfAbsent(keyOf(row), key -> new ArrayList<>()).add(row);
        }
        var specs = new ArrayList<CraftingDisplaySpec>(groups.size());
        for (var group : groups.entrySet()) {
            specs.add(summary(group.getKey(), group.getValue()));
        }
        return List.copyOf(specs);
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
        return exact(FocusQuery.Role.OUTPUT, focus, material, manager);
    }

    private LookupResult lookupInput(ItemStack focus, @Nullable RecipeManager manager) {
        if (focus.is(Items.FLINT)) {
            return lookupFlintUses(manager);
        }
        // Specific tools are only ever catalysts; their rows live on the summaries.
        if (!(focus.getItem() instanceof MaterialFormItem form)) return LookupResult.EMPTY;
        return exact(FocusQuery.Role.INPUT, focus, form.getMaterial(), manager);
    }

    private LookupResult lookupFlintUses(@Nullable RecipeManager manager) {
        var key = new LookupKey(FocusQuery.Role.INPUT, Items.FLINT, GTMaterialRegistry.get("Flint"));
        List<CraftingDisplaySpec> specs = cached(key, manager, () -> {
            ResourceLocation flintRecipeId = Mc.gregtechId("tools/" + GTToolType.FLINT_AND_TINDER.id());
            if (!isNativeActive(flintRecipeId, manager)) return List.of();
            var resolved = new ArrayList<CraftingDisplaySpec>();
            var seen = new HashSet<ResourceLocation>();
            for (var row : ToolAssemblyCatalog.flintAndTinder()) {
                var spec = exactSpec(row, manager);
                if (seen.add(spec.id())) resolved.add(spec);
            }
            return List.copyOf(resolved);
        });
        return LookupResult.exact(specs);
    }

    private LookupResult exact(
            FocusQuery.Role role, ItemStack focus, @Nullable GTMaterial material, @Nullable RecipeManager manager) {
        if (material == null || !material.isValid()) return LookupResult.EMPTY;
        GTMaterial body = material.resolve();
        var key = new LookupKey(role, focus.getItem(), body);
        List<CraftingDisplaySpec> specs =
                cached(key, manager, () -> resolveExact(role, focus.getItem(), body, manager));
        return LookupResult.exact(specs);
    }

    private List<CraftingDisplaySpec> cached(
            LookupKey key,
            @Nullable RecipeManager manager,
            java.util.function.Supplier<List<CraftingDisplaySpec>> loader) {
        List<CraftingDisplaySpec> specs;
        synchronized (lookupCache) {
            if (cacheOwner.get() != manager) {
                lookupCache.clear();
                cacheOwner = new WeakReference<>(manager);
            }
            specs = lookupCache.get(key);
        }
        if (specs == null) {
            specs = loader.get();
            synchronized (lookupCache) {
                if (cacheOwner.get() == manager) lookupCache.put(key, specs);
            }
        }
        return specs;
    }

    private static List<CraftingDisplaySpec> resolveExact(
            FocusQuery.Role role, Item focus, GTMaterial body, @Nullable RecipeManager manager) {
        var specs = new ArrayList<CraftingDisplaySpec>();
        var seen = new HashSet<ResourceLocation>();
        for (var row : ToolAssemblyCatalog.build(candidate -> candidate.resolve() == body)) {
            if (!isNativeActive(nativeIdOf(row), manager)) continue;
            boolean matches = role == FocusQuery.Role.OUTPUT ? row.output().getItem() == focus : usesItem(row, focus);
            if (!matches) continue;
            var spec = exactSpec(row, manager);
            if (seen.add(spec.id())) specs.add(spec);
        }
        return List.copyOf(specs);
    }

    private static boolean usesItem(ToolAssemblyInfo row, Item item) {
        for (var options : row.inputs()) {
            for (var stack : options) {
                if (stack.getItem() == item) return true;
            }
        }
        return false;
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

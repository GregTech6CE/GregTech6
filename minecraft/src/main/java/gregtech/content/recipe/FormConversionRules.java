package gregtech.content.recipe;

import gregtech.api.material.GTMaterial;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.recipe.CraftingGridView;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.recipe.OriginalFormConversions.Conversion;
import gregtech.content.registry.GTBlocks;
import gregtech.content.registry.GTItems;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.ItemMaterialForm;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.material.ItemMaterialRegistry;
import gregtech.engine.prefix.BlockMaterialPrefix;
import gregtech.engine.prefix.BlockPrefixRegistry;
import gregtech.engine.prefix.PrefixRegistry;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.core.NonNullList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeManager;
import org.jetbrains.annotations.Nullable;

/**
 * Single source of truth for crafting-grid material form conversions ({@code 1ToY}, {@code XToY},
 * and standard/dense ore to raw ore).
 *
 * <p>Shared by the dynamic {@link FormConversionCraftingRecipe}, EMI/JEI deterministic displays,
 * {@link ShapelessRecipeTooltipIndex}, and {@code MaterialAtlas}. All rule-level filtering runs
 * through this catalog so backend crafting and viewer displays stay synchronized.</p>
 */
public final class FormConversionRules {
    public static final ResourceLocation RECIPE_ID = Mc.gregtechId("form_conversion");

    /** Optional rule-level filter hook bound to the shared catalog snapshot. */
    @FunctionalInterface
    public interface RuleFilter {
        boolean test(String inputPrefix, String outputPrefix, String materialName, int inputCount);
    }

    /** One compiled rule definition from {@link OriginalFormConversions} or the ore prefix sets. */
    public record Rule(Conversion conversion, FormConversionSelector selector, boolean oreRule) {}

    /** One concrete, deterministic material-form conversion entry for viewers and indexes. */
    public record Entry(
            ResourceLocation id,
            Conversion conversion,
            GTMaterial material,
            ItemMaterialForm inputForm,
            FormConversionSelector selector,
            ItemStack representativeInput,
            ItemStack output) {}

    private record EntrySnapshot(
            Object compositionState,
            Map<ItemMaterialForm, List<Item>> aliases,
            long filterRevision,
            List<Entry> entries) {}

    private static final List<Rule> ALL_RULES;
    private static final Map<String, List<Rule>> SINGLE_BY_INPUT;
    private static final Map<String, Map<Integer, Rule>> BATCH_BY_INPUT_AND_COUNT;
    private static final Map<String, List<Rule>> RULES_BY_INPUT;
    private static final Map<String, List<Rule>> RULES_BY_OUTPUT;
    private static final int BATCH_COUNT_MASK;

    private static final CopyOnWriteArrayList<RuleFilter> FILTERS = new CopyOnWriteArrayList<>();
    private static final AtomicLong FILTER_REVISION = new AtomicLong();
    private static volatile @Nullable EntrySnapshot cachedEntries;

    static {
        var all = new ArrayList<Rule>();
        for (Conversion conversion : OriginalFormConversions.FIXED) {
            all.add(new Rule(conversion, OriginalFormConversions.selector(conversion), false));
        }
        var standardOres = new ArrayList<>(ItemMaterialForm.STANDARD_ORES);
        Collections.sort(standardOres);
        for (String prefix : standardOres) {
            var conversion = new Conversion(prefix, 1, "oreRaw", 1, true);
            all.add(new Rule(conversion, OriginalFormConversions.selector(conversion), true));
        }
        var denseOres = new ArrayList<>(ItemMaterialForm.DENSE_ORES);
        Collections.sort(denseOres);
        for (String prefix : denseOres) {
            var conversion = new Conversion(prefix, 1, "oreRaw", 2, true);
            all.add(new Rule(conversion, OriginalFormConversions.selector(conversion), true));
        }
        ALL_RULES = List.copyOf(all);

        var singleByInput = new LinkedHashMap<String, List<Rule>>();
        var batchByInput = new LinkedHashMap<String, Map<Integer, Rule>>();
        var byInput = new LinkedHashMap<String, List<Rule>>();
        var byOutput = new LinkedHashMap<String, List<Rule>>();
        int mask = 0;
        for (Rule rule : ALL_RULES) {
            var conversion = rule.conversion();
            byInput.computeIfAbsent(conversion.input(), unused -> new ArrayList<>())
                    .add(rule);
            byOutput.computeIfAbsent(conversion.output(), unused -> new ArrayList<>())
                    .add(rule);
            if (conversion.single()) {
                singleByInput
                        .computeIfAbsent(conversion.input(), unused -> new ArrayList<>())
                        .add(rule);
            } else {
                mask |= 1 << conversion.inputCount();
                batchByInput
                        .computeIfAbsent(conversion.input(), unused -> new HashMap<>())
                        .putIfAbsent(conversion.inputCount(), rule);
            }
        }
        singleByInput.replaceAll((k, v) -> List.copyOf(v));
        batchByInput.replaceAll((k, v) -> Map.copyOf(v));
        byInput.replaceAll((k, v) -> List.copyOf(v));
        byOutput.replaceAll((k, v) -> List.copyOf(v));
        SINGLE_BY_INPUT = Map.copyOf(singleByInput);
        BATCH_BY_INPUT_AND_COUNT = Map.copyOf(batchByInput);
        RULES_BY_INPUT = Map.copyOf(byInput);
        RULES_BY_OUTPUT = Map.copyOf(byOutput);
        BATCH_COUNT_MASK = mask;
    }

    private FormConversionRules() {}

    /**
     * Registers a rule-level filter predicate that applies synchronously to backend matching and
     * viewer display, returning a handle that removes the filter when closed.
     */
    public static AutoCloseable addFilter(RuleFilter filter) {
        Objects.requireNonNull(filter, "filter");
        FILTERS.add(filter);
        invalidateCache();
        return () -> {
            if (FILTERS.remove(filter)) invalidateCache();
        };
    }

    /** Monotonic revision incremented whenever a rule filter is added or removed. */
    public static long filterRevision() {
        return FILTER_REVISION.get();
    }

    static void invalidateCache() {
        FILTER_REVISION.incrementAndGet();
        cachedEntries = null;
    }

    public static boolean isAllowed(String inputPrefix, String outputPrefix, String materialName, int inputCount) {
        for (RuleFilter filter : FILTERS) {
            if (!filter.test(inputPrefix, outputPrefix, materialName, inputCount)) return false;
        }
        return true;
    }

    /** True when the dynamic form-conversion recipe is registered and enabled in {@code manager}. */
    public static boolean isActive(@Nullable RecipeManager manager) {
        return manager != null && RecipeLookupCompat.byKey(manager, RECIPE_ID) instanceof FormConversionCraftingRecipe;
    }

    private static String rulePrefix(String prefix) {
        return PrefixRegistry.sourceName(prefix);
    }

    /** Matches a crafting grid in O(occupied) without constructing {@link Ingredient}s. */
    public static ItemStack match(CraftingGridView grid) {
        int occupied = grid.occupiedCount();
        if (occupied <= 0 || occupied > 9) return ItemStack.EMPTY;
        if (occupied == 1) return matchSingle(grid);
        if ((BATCH_COUNT_MASK & (1 << occupied)) == 0) return ItemStack.EMPTY;
        return matchBatch(grid, occupied);
    }

    private static ItemStack matchSingle(CraftingGridView grid) {
        ItemStack stack = ItemStack.EMPTY;
        for (int i = 0; i < grid.size(); i++) {
            ItemStack candidate = grid.getItem(i);
            if (!candidate.isEmpty()) {
                stack = candidate;
                break;
            }
        }
        if (stack.isEmpty()) return ItemStack.EMPTY;
        int gridSize = grid.formGridSize();
        int firstSlot = grid.formFirstSlot();
        var forms = ItemMaterialForms.forms(stack);
        if (forms.isEmpty()) return ItemStack.EMPTY;
        var aliases = ItemMaterialForms.aliases();
        for (ItemMaterialForm form : forms) {
            var rules = SINGLE_BY_INPUT.get(rulePrefix(form.prefix()));
            if (rules == null) continue;
            GTMaterial material = GTMaterialRegistry.get(form.material()).resolve();
            if (!material.isValid()) continue;
            for (Rule rule : rules) {
                if (!rule.selector().matches(gridSize, firstSlot, 1)) continue;
                var conversion = rule.conversion();
                if (!isAllowed(conversion.input(), conversion.output(), material.getName(), 1)) continue;
                ItemStack output = resolveOutput(aliases, rule, material);
                if (!output.isEmpty()) return ItemMaterialForms.canonical(output);
            }
        }
        return ItemStack.EMPTY;
    }

    private static ItemStack matchBatch(CraftingGridView grid, int occupied) {
        int firstIndex = -1;
        ItemStack firstStack = ItemStack.EMPTY;
        for (int i = 0; i < grid.size(); i++) {
            ItemStack candidate = grid.getItem(i);
            if (!candidate.isEmpty()) {
                firstIndex = i;
                firstStack = candidate;
                break;
            }
        }
        if (firstStack.isEmpty()) return ItemStack.EMPTY;
        var forms = ItemMaterialForms.forms(firstStack);
        if (forms.isEmpty()) return ItemStack.EMPTY;
        var aliases = ItemMaterialForms.aliases();
        for (ItemMaterialForm form : forms) {
            var byCount = BATCH_BY_INPUT_AND_COUNT.get(rulePrefix(form.prefix()));
            if (byCount == null) continue;
            Rule rule = byCount.get(occupied);
            if (rule == null) continue;
            GTMaterial material = GTMaterialRegistry.get(form.material()).resolve();
            if (!material.isValid()) continue;
            if (!allSlotsMatchForm(grid, firstIndex, form)) continue;
            var conversion = rule.conversion();
            if (!isAllowed(conversion.input(), conversion.output(), material.getName(), occupied)) continue;
            ItemStack output = resolveOutput(aliases, rule, material);
            if (!output.isEmpty()) return ItemMaterialForms.canonical(output);
        }
        return ItemStack.EMPTY;
    }

    private static boolean allSlotsMatchForm(CraftingGridView grid, int firstIndex, ItemMaterialForm form) {
        for (int i = firstIndex + 1; i < grid.size(); i++) {
            ItemStack candidate = grid.getItem(i);
            if (candidate.isEmpty()) continue;
            if (!ItemMaterialForms.matches(form.prefix(), form.material(), candidate)) return false;
        }
        return true;
    }

    /** Full deterministic entry catalog cached against composition state, bound aliases, and rule filters. */
    public static List<Entry> allEntries() {
        Object state = ItemMaterialRegistry.compositionState();
        Map<ItemMaterialForm, List<Item>> aliases = ItemMaterialForms.aliases();
        long filterRev = FILTER_REVISION.get();
        EntrySnapshot snapshot = cachedEntries;
        if (snapshot != null
                && Objects.equals(snapshot.compositionState(), state)
                && snapshot.aliases() == aliases
                && snapshot.filterRevision() == filterRev) {
            return snapshot.entries();
        }
        synchronized (FormConversionRules.class) {
            state = ItemMaterialRegistry.compositionState();
            aliases = ItemMaterialForms.aliases();
            filterRev = FILTER_REVISION.get();
            snapshot = cachedEntries;
            if (snapshot != null
                    && Objects.equals(snapshot.compositionState(), state)
                    && snapshot.aliases() == aliases
                    && snapshot.filterRevision() == filterRev) {
                return snapshot.entries();
            }
            var built = buildAllEntries(aliases);
            cachedEntries = new EntrySnapshot(state, aliases, filterRev, built);
            return built;
        }
    }

    private static List<Entry> buildAllEntries(Map<ItemMaterialForm, List<Item>> aliases) {
        var entries = new ArrayList<Entry>();
        var seenIds = new HashSet<ResourceLocation>();
        var fixedRules = new ArrayList<Rule>(OriginalFormConversions.FIXED.size());
        for (Rule rule : ALL_RULES) {
            if (!rule.oreRule()) fixedRules.add(rule);
        }
        for (GTMaterial material : GTMaterialRegistry.allMaterials()) {
            if (!material.isValid() || material.resolve() != material) continue;
            for (Rule rule : fixedRules) {
                Entry entry = resolveEntry(aliases, rule, material);
                if (entry != null && seenIds.add(entry.id())) entries.add(entry);
            }
        }
        // Standard and dense ore conversions iterate bound aliases to include vanilla & external ores.
        for (var alias : aliases.entrySet()) {
            ItemMaterialForm form = alias.getKey();
            var items = alias.getValue();
            if (items.isEmpty()) continue;
            int count = ItemMaterialForm.STANDARD_ORES.contains(form.prefix())
                    ? 1
                    : ItemMaterialForm.DENSE_ORES.contains(form.prefix()) ? 2 : 0;
            if (count == 0) continue;
            GTMaterial material = GTMaterialRegistry.get(form.material()).resolve();
            if (!material.isValid()) continue;
            if (!isAllowed(form.prefix(), "oreRaw", material.getName(), 1)) continue;
            ItemStack output = GTItems.getStack(MaterialPrefix.oreRaw, material, count);
            if (output.isEmpty()) continue;
            var conversion = new Conversion(form.prefix(), 1, "oreRaw", count, true);
            ResourceLocation id = conversionId(conversion, material);
            if (!seenIds.add(id)) continue;
            entries.add(new Entry(
                    id,
                    conversion,
                    material,
                    new ItemMaterialForm(form.prefix(), material.getName()),
                    OriginalFormConversions.selector(conversion),
                    new ItemStack(items.get(0)),
                    ItemMaterialForms.canonical(output.copy())));
        }
        return List.copyOf(entries);
    }

    /** Fast O(rules) check for whether {@code stack} participates as an input in any active conversion. */
    public static boolean hasInputEntry(ItemStack stack) {
        if (stack.isEmpty()) return false;
        var forms = ItemMaterialForms.forms(stack);
        if (forms.isEmpty()) return false;
        var aliases = ItemMaterialForms.aliases();
        for (ItemMaterialForm form : forms) {
            var rules = RULES_BY_INPUT.get(rulePrefix(form.prefix()));
            if (rules == null) continue;
            GTMaterial material = GTMaterialRegistry.get(form.material()).resolve();
            if (!material.isValid()) continue;
            for (Rule rule : rules) {
                var conversion = rule.conversion();
                if (!isAllowed(conversion.input(), conversion.output(), material.getName(), conversion.inputCount()))
                    continue;
                if (!resolveOutput(aliases, rule, material).isEmpty()) return true;
            }
        }
        return false;
    }

    /** Fast O(rules) check for whether {@code stack} is the canonical output of any active conversion. */
    public static boolean hasOutputEntry(ItemStack stack) {
        if (stack.isEmpty()) return false;
        var forms = ItemMaterialForms.forms(stack);
        if (forms.isEmpty()) return false;
        var aliases = ItemMaterialForms.aliases();
        for (ItemMaterialForm form : forms) {
            var rules = RULES_BY_OUTPUT.get(rulePrefix(form.prefix()));
            if (rules == null) continue;
            GTMaterial material = GTMaterialRegistry.get(form.material()).resolve();
            if (!material.isValid()) continue;
            for (Rule rule : rules) {
                Entry entry = resolveEntry(aliases, rule, material);
                if (entry != null && ItemStack.isSameItem(entry.output(), stack)) return true;
            }
        }
        return false;
    }

    /** Lazy per-focus lookup of all deterministic conversions accepting {@code stack} as input. */
    public static List<Entry> entriesForInput(ItemStack stack) {
        if (stack.isEmpty()) return List.of();
        var forms = ItemMaterialForms.forms(stack);
        if (forms.isEmpty()) return List.of();
        var aliases = ItemMaterialForms.aliases();
        var seen = new LinkedHashSet<ResourceLocation>();
        var result = new ArrayList<Entry>();
        for (ItemMaterialForm form : forms) {
            var rules = RULES_BY_INPUT.get(rulePrefix(form.prefix()));
            if (rules == null) continue;
            GTMaterial material = GTMaterialRegistry.get(form.material()).resolve();
            if (!material.isValid()) continue;
            for (Rule rule : rules) {
                Entry entry = resolveEntryForStack(aliases, rule, material, stack);
                if (entry != null && seen.add(entry.id())) result.add(entry);
            }
        }
        return result;
    }

    /** Lazy per-focus lookup of all deterministic conversions producing {@code stack} as output. */
    public static List<Entry> entriesForOutput(ItemStack stack) {
        if (stack.isEmpty()) return List.of();
        var forms = ItemMaterialForms.forms(stack);
        if (forms.isEmpty()) return List.of();
        var aliases = ItemMaterialForms.aliases();
        var seen = new LinkedHashSet<ResourceLocation>();
        var result = new ArrayList<Entry>();
        for (ItemMaterialForm form : forms) {
            var rules = RULES_BY_OUTPUT.get(rulePrefix(form.prefix()));
            if (rules == null) continue;
            GTMaterial material = GTMaterialRegistry.get(form.material()).resolve();
            if (!material.isValid()) continue;
            for (Rule rule : rules) {
                Entry entry = resolveEntry(aliases, rule, material);
                if (entry != null && ItemStack.isSameItem(entry.output(), stack) && seen.add(entry.id())) {
                    result.add(entry);
                }
            }
        }
        return result;
    }

    /** Builds the concrete, duplicate-free input {@link Ingredient} for one deterministic entry. */
    public static Ingredient inputIngredient(Entry entry) {
        return inputIngredient(entry, ItemMaterialForms.aliases());
    }

    public static Ingredient inputIngredient(Entry entry, Map<ItemMaterialForm, List<Item>> aliases) {
        return CraftingMaterialForms.conversionIngredient(entry.representativeInput(), aliases, entry.inputForm());
    }

    /**
     * Builds a real vanilla {@link CraftingRecipe} for viewer display and native transfer:
     * a 3x3 uncropped shaped recipe pinned to {@code selector.offset()} for multi-variant
     * {@code 1ToY} conversions, or a standard shapeless recipe for position-independent rows.
     */
    public static @Nullable CraftingRecipe displayRecipe(Entry entry, Ingredient input) {
        if (input == Ingredient.EMPTY) return null;
        ItemStack result = entry.output().copy();
        if (entry.selector().variants() > 1
                && entry.selector().offset() < 9
                && entry.conversion().inputCount() == 1) {
            NonNullList<Ingredient> grid = NonNullList.withSize(9, Ingredient.EMPTY);
            grid.set(entry.selector().offset(), input);
            return RecipeLookupCompat.shaped(
                    entry.id(), "gt.form_conversion", CraftingBookCategory.MISC, 3, 3, grid, result);
        }
        NonNullList<Ingredient> inputs = NonNullList.withSize(entry.conversion().inputCount(), input);
        return RecipeLookupCompat.shapeless(
                entry.id(), "gt.form_conversion", CraftingBookCategory.MISC, result, inputs);
    }

    private static @Nullable Entry resolveEntry(
            Map<ItemMaterialForm, List<Item>> aliases, Rule rule, GTMaterial material) {
        var conversion = rule.conversion();
        if (!isAllowed(conversion.input(), conversion.output(), material.getName(), conversion.inputCount())) {
            return null;
        }
        ItemStack output = resolveOutput(aliases, rule, material);
        if (output.isEmpty()) return null;
        ItemStack input = resolveInput(aliases, rule, material);
        if (input.isEmpty()) return null;
        return new Entry(
                conversionId(conversion, material),
                conversion,
                material,
                new ItemMaterialForm(conversion.input(), material.getName()),
                rule.selector(),
                input,
                ItemMaterialForms.canonical(output.copy()));
    }

    private static @Nullable Entry resolveEntryForStack(
            Map<ItemMaterialForm, List<Item>> aliases, Rule rule, GTMaterial material, ItemStack focusedInput) {
        var conversion = rule.conversion();
        if (!isAllowed(conversion.input(), conversion.output(), material.getName(), conversion.inputCount())) {
            return null;
        }
        ItemStack output = resolveOutput(aliases, rule, material);
        if (output.isEmpty()) return null;
        ItemStack input = resolveInput(aliases, rule, material);
        if (input.isEmpty()) input = focusedInput.copyWithCount(1);
        return new Entry(
                conversionId(conversion, material),
                conversion,
                material,
                new ItemMaterialForm(conversion.input(), material.getName()),
                rule.selector(),
                input,
                ItemMaterialForms.canonical(output.copy()));
    }

    private static ItemStack resolveInput(Map<ItemMaterialForm, List<Item>> aliases, Rule rule, GTMaterial material) {
        if (rule.oreRule()) {
            var form = new ItemMaterialForm(rule.conversion().input(), material.getName());
            var items = aliases.get(form);
            return items == null || items.isEmpty() ? ItemStack.EMPTY : new ItemStack(items.get(0));
        }
        return resolveFormStack(aliases, rule.conversion().input(), material, 1);
    }

    private static ItemStack resolveOutput(Map<ItemMaterialForm, List<Item>> aliases, Rule rule, GTMaterial material) {
        int count = rule.conversion().outputCount();
        if (rule.oreRule()) {
            return GTItems.getStack(MaterialPrefix.oreRaw, material, count);
        }
        return resolveFormStack(aliases, rule.conversion().output(), material, count);
    }

    static ItemStack resolveFormStack(
            Map<ItemMaterialForm, List<Item>> aliases, String prefixName, GTMaterial material, int count) {
        MaterialPrefix prefix = PrefixRegistry.byName(prefixName);
        if (prefix != null) {
            var stack = GTItems.getStack(prefix, material, count);
            if (!stack.isEmpty()) return stack;
        }
        BlockMaterialPrefix block = BlockPrefixRegistry.byName(prefixName);
        if (block != null) {
            var stack = GTBlocks.getStack(block, material);
            if (!stack.isEmpty()) {
                stack.setCount(count);
                return stack;
            }
        }
        return ItemMaterialForms.stack(aliases, prefixName, material, count);
    }

    static ResourceLocation conversionId(Conversion conversion, GTMaterial material) {
        return Mc.gregtechId("form_conversion/" + sanitize(conversion.input()) + "_to_" + sanitize(conversion.output())
                + "/" + sanitize(material.getName()) + "_" + conversion.inputCount());
    }

    private static String sanitize(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        StringBuilder builder = new StringBuilder(lower.length());
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            builder.append(c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '_' ? c : '_');
        }
        return builder.toString();
    }
}

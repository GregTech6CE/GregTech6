package gregtech.engine.recipe;

import gregtech.api.material.GTMaterial;
import gregtech.bridge.stack.StackData;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.material.ItemMaterialRegistry;
import gregtech.engine.material.MaterialEquivalence;
import java.util.*;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Per-map candidate index, with bounded batches rather than eagerly expanded recipes. */
final class MaterialUnitRecipeIndex {
    private static final Map<RecipeMap, MaterialUnitRecipeIndex> MAPS = new IdentityHashMap<>();
    private final Map<Item, List<MaterialUnitRecipe>> byItem = new IdentityHashMap<>();
    private final Map<Recipe, MaterialUnitRecipe> byTemplate = new IdentityHashMap<>();
    private final Map<GTMaterial, List<MaterialUnitRecipe>> byMaterial = new IdentityHashMap<>();
    private final Map<List<ItemStack>, List<ItemStack>> viewerSources = new IdentityHashMap<>();
    private int fluidRuleCount;

    private record Key(MaterialUnitRecipe rule, Item item) {}

    private final Map<Key, Recipe> batches = new LinkedHashMap<>(256, .75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Key, Recipe> entry) {
            return size() > 256;
        }
    };

    static MaterialUnitRecipeIndex of(RecipeMap map) {
        return MAPS.computeIfAbsent(map, key -> {
            var index = new MaterialUnitRecipeIndex();
            key.addDynamicRecipes(index::find);
            key.dynamicInputAdmission(index::accepts);
            return index;
        });
    }

    void add(MaterialUnitRecipe rule) {
        viewerSources.clear();
        if (byTemplate.put(rule.template, rule) == null && rule.template.fluidInputs.length > 0) fluidRuleCount++;
        for (Item item : rule.sourceItems())
            byItem.computeIfAbsent(item, ignored -> new ArrayList<>()).add(rule);
        byMaterial.computeIfAbsent(rule.material, ignored -> new ArrayList<>()).add(rule);
    }

    static void discardUnregistered() {
        for (var entry : MAPS.entrySet()) {
            var index = entry.getValue();
            // Startup rows survive reloads, their external tag aliases do not.
            index.viewerSources.clear();
            for (var rule : List.copyOf(index.byTemplate.values()))
                if (!entry.getKey().recipeRows.contains(rule.template)) index.remove(rule);
        }
    }

    void remove(MaterialUnitRecipe rule) {
        if (!byTemplate.remove(rule.template, rule)) return;
        viewerSources.clear();
        if (rule.template.fluidInputs.length > 0) fluidRuleCount--;
        for (Item key : rule.sourceItems()) {
            var list = byItem.get(key);
            list.remove(rule);
            if (list.isEmpty()) byItem.remove(key);
        }
        var materialRules = byMaterial.get(rule.material);
        materialRules.remove(rule);
        if (materialRules.isEmpty()) byMaterial.remove(rule.material);
        batches.keySet().removeIf(key -> key.rule == rule);
    }

    private long formRevision = -1;
    private long compositionRevision = -1;

    private void refresh() {
        long forms = ItemMaterialForms.revision();
        long composition = ItemMaterialRegistry.compositionRevision();
        if (formRevision == forms && compositionRevision == composition) return;
        batches.clear();
        viewerSources.clear();
        formRevision = forms;
        compositionRevision = composition;
    }

    /** Tags bind after bootstrap. Expand each shared source list only when a viewer needs it. */
    static List<ItemStack> viewerInputs(RecipeMap map, Recipe template, List<ItemStack> sources) {
        var index = MAPS.get(map);
        var rule = index == null ? null : index.byTemplate.get(template);
        if (rule == null) return sources;
        index.refresh();
        return index.viewerSources.computeIfAbsent(sources, items -> index.withAliases(rule, items));
    }

    private List<ItemStack> withAliases(MaterialUnitRecipe rule, List<ItemStack> sources) {
        var aliases = ItemMaterialForms.aliases();
        var extra = new LinkedHashMap<Item, ItemStack>();
        var members = new ArrayList<ItemStack>(sources.size());
        for (var source : sources) {
            if (!rule.accepts(source)) continue;
            members.add(source);
            var form = MaterialEquivalence.substitutionForm(source);
            if (form != null) addAliases(rule, aliases.getOrDefault(form.key(), List.of()), extra);
        }
        if (extra.isEmpty() && members.size() == sources.size()) return sources;
        members.addAll(extra.values());
        return List.copyOf(members);
    }

    private void addAliases(MaterialUnitRecipe rule, List<Item> aliases, Map<Item, ItemStack> extra) {
        for (var item : aliases) {
            // Direct inputs use only the rules indexed for that exact item.
            if (byItem.containsKey(item) || extra.containsKey(item)) continue;
            var stack = new ItemStack(item);
            if (candidates(stack).contains(rule) && rule.accepts(stack)) extra.put(item, stack);
        }
    }

    private List<MaterialUnitRecipe> candidates(ItemStack stack) {
        var direct = byItem.get(stack.getItem());
        if (direct != null) return direct;
        var form = MaterialEquivalence.substitutionForm(stack);
        return form == null ? List.of() : byMaterial.getOrDefault(form.material(), List.of());
    }

    private boolean accepts(ItemStack stack) {
        for (var rule : candidates(stack)) if (rule.accepts(stack)) return true;
        return false;
    }

    /** The map's admission index already includes auxiliary inputs of material display rows. */
    static boolean acceptsAuxiliary(RecipeMap map, Recipe template, ItemStack stack) {
        var index = MAPS.get(map);
        if (index == null) return false;
        var rule = index.byTemplate.get(template);
        if (rule == null || !rule.active()) return false;
        for (int i = 0; i < template.itemInputs.length; i++)
            if (i != rule.inputIndex && template.matchesItemInput(i, stack)) return true;
        return false;
    }

    static void invalidateBatches(RecipeMap map) {
        var index = MAPS.get(map);
        if (index != null) {
            index.batches.clear();
            index.viewerSources.clear();
        }
    }

    static boolean acceptsFluid(RecipeMap map, FluidAmount fluid) {
        var index = MAPS.get(map);
        if (index == null) return false;
        for (var rule : index.byTemplate.values())
            if (rule.active())
                for (int i = 0; i < rule.template.fluidInputs.length; i++)
                    if (rule.template.matchesFluidInput(i, fluid)) return true;
        return false;
    }

    /** Largest fluid input amount required by any active material-unit template accepting {@code fluid}. */
    static long minTankSize(RecipeMap map, net.minecraft.world.level.material.Fluid fluid) {
        if (fluid == null || fluid == net.minecraft.world.level.material.Fluids.EMPTY) return 0L;
        var index = MAPS.get(map);
        if (index == null || index.fluidRuleCount <= 0) return 0L;
        long max = 0L;
        var holder = fluid.builtInRegistryHolder();
        for (var rule : index.byTemplate.values()) {
            if (!rule.active()) continue;
            for (int i = 0; i < rule.template.fluidInputs.length; i++) {
                var required = rule.template.fluidInputs[i];
                if (required == null || required.fluid() == net.minecraft.world.level.material.Fluids.EMPTY) continue;
                var group = rule.template.fluidChoices(i);
                boolean matches = group != null ? group.accepts(holder) : required.fluid() == fluid;
                if (matches) max = Math.max(max, Math.max(1L, required.amount()));
            }
        }
        return max;
    }

    private Recipe find(List<ItemStack> items, List<FluidAmount> fluids) {
        refresh();
        var matcher = new RecipeInputs.Matcher(items, fluids);
        Recipe best = null;
        for (ItemStack stack : items)
            if (!stack.isEmpty())
                for (var rule : candidates(stack)) {
                    if (!rule.accepts(stack)) continue;
                    boolean otherInputs = true;
                    for (int i = 0; i < rule.template.itemInputs.length; i++)
                        if (i != rule.inputIndex && !rule.template.itemInputs[i].isEmpty()) {
                            final int slot = i;
                            if (items.stream().noneMatch(item -> rule.template.matchesItemInput(slot, item))) {
                                otherInputs = false;
                                break;
                            }
                        }
                    if (!otherInputs) continue;
                    var key = new Key(rule, stack.getItem());
                    boolean cacheable = !rule.template.hasRuntimeResolver() && !StackData.hasAnyData(stack);
                    Recipe row = cacheable ? batches.get(key) : null;
                    if (row == null) {
                        row = rule.resolve(stack);
                        if (row != null && cacheable) batches.put(key, row);
                    }
                    if (row != null && matcher.matches(row, 1) && (best == null || row.priority > best.priority))
                        best = row;
                }
        return best;
    }
}

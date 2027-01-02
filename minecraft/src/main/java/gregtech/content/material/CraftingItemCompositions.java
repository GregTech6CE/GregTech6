package gregtech.content.material;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.GTValues;
import gregtech.api.material.MaterialComponent;
import gregtech.api.material.MaterialProperty;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.compat.kubejs.CraftingCompositionSupport;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.MaterialGroups;
import gregtech.content.item.ElectricToolItem;
import gregtech.content.recipe.CreosoteAxleRecipe;
import gregtech.content.recipe.DiggableRecipes;
import gregtech.content.recipe.ElectronicsRecipes;
import gregtech.content.recipe.OriginalHandCraftingRecipe;
import gregtech.content.recipe.OriginalHandCraftingRules;
import gregtech.content.recipe.SpikeConversionRecipe;
import gregtech.content.recipe.TapeRepackRecipe;
import gregtech.content.recipe.ToolShapedRecipe;
import gregtech.content.recipe.ToolShapelessRecipe;
import gregtech.engine.fluid.MoltenFluidHandler;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.ItemComposition;
import gregtech.engine.material.ItemCompositionScaling;
import gregtech.engine.material.ItemMaterialRegistry;
import gregtech.engine.material.ItemMaterialRuntimeFacts;
import gregtech.engine.material.ReversibleCraftingData;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeMap;
import gregtech.engine.recipe.UnitConversion;
import gregtech.engine.tool.GTToolHelper;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.BlastingRecipe;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.item.crafting.SmeltingRecipe;

/** Derives the recoverable minimum per item from the current production recipes. */
public final class CraftingItemCompositions {
    private record Row(
            String id,
            ItemStack output,
            List<List<ItemStack>> inputs,
            List<MaterialComponent> incorporated,
            boolean craftingTools,
            boolean firesClay) {}

    private static final ItemComposition EMPTY_COMPOSITION = ReversibleCraftingData.perItem(List.of(), 1, "");
    private static final int MAX_FIXED_POINT_ROUNDS = 64;

    private final Map<GTMaterial, GTMaterial> specificCommonMaterials = specificCommonMaterials();
    private final Map<GTMaterial, GTMaterial> broadCommonMaterials = broadCommonMaterials();
    private final Function<Item, Optional<ItemComposition>> baseCompositions;
    private final Map<Item, Item> aliases = new HashMap<>();
    private final Set<Item> tracked = new LinkedHashSet<>();
    private final Set<Item> hasProduction = new LinkedHashSet<>();

    private final Map<Item, List<Row>> rows = new HashMap<>();
    private final Map<Item, ItemComposition> resolved = new HashMap<>();
    private final Map<Item, Map<GTMaterial, Long>> resolvedAmounts = new HashMap<>();

    // Ephemeral per-rebuild caches; discarded as soon as derive() returns.
    private final Map<Item, Optional<ItemComposition>> baseCache = new IdentityHashMap<>();
    private final Map<Item, Map<GTMaterial, Long>> baseAmountsCache = new IdentityHashMap<>();
    private final Map<Ingredient, List<ItemStack>> ingredientChoicesCache = new IdentityHashMap<>();
    private final Map<TagKey<Item>, List<ItemStack>> tagChoicesCache = new HashMap<>();

    private CraftingItemCompositions(Function<Item, Optional<ItemComposition>> baseCompositions) {
        this.baseCompositions = baseCompositions;
    }

    public static boolean tracks(Item item) {
        return RecipeCompositionItems.tracks(item);
    }

    public static void rebuild(RecipeManager manager, RegistryAccess access) {
        var tracked = new LinkedHashSet<Item>();
        var aliases = new HashMap<Item, Item>();
        for (var item : BuiltInRegistries.ITEM) {
            if (!tracks(item)) continue;
            tracked.add(item);
            var source = RecipeCompositionItems.compositionSource(item);
            if (source != item) aliases.put(item, source);
        }
        ItemMaterialRegistry.publishRecipeCandidates(
                derive(manager, access, tracked, aliases, ItemMaterialRegistry::baseBeforeRecipeGeneration));
    }

    static Map<Item, ItemComposition> derive(
            RecipeManager manager,
            RegistryAccess access,
            Set<Item> trackedItems,
            Map<Item, Item> aliases,
            Function<Item, Optional<ItemComposition>> baseCompositions) {
        var calculation = new CraftingItemCompositions(baseCompositions);
        calculation.tracked.addAll(trackedItems);
        calculation.aliases.putAll(aliases);
        return calculation.compute(manager, access);
    }

    private Map<Item, ItemComposition> compute(RecipeManager manager, RegistryAccess access) {
        for (var entry : RecipeLookupCompat.entries(manager)) {
            var recipe = entry.recipe();
            var id = entry.id();
            if (recipe instanceof OriginalHandCraftingRecipe original) {
                addOriginalHandCraftingTemplateRows(original);
                continue;
            }
            if (!(recipe instanceof CraftingRecipe
                    || recipe instanceof SmeltingRecipe
                    || recipe instanceof BlastingRecipe)) continue;
            var output = recipe.getResultItem(access);
            if (!accepts(output)) continue;
            var path = id.getPath();
            // Spike conversions only change placement mode. Tape repacking supplies its own remaining-use calculation.
            if (recipe instanceof SpikeConversionRecipe
                    || recipe instanceof TapeRepackRecipe
                    || id.getNamespace().equals("gt6ce")
                            && (path.startsWith("logistics/logistics_cycle_")
                                    || (path.startsWith("logistics/") && path.endsWith("_reset"))
                                    || path.equals("hand_components/integrated_circuit_0_from_any"))) continue;
            if (recipe instanceof CraftingRecipe crafting) {
                boolean tools = crafting.getClass() == ToolShapedRecipe.class
                        || crafting instanceof CreosoteAxleRecipe
                        || crafting instanceof ToolShapelessRecipe;
                boolean fixed = tools
                        || crafting.getClass() == ShapedRecipe.class
                        || crafting.getClass() == ShapelessRecipe.class
                        || fixedKubeRecipe(crafting);
                if (!fixed) {
                    add(new Row(id.toString(), output, null, List.of(), false, false));
                    continue;
                }
                var inputs = new ArrayList<List<ItemStack>>();
                for (var ingredient : crafting.getIngredients()) {
                    if (ingredient == Ingredient.EMPTY) continue;
                    var choices = choices(ingredient);
                    if (choices.isEmpty()) {
                        inputs.add(choices);
                        break;
                    }
                    // The imprint's template supplies geometry. Only the blank supplies the clay.
                    if (id.getNamespace().equals("gt6ce")
                            && path.startsWith("clay_molds/imprint_")
                            && choices.stream().noneMatch(stack -> stack.is(RecipeCompositionItems.clayBlank())))
                        continue;
                    inputs.add(choices);
                }
                if (inputs.stream().noneMatch(List::isEmpty))
                    add(new Row(id.toString(), output, inputs, List.of(), tools, false));
            } else if (recipe instanceof SmeltingRecipe || recipe instanceof BlastingRecipe) {
                var input = choices(
                        ((AbstractCookingRecipe) recipe).getIngredients().get(0));
                if (!input.isEmpty())
                    add(new Row(
                            id.toString(),
                            output,
                            List.of(input),
                            List.of(),
                            false,
                            input.stream().allMatch(stack -> RecipeCompositionItems.isRawClay(stack.getItem()))));
            }
        }

        for (var map : machineMaps()) {
            for (var recipe : map.recipeRows) addMachineRow(map, recipe, false);
        }
        // These firing rows are mirrored to the vanilla manager after the overlay.
        for (var recipe : MachineRecipeMaps.Furnace.recipeRows) {
            if (recipe.itemInputs.length == 1 && RecipeCompositionItems.isRawClay(recipe.itemInputs[0].getItem()))
                addMachineRow(MachineRecipeMaps.Furnace, recipe, true);
        }
        for (var routes : rows.values()) routes.sort(Comparator.comparing(Row::id));
        for (var item : tracked) {
            if (baseComposition(item).isPresent()) continue;
            if (rows.containsKey(item)
                    || aliases.containsKey(item)
                    || !RecipeCompositionItems.originalInputs(item).isEmpty()) {
                hasProduction.add(item);
            }
        }
        // Greatest fixed point over cyclic tags (e.g. reinforced chests in #forge:chests/wooden,
        // processor units in #gt6ce:circuits_tier_6_plus): unreached items start at TOP and tighten
        // monotonically as finite derivations settle. Track reverse dependencies so each round
        // re-evaluates only items whose upstream inputs actually changed while preserving exact
        // Gauss-Seidel evaluation order.
        var prodList = new ArrayList<>(hasProduction);
        int prodCount = prodList.size();
        var prodIndex = new IdentityHashMap<Item, Integer>(prodCount * 2);
        for (int i = 0; i < prodCount; i++) prodIndex.put(prodList.get(i), i);
        @SuppressWarnings("unchecked")
        List<Integer>[] dependents = new List[prodCount];
        buildDependencyGraph(prodList, prodIndex, dependents);

        var curDirty = new BitSet(prodCount);
        var nextDirty = new BitSet(prodCount);
        curDirty.set(0, prodCount);
        boolean changed = false;
        for (int round = 0; round < MAX_FIXED_POINT_ROUNDS && !curDirty.isEmpty(); round++) {
            nextDirty.clear();
            changed = false;
            for (int i = curDirty.nextSetBit(0); i >= 0; i = curDirty.nextSetBit(i + 1)) {
                var item = prodList.get(i);
                var next = evaluate(item);
                if (next == null) continue;
                var nextAmounts = amounts(next);
                var prevAmounts = resolvedAmounts.get(item);
                if (prevAmounts == null || !nextAmounts.equals(prevAmounts)) {
                    resolved.put(item, next);
                    resolvedAmounts.put(item, nextAmounts);
                    changed = true;
                    var deps = dependents[i];
                    if (deps != null) {
                        for (int k = 0; k < deps.size(); k++) {
                            int depIdx = deps.get(k);
                            if (depIdx > i) curDirty.set(depIdx);
                            else nextDirty.set(depIdx);
                        }
                    }
                }
            }
            var tmp = curDirty;
            curDirty = nextDirty;
            nextDirty = tmp;
        }
        if (changed && !curDirty.isEmpty()) {
            for (var item : hasProduction) {
                var next = evaluate(item);
                if (next == null) continue;
                var prevAmounts = resolvedAmounts.get(item);
                if (prevAmounts != null && !amounts(next).equals(prevAmounts)) {
                    resolved.remove(item);
                    resolvedAmounts.remove(item);
                }
            }
        }
        var candidates = new HashMap<Item, ItemComposition>();
        for (var item : hasProduction) {
            var data = resolved.get(item);
            if (data != null && !data.components().isEmpty()) candidates.put(item, data);
        }
        return candidates;
    }

    private void buildDependencyGraph(List<Item> prodList, Map<Item, Integer> prodIndex, List<Integer>[] dependents) {
        for (int i = 0; i < prodList.size(); i++) {
            var item = prodList.get(i);
            var alias = aliases.get(item);
            if (alias != null) {
                addDependent(prodIndex, dependents, alias, i);
                continue;
            }
            var routes = rows.get(item);
            if (routes != null) {
                for (var row : routes) {
                    if (row.inputs() == null) continue;
                    for (var choices : row.inputs()) {
                        for (var stack : choices) {
                            addDependent(prodIndex, dependents, stack.getItem(), i);
                        }
                    }
                }
            } else {
                for (var stack : RecipeCompositionItems.originalInputs(item)) {
                    addDependent(prodIndex, dependents, stack.getItem(), i);
                }
            }
        }
    }

    private static void addDependent(
            Map<Item, Integer> prodIndex, List<Integer>[] dependents, Item upstream, int downstreamIdx) {
        Integer upstreamIdx = prodIndex.get(upstream);
        if (upstreamIdx == null) return;
        int idx = upstreamIdx;
        var list = dependents[idx];
        if (list == null) {
            list = new ArrayList<>(4);
            dependents[idx] = list;
        } else if (list.get(list.size() - 1) == downstreamIdx) {
            return;
        }
        list.add(downstreamIdx);
    }

    private List<ItemStack> choices(Ingredient ingredient) {
        var cached = ingredientChoicesCache.get(ingredient);
        if (cached != null) return cached;
        var result = computeChoices(ingredient);
        ingredientChoicesCache.put(ingredient, result);
        return result;
    }

    private static List<ItemStack> computeChoices(Ingredient ingredient) {
        var items = ingredient.getItems();
        if (items.length == 0) return List.of();
        if (items.length == 1) {
            var stack = items[0];
            if (stack.isEmpty() || (stack.is(Items.BARRIER) && !ingredient.test(stack))) return List.of();
            return List.of(stack.getCount() == 1 ? stack : stack.copyWithCount(1));
        }
        var list = new ArrayList<ItemStack>(items.length);
        for (var stack : items) {
            if (stack.isEmpty() || (stack.is(Items.BARRIER) && !ingredient.test(stack))) continue;
            list.add(stack.getCount() == 1 ? stack : stack.copyWithCount(1));
        }
        return list.isEmpty() ? List.of() : List.copyOf(list);
    }

    private List<ItemStack> tagChoices(TagKey<Item> tag) {
        return tagChoicesCache.computeIfAbsent(tag, key -> computeChoices(Ingredient.of(key)));
    }

    public static List<RecipeMap> machineMaps() {
        return List.of(
                MachineRecipeMaps.Laminator,
                MachineRecipeMaps.Loom,
                MachineRecipeMaps.Canner,
                MachineRecipeMaps.Press,
                MachineRecipeMaps.LaserEngraver,
                MachineRecipeMaps.Bath,
                MachineRecipeMaps.Assembler,
                MachineRecipeMaps.Welder);
    }

    private boolean accepts(ItemStack output) {
        return !output.isEmpty() && tracked.contains(output.getItem()) && !aliases.containsKey(output.getItem());
    }

    private void add(Row row) {
        rows.computeIfAbsent(row.output().getItem(), ignored -> new ArrayList<>())
                .add(row);
    }

    private void addOriginalHandCraftingTemplateRows(OriginalHandCraftingRecipe original) {
        for (var entry : OriginalHandCraftingRules.entriesForTemplate(original.templateId())) {
            if (original.isMaterialDisabled(entry.material()) || !accepts(entry.output())) continue;
            var inputs = new ArrayList<List<ItemStack>>();
            boolean valid = true;
            for (var slot : entry.slots()) {
                if (slot instanceof OriginalHandCraftingRules.SlotMatcher.Empty
                        || slot instanceof OriginalHandCraftingRules.SlotMatcher.Tool) continue;
                var choices = originalHandChoices(slot);
                if (choices.isEmpty()) {
                    valid = false;
                    break;
                }
                inputs.add(choices);
            }
            if (valid && !inputs.isEmpty()) {
                add(new Row(entry.id().toString(), entry.output(), inputs, List.of(), entry.hasToolSlot(), false));
            }
        }
    }

    private List<ItemStack> originalHandChoices(OriginalHandCraftingRules.SlotMatcher slot) {
        if (slot instanceof OriginalHandCraftingRules.SlotMatcher.ExactItem exact) {
            return exact.item() == Items.AIR ? List.of() : List.of(new ItemStack(exact.item()));
        }
        if (slot instanceof OriginalHandCraftingRules.SlotMatcher.Tag tag) {
            return tagChoices(tag.tag());
        }
        if (slot instanceof OriginalHandCraftingRules.SlotMatcher.TagWithExtras tagWithExtras) {
            var seen = new LinkedHashSet<Item>();
            var list = new ArrayList<ItemStack>();
            for (var stack : tagChoices(tagWithExtras.tag())) {
                if (seen.add(stack.getItem())) list.add(stack);
            }
            for (var extra : tagWithExtras.extraItems()) {
                if (extra != Items.AIR && seen.add(extra)) list.add(new ItemStack(extra));
            }
            return List.copyOf(list);
        }
        if (slot instanceof OriginalHandCraftingRules.SlotMatcher.Items items) {
            var list = new ArrayList<ItemStack>(items.items().size());
            for (var item : items.items()) {
                if (item != Items.AIR) list.add(new ItemStack(item));
            }
            return List.copyOf(list);
        }
        return List.of();
    }

    private void addMachineRow(RecipeMap map, Recipe recipe, boolean firesClay) {
        boolean materialDisplay = map == MachineRecipeMaps.Welder && hasMaterialInputDisplay(recipe);
        if (!recipe.enabled
                || (recipe.fakeRecipe && !materialDisplay)
                || recipe.materialRecovery
                || recipe.hasRuntimeResolver()
                || recipe.itemOutputs.length != 1
                || recipe.getOutputChance(0) != 10000
                || recipe.fluidOutputs.length != 0
                || !accepts(recipe.itemOutputs[0])) return;
        var output = recipe.itemOutputs[0];
        // Canning also drains fuel cells. Their housing originates in the crafting recipe.
        if (map == MachineRecipeMaps.Canner && RecipeCompositionItems.isEmptyPowerCell(output)) return;
        var inputs = new ArrayList<List<ItemStack>>();
        var incorporated = new ArrayList<MaterialComponent>();
        for (int i = 0; i < recipe.itemInputs.length; i++) {
            var input = recipe.itemInputs[i];
            if (input.isEmpty() || recipe.isCatalystInput(i)) continue;
            var unit = recipe.materialInputDisplay(i);
            if (unit != null) {
                var material = materialDisplayTarget(unit);
                if (material == null) return;
                incorporated.add(MaterialComponent.of(material, unit.amount()));
                continue;
            }
            var choices = recipe.itemInputMembers(i);
            if (choices.isEmpty()) return;
            inputs.add(choices);
        }
        if (inputs.isEmpty() && incorporated.isEmpty()) return;
        if (map == MachineRecipeMaps.Bath || map == MachineRecipeMaps.Assembler) {
            for (int i = 0; i < recipe.fluidInputs.length; i++) {
                if (recipe.isCatalystFluidInput(i) || recipe.isPresenceFluidInput(i) || recipe.fluidChoices(i) != null)
                    continue;
                var fluid = recipe.fluidInputs[i];
                var material = MoltenFluidHandler.material(fluid);
                if (material != null && !material.has(MaterialProperty.LIQUID))
                    incorporated.add(MaterialComponent.of(
                            material, MoltenFluidHandler.ratio(material, fluid).toUnits(fluid.amountInt())));
            }
        }
        String source = recipe.source.isBlank()
                ? map.internalName + "/" + BuiltInRegistries.ITEM.getKey(output.getItem())
                : recipe.source;
        add(new Row(source, output, inputs, incorporated, false, firesClay));
    }

    private ItemComposition evaluate(Item item) {
        var alias = aliases.get(item);
        if (alias != null) {
            var data = baseOrResolved(alias);
            return data == null ? null : ReversibleCraftingData.perItem(data.components(), 1, data.source());
        }
        var routes = rows.get(item);
        if (routes == null) return originalComposition(item);
        var alternatives = new ArrayList<Map<GTMaterial, Long>>();
        var sources = new ArrayList<String>();
        for (var row : routes) {
            var amount = calculate(row);
            if (amount == null) continue;
            alternatives.add(amount);
            sources.add(row.id());
        }
        if (alternatives.isEmpty()) return null;
        var source = sources.size() == 1
                ? sources.get(0)
                : String.join(", ", sources.stream().distinct().toList());
        try {
            return ReversibleCraftingData.perItem(components(common(alternatives)), 1, source);
        } catch (ArithmeticException overflow) {
            return EMPTY_COMPOSITION;
        }
    }

    private Map<GTMaterial, Long> calculate(Row row) {
        if (row.inputs() == null || row.output().isDamaged() || ItemMaterialRegistry.hasStoredContents(row.output()))
            return Map.of();
        var inputs = new ArrayList<>(row.incorporated());
        try {
            for (var choices : row.inputs()) {
                if (row.craftingTools() && hasCraftingTool(choices)) continue;
                var alternatives = new ArrayList<Map<GTMaterial, Long>>(choices.size());
                boolean emptyAlternative = false;
                for (var stack : choices) {
                    var amount = inputAmounts(stack);
                    if (amount == null) continue;
                    if (amount.isEmpty()) {
                        // Any empty alternative forces the slot's common intersection to empty.
                        emptyAlternative = true;
                        break;
                    }
                    alternatives.add(amount);
                }
                if (emptyAlternative) continue;
                if (alternatives.isEmpty()) return null;
                var shared = common(alternatives);
                if (shared.isEmpty()) continue;
                if (row.firesClay()) {
                    for (var entry : shared.entrySet()) {
                        var material = entry.getKey();
                        var target = material.getTargetSmeltingMaterial();
                        if (target != null && target.isValid())
                            inputs.add(MaterialComponent.of(
                                    target,
                                    UnitConversion.units(
                                            entry.getValue(), GTValues.U, material.getTargetSmeltingAmount(), false)));
                    }
                } else {
                    inputs.addAll(components(shared));
                }
            }
            return amounts(ReversibleCraftingData.perItem(inputs, row.output().getCount(), row.id()));
        } catch (ArithmeticException overflow) {
            return Map.of();
        }
    }

    private static boolean hasCraftingTool(List<ItemStack> choices) {
        for (var stack : choices) {
            if (craftingTool(stack)) return true;
        }
        return false;
    }

    private static boolean fixedKubeRecipe(CraftingRecipe recipe) {
        var serializer = BuiltInRegistries.RECIPE_SERIALIZER.getKey(recipe.getSerializer());
        return serializer != null
                && serializer.getNamespace().equals("kubejs")
                && CraftingCompositionSupport.hasFixedInputsAndOutput(recipe);
    }

    private static boolean craftingTool(ItemStack stack) {
        return stack.getItem() instanceof ElectricToolItem || GTToolHelper.craftDamage(stack) > 0;
    }

    /** Read-only view of a stack's per-stack material amounts; callers must never mutate the returned map. */
    private Map<GTMaterial, Long> inputAmounts(ItemStack stack) {
        if (stack.isEmpty() || stack.hasCraftingRemainingItem() || ItemMaterialRegistry.hasStoredContents(stack))
            return Map.of();
        var item = stack.getItem();
        if (!stack.isDamageableItem() && ItemMaterialRuntimeFacts.compositionDurability(stack) != null) return Map.of();
        var baseOrRes = baseOrResolvedAmounts(item);
        if (baseOrRes == null) return null;
        if (baseOrRes.isEmpty()) return Map.of();
        // A recipe can accept worn armor. Its last usable point is the guaranteed contribution.
        if (stack.isDamageableItem()) {
            var data = baseOrResolved(item);
            var composition = ItemCompositionScaling.scale(data, 1, stack.getMaxDamage());
            var amount = amounts(composition);
            if (stack.getCount() != 1) {
                try {
                    int count = stack.getCount();
                    amount.replaceAll((material, value) -> Math.multiplyExact(value, count));
                } catch (ArithmeticException overflow) {
                    return Map.of();
                }
            }
            return amount;
        }
        int count = stack.getCount();
        if (count == 1) return baseOrRes;
        var scaled = new HashMap<GTMaterial, Long>(baseOrRes.size() * 2);
        try {
            for (var entry : baseOrRes.entrySet()) {
                scaled.put(entry.getKey(), Math.multiplyExact(entry.getValue(), count));
            }
            return scaled;
        } catch (ArithmeticException overflow) {
            return Map.of();
        }
    }

    private Optional<ItemComposition> baseComposition(Item item) {
        var cached = baseCache.get(item);
        if (cached != null) return cached;
        var loaded = baseCompositions.apply(item);
        baseCache.put(item, loaded);
        return loaded;
    }

    /** Read-only cached amounts for base or currently resolved items; callers must never mutate it. */
    private Map<GTMaterial, Long> baseOrResolvedAmounts(Item item) {
        var base = baseComposition(item);
        if (base.isPresent()) {
            var cached = baseAmountsCache.get(item);
            if (cached != null) return cached;
            var map = amounts(base.get());
            baseAmountsCache.put(item, map);
            return map;
        }
        if (!hasProduction.contains(item)) return Map.of();
        return resolvedAmounts.get(item);
    }

    private ItemComposition baseOrResolved(Item item) {
        var base = baseComposition(item);
        if (base.isPresent()) return base.get();
        if (!hasProduction.contains(item)) return EMPTY_COMPOSITION;
        return resolved.get(item);
    }

    private ItemComposition originalComposition(Item item) {
        var parts = RecipeCompositionItems.originalInputs(item);
        if (parts.isEmpty()) return null;
        var inputs = new ArrayList<MaterialComponent>();
        for (var stack : parts) {
            var data = inputAmounts(stack);
            if (data == null) return null;
            inputs.addAll(components(data));
        }
        var source = "GT6 construction inputs for " + BuiltInRegistries.ITEM.getKey(item);
        return ReversibleCraftingData.perItem(inputs, 1, source);
    }

    private static boolean hasMaterialInputDisplay(Recipe recipe) {
        for (int i = 0; i < recipe.itemInputs.length; i++) if (recipe.materialInputDisplay(i) != null) return true;
        return false;
    }

    private GTMaterial materialDisplayTarget(Recipe.MaterialInputDisplay unit) {
        if (unit.alternatives().isEmpty()) return null;
        GTMaterial target = null;
        for (var stack : unit.alternatives()) {
            var data = baseComposition(stack.getItem()).orElse(null);
            if (data == null || data.components().size() != 1) return null;
            var material = data.components().get(0).material().resolve();
            if (target == null) target = material;
            else if (target != material) return null;
        }
        return target;
    }

    /** Read-only shared minimum across alternatives; callers must never mutate the returned map. */
    private Map<GTMaterial, Long> common(List<Map<GTMaterial, Long>> alternatives) {
        if (alternatives.isEmpty()) return Map.of();
        if (alternatives.size() == 1) return alternatives.get(0);
        Map<GTMaterial, Long> exact = null;
        for (var option : alternatives) {
            if (option.isEmpty()) return Map.of();
            exact = minimum(exact, option);
        }
        if (exact == null) return Map.of();
        var remainders = new ArrayList<Map<GTMaterial, Long>>(alternatives.size());
        for (var option : alternatives) {
            if (option.size() == exact.size() && option.equals(exact)) return exact;
            var remainder = new HashMap<GTMaterial, Long>();
            for (var entry : option.entrySet()) {
                long amount = entry.getValue() - exact.getOrDefault(entry.getKey(), 0L);
                if (amount > 0) remainder.put(entry.getKey(), amount);
            }
            if (remainder.isEmpty()) return exact;
            remainders.add(remainder);
        }
        mergeGrouped(exact, remainders, specificCommonMaterials);
        mergeGrouped(exact, remainders, broadCommonMaterials);
        return exact;
    }

    private static void mergeGrouped(
            Map<GTMaterial, Long> exact, List<Map<GTMaterial, Long>> remainders, Map<GTMaterial, GTMaterial> groupMap) {
        Map<GTMaterial, Long> equivalent = null;
        for (var remainder : remainders) {
            var grouped = new HashMap<GTMaterial, Long>();
            for (var entry : remainder.entrySet()) {
                var canonical = groupMap.get(entry.getKey());
                if (canonical != null && entry.getValue() > 0)
                    grouped.merge(canonical, entry.getValue(), Math::addExact);
            }
            equivalent = minimum(equivalent, grouped);
            if (equivalent.isEmpty()) return;
        }
        if (equivalent == null || equivalent.isEmpty()) return;
        for (var entry : equivalent.entrySet()) exact.merge(entry.getKey(), entry.getValue(), Math::addExact);
        for (var remainder : remainders) {
            for (var matched : equivalent.entrySet()) {
                long toConsume = matched.getValue();
                var canonical = matched.getKey();
                var it = remainder.entrySet().iterator();
                while (it.hasNext() && toConsume > 0) {
                    var entry = it.next();
                    if (groupMap.get(entry.getKey()) != canonical) continue;
                    long take = Math.min(entry.getValue(), toConsume);
                    toConsume -= take;
                    long left = entry.getValue() - take;
                    if (left == 0) it.remove();
                    else entry.setValue(left);
                }
            }
        }
    }

    private static Map<GTMaterial, GTMaterial> specificCommonMaterials() {
        // GT6 reversing groups supply a common recovery target when the original input type varies.
        // Narrower groups (Steel, Wood) resolve before the broader Iron-or-Steel fallback.
        var materials = new HashMap<GTMaterial, GTMaterial>();
        bindGroup(materials, MaterialGroups.Rubber, "Rubber");
        bindGroup(materials, MaterialGroups.Plastic, "Plastic");
        bindGroup(materials, MaterialGroups.PlasticHard, "Plastic");
        bindGroup(materials, MaterialGroups.Cu, "Copper");
        bindGroup(materials, MaterialGroups.W, "Tungsten");
        bindGroup(materials, MaterialGroups.Steel, "Steel");
        bindGroup(materials, MaterialGroups.Wood, "Wood");
        bindGroup(materials, MaterialGroups.WoodNormal, "Wood");
        bindGroup(materials, MaterialGroups.WoodUntreated, "Wood");
        bindGroup(materials, MaterialGroups.WoodTreated, "Wood");
        bindGroup(materials, MaterialGroups.WoodMagical, "Wood");
        materials.putAll(ElectronicsRecipes.circuitCrystalRecoveryMaterials());
        var silica = GTMaterialRegistry.get("SiliconDioxide");
        for (String name : List.of("NetherQuartz", "MilkyQuartz", "CertusQuartz", "SiliconDioxide"))
            materials.put(GTMaterialRegistry.get(name), silica);
        var clay = GTMaterialRegistry.get("Clay");
        materials.put(clay, clay);
        for (var row : DiggableRecipes.packable())
            if (row.block().startsWith("clay_")) materials.put(row.material(), clay);
        return materials;
    }

    private static Map<GTMaterial, GTMaterial> broadCommonMaterials() {
        var materials = new HashMap<GTMaterial, GTMaterial>();
        bindGroup(materials, MaterialGroups.Iron, "Iron");
        return materials;
    }

    private static void bindGroup(Map<GTMaterial, GTMaterial> materials, GTMaterial group, String target) {
        var material = GTMaterialRegistry.get(target);
        for (var member : MaterialGroups.members(group)) materials.put(member, material);
    }

    private static Map<GTMaterial, Long> amounts(ItemComposition data) {
        var result = new HashMap<GTMaterial, Long>();
        for (var component : data.components()) result.put(component.material(), component.amount());
        return result;
    }

    private static Map<GTMaterial, Long> minimum(Map<GTMaterial, Long> common, Map<GTMaterial, Long> other) {
        if (common == null) return new HashMap<>(other);
        common.keySet().retainAll(other.keySet());
        common.replaceAll((material, amount) -> Math.min(amount, other.get(material)));
        return common;
    }

    private static List<MaterialComponent> components(Map<GTMaterial, Long> amounts) {
        return amounts.entrySet().stream()
                .sorted(Map.Entry.comparingByKey(Comparator.comparing(GTMaterial::getName)))
                .map(entry -> MaterialComponent.of(entry.getKey(), entry.getValue()))
                .toList();
    }
}

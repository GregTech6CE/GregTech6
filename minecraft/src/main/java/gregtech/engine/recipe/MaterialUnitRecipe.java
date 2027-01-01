package gregtech.engine.recipe;

import gregtech.api.addon.recipe.MaterialUnitIngredient.Rounding;
import gregtech.api.material.GTMaterial;
import gregtech.bridge.stack.StackData;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.material.ItemMaterialRegistry;
import gregtech.engine.material.MaterialEquivalence;
import java.util.*;
import java.util.function.Predicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** A compact material rule. Only the requested physical batch is instantiated, never the form matrix. */
public final class MaterialUnitRecipe {
    private record Source(ItemStack stack, long units, Predicate<ItemStack> guard, long ticks, int fluidAmount) {}

    private static final Predicate<ItemStack> ORDINARY_SOURCE =
            stack -> !stack.isDamaged() && StackData.hasOnlyCosmeticData(stack);
    private Map<Item, Source> sources = new LinkedHashMap<>();

    /** Bootstrap-scoped interning; only immutable proofs with identical eligibility are shared. */
    public static final class SourcePool {
        private record Key(Item item, int count, long units, Predicate<ItemStack> guard, long ticks, int fluidAmount) {}

        private record Shared(Map<Item, Source> sources, List<ItemStack> stacks) {}

        private final Map<Key, Source> values = new HashMap<>();
        private final Map<Set<Key>, Shared> sets = new HashMap<>();

        private Shared share(Map<Item, Source> source) {
            var keys = new HashSet<Key>();
            for (var entry : source.entrySet()) {
                var value = entry.getValue();
                // Stack data is part of a proof and must not be discarded by an identity-only pool.
                if (!ItemStack.matches(value.stack.copyWithCount(1), new ItemStack(entry.getKey())))
                    return freeze(source);
                var key = new Key(
                        entry.getKey(),
                        value.stack.getCount(),
                        value.units,
                        value.guard,
                        value.ticks,
                        value.fluidAmount);
                keys.add(key);
                values.putIfAbsent(key, value);
            }
            return sets.computeIfAbsent(Set.copyOf(keys), ignored -> {
                var canonical = new LinkedHashMap<Item, Source>();
                for (var key : keys) canonical.put(key.item, values.get(key));
                return freeze(canonical);
            });
        }

        private static Shared freeze(Map<Item, Source> source) {
            var frozen = Collections.unmodifiableMap(new LinkedHashMap<>(source));
            // A viewer lists eligible identities. Quantities belong to the resolved batch.
            // Freeze once per proof set so every mold sharing it can reuse the same list.
            var members = frozen.values().stream()
                    .map(value -> value.stack.copyWithCount(1))
                    .sorted(Comparator.comparing(stack -> BuiltInRegistries.ITEM.getKey(stack.getItem())))
                    .toList();
            return new Shared(frozen, List.copyOf(members));
        }
    }

    public final Recipe template;
    public final GTMaterial material;
    public final int inputIndex;
    public final long units;
    public final Rounding rounding;
    private RecipeMap owner;

    public MaterialUnitRecipe(Recipe template, int inputIndex, GTMaterial material, long units, Rounding rounding) {
        if (template == null
                || material == null
                || units <= 0
                || rounding == null
                || inputIndex < 0
                || inputIndex >= template.itemInputs.length
                || template.isCatalystInput(inputIndex)) throw new IllegalArgumentException("Material unit recipe");
        this.template = template;
        this.inputIndex = inputIndex;
        this.material = material.resolve();
        this.units = units;
        this.rounding = rounding;
    }

    public MaterialUnitRecipe source(ItemStack stack, long weight) {
        return source(stack, weight, ORDINARY_SOURCE, 0, 0);
    }

    /** Existing thermal proofs and batch timings survive compression instead of broadening eligibility. */
    public MaterialUnitRecipe source(
            ItemStack stack, long weight, Predicate<ItemStack> guard, long ticks, int fluidAmount) {
        if (stack.isEmpty() || weight <= 0 || guard == null) throw new IllegalArgumentException("Material source");
        if (owner != null) throw new IllegalStateException("Configure sources before publishing");
        sources.putIfAbsent(stack.getItem(), new Source(stack.copy(), weight, guard, ticks, fluidAmount));
        return this;
    }

    public Recipe publish(RecipeMap map) {
        return publish(map, null);
    }

    public Recipe publish(RecipeMap map, SourcePool pool) {
        if (owner != null || sources.isEmpty())
            throw new IllegalStateException("Empty or already published material rule");
        owner = map;
        var shared = pool == null ? SourcePool.freeze(sources) : pool.share(sources);
        sources = shared.sources;
        template.withMaterialInputDisplay(inputIndex, units, shared.stacks, rounding);
        if (map.addRecipe(template, RecipeMap.Registration.DISPLAY) == null) {
            owner = null;
            return null;
        }
        MaterialUnitRecipeIndex.of(map).add(this);
        return template;
    }

    public void remove() {
        if (owner == null) return;
        owner.unlink(template);
        MaterialUnitRecipeIndex.of(owner).remove(this);
        owner = null;
    }

    boolean active() {
        return owner != null && template.enabled && owner.recipeRows.contains(template);
    }

    Set<Item> sourceItems() {
        return sources.keySet();
    }

    private Source source(ItemStack stack) {
        Source direct = sources.get(stack.getItem());
        if (direct != null) return direct;
        for (Source source : sources.values())
            if (MaterialEquivalence.canSubstitute(source.stack, stack)) return source;
        return null;
    }

    boolean accepts(ItemStack stack) {
        if (!active() || stack.isEmpty() || ItemMaterialRegistry.hasStoredContents(stack)) return false;
        if (template.hasRuntimeResolver()) return template.matchesItemInput(inputIndex, stack);
        Source source = source(stack);
        return source != null && source.guard.test(stack) && RecipeInputs.matches(source.stack, stack);
    }

    Recipe resolve(ItemStack offered) {
        if (!accepts(offered)) return null;
        if (template.hasRuntimeResolver()) return template.resolveRuntime(List.of(offered));
        Source source = source(offered);
        try {
            var quantities = new ArrayList<Long>();
            for (var output : template.itemOutputs) if (!output.isEmpty()) quantities.add((long) output.getCount());
            for (var output : template.fluidOutputs) if (!output.isEmpty()) quantities.add(output.amount());
            for (int i = 0; i < template.itemInputs.length; i++)
                if (i != inputIndex && !template.isCatalystInput(i))
                    quantities.add((long) template.itemInputs[i].getCount());
            for (int i = 0; i < template.fluidInputs.length; i++)
                if (!template.isCatalystFluidInput(i) && !template.isPresenceFluidInput(i))
                    quantities.add(template.fluidInputs[i].amount());
            MaterialUnitBatch batch = rounding == Rounding.WHOLE_OUTPUTS
                    ? MaterialUnitBatch.wholeOutputs(source.units, units)
                    : MaterialUnitBatch.exactRatio(
                            source.units,
                            units,
                            quantities.stream().mapToLong(Long::longValue).toArray());
            if (batch == null) return null;
            // A reviewed thermal input can keep its original batch and rounded duration exactly.
            boolean thermal = source.fluidAmount > 0;
            var inputs = new ItemStack[template.itemInputs.length];
            for (int i = 0; i < inputs.length; i++) {
                var original = template.itemInputs[i];
                inputs[i] = i == inputIndex
                        ? offered.copyWithCount(thermal ? source.stack.getCount() : batch.inputCount())
                        : original.copyWithCount(
                                template.isCatalystInput(i)
                                        ? original.getCount()
                                        : Math.toIntExact(batch.scale(original.getCount(), false)));
            }
            var outputs = new ArrayList<ItemStack>();
            var chances = new ArrayList<Long>();
            for (int i = 0; i < template.itemOutputs.length; i++) {
                var original = template.itemOutputs[i];
                long count = batch.scale(original.getCount(), false);
                if (count > 128) return null;
                while (count > 0) {
                    int part = (int) Math.min(original.getMaxStackSize(), count);
                    outputs.add(original.copyWithCount(part));
                    chances.add((long) template.getOutputChance(i));
                    count -= part;
                }
            }
            if (outputs.size() > owner.itemOutputSlots) return null;
            var fluidInputs = new FluidAmount[template.fluidInputs.length];
            for (int i = 0; i < fluidInputs.length; i++) {
                fluidInputs[i] = template.fluidInputs[i];
                if (!template.isCatalystFluidInput(i) && !template.isPresenceFluidInput(i))
                    fluidInputs[i] =
                            fluidInputs[i].withAmount(Math.toIntExact(batch.scale(fluidInputs[i].amount(), false)));
            }
            var fluidOutputs = new FluidAmount[template.fluidOutputs.length];
            for (int i = 0; i < fluidOutputs.length; i++) {
                fluidOutputs[i] = template.fluidOutputs[i].withAmount(
                        thermal
                                ? source.fluidAmount
                                : Math.toIntExact(batch.scale(template.fluidOutputs[i].amount(), false)));
            }
            long ticks = thermal ? source.ticks : Math.max(1, batch.scale(template.durationTicks, true));
            var result = new Recipe(
                            inputs,
                            outputs.toArray(ItemStack[]::new),
                            chances.stream().mapToLong(Long::longValue).toArray(),
                            fluidInputs,
                            fluidOutputs,
                            ticks,
                            template.energyPerTick,
                            template.specialValue)
                    .withCatalystInputs(template.explicitCatalystInputs())
                    .withCatalystFluidInputs(template.explicitCatalystFluidInputs())
                    .withPresenceFluidInputs(template.explicitPresenceFluidInputs())
                    .withEmptyContainerInputs()
                    .withPriority(template.priority);
            if (!template.source.isEmpty()) result.withSource(template.source);
            result.recoveryOwnership = template.recoveryOwnership;
            result.explicitCatalystsOnly = template.explicitCatalystsOnly;
            result.exactItemInputs = template.exactItemInputs;
            result.physicalItemInputs = template.physicalItemInputs;
            result.needsEmptyOutput = template.needsEmptyOutput;
            result.materialRecovery = template.materialRecovery;
            result.withItemInputGuard(
                    inputIndex,
                    stack -> active()
                            && stack.is(inputs[inputIndex].getItem())
                            && StackData.sameData(inputs[inputIndex], stack)
                            && !ItemMaterialRegistry.hasStoredContents(stack)
                            && source.guard.test(stack)
                            && RecipeInputs.matches(source.stack, stack));
            for (int i = 0; i < inputs.length; i++) if (i != inputIndex) result.copyItemInputRules(template, i);
            template.fluidChoices().forEach(result::withFluidChoices);
            return result;
        } catch (ArithmeticException tooLarge) {
            return null;
        }
    }
}

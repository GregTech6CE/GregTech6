package gregtech.engine.recipe;

import gregtech.api.addon.platform.AddonRecipes.InputChoices;
import gregtech.engine.fluid.FluidAmount;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;

/**
 * GT6 recipe data container.
 *
 * <p>1.20.1 port of {@code gregapi.recipes.Recipe}. Holds input/output items
 * and fluids, processing duration, energy cost, and output chances.</p>
 */
public class Recipe {
    private static final ItemStack[] NO_ITEMS = new ItemStack[0];
    private static final FluidAmount[] NO_FLUIDS = new FluidAmount[0];
    private static final long[] NO_CHANCES = new long[0];

    private Map<Integer, InputChoices<Item>> itemChoices = Map.of();
    private Map<Integer, InputChoices<Fluid>> fluidChoices = Map.of();

    /** Representatives retain amounts and layout. One public tag or a local union defines acceptance. */
    public Recipe withItemTagInput(int index, ResourceLocation id) {
        return withItemChoices(index, InputChoices.tagged(TagKey.create(Registries.ITEM, id)));
    }

    public Recipe withFluidTagInput(int index, ResourceLocation id) {
        return withFluidChoices(index, InputChoices.tagged(TagKey.create(Registries.FLUID, id)));
    }

    public Recipe withItemChoices(int index, InputChoices<Item> choices) {
        if (index < 0 || index >= itemInputs.length || itemInputs[index].isEmpty())
            throw new IllegalArgumentException("Item choice input " + index);
        itemChoices = withChoices(itemChoices, index, choices);
        return this;
    }

    public Recipe withFluidChoices(int index, InputChoices<Fluid> choices) {
        if (index < 0 || index >= fluidInputs.length || fluidInputs[index].isEmpty())
            throw new IllegalArgumentException("Fluid choice input " + index);
        fluidChoices = withChoices(fluidChoices, index, choices);
        return this;
    }

    private static <T> Map<Integer, InputChoices<T>> withChoices(
            Map<Integer, InputChoices<T>> current, int index, InputChoices<T> choices) {
        if (current.isEmpty()) return Map.of(index, choices);
        var copy = new HashMap<>(current);
        copy.put(index, choices);
        return Map.copyOf(copy);
    }

    public Map<Integer, InputChoices<Item>> itemChoices() {
        return itemChoices;
    }

    public Map<Integer, InputChoices<Fluid>> fluidChoices() {
        return fluidChoices;
    }

    public InputChoices<Item> itemChoices(int index) {
        return itemChoices.get(index);
    }

    public InputChoices<Fluid> fluidChoices(int index) {
        return fluidChoices.get(index);
    }

    public TagKey<Item> itemTag(int index) {
        var choices = itemChoices(index);
        return choices == null ? null : choices.singleTag();
    }

    public TagKey<Fluid> fluidTag(int index) {
        var choices = fluidChoices(index);
        return choices == null ? null : choices.singleTag();
    }

    public boolean hasItemAlternatives(int index) {
        return itemChoices.containsKey(index) && itemTag(index) == null;
    }

    public boolean hasFluidAlternatives(int index) {
        return fluidChoices.containsKey(index) && fluidTag(index) == null;
    }

    public boolean hasGroupedInputs() {
        return !itemChoices.isEmpty() || !fluidChoices.isEmpty();
    }

    public boolean matchesFluidInput(int index, FluidAmount available) {
        if (index < 0
                || index >= fluidInputs.length
                || available == null
                || available.isEmpty()
                || fluidInputs[index] == null
                || fluidInputs[index].isEmpty()) return false;
        var choices = fluidChoices(index);
        return choices == null
                ? RecipeInputs.sameFluid(available, fluidInputs[index])
                : choices.accepts(available.fluid().builtInRegistryHolder());
    }

    public java.util.List<FluidAmount> viewerFluidInputAlternatives(int index) {
        return fluidInputMembers(index);
    }

    public java.util.List<FluidAmount> fluidInputMembers(int index) {
        var group = fluidChoices(index);
        if (group == null) return java.util.List.of(fluidInputs[index]);
        var choices = new java.util.ArrayList<FluidAmount>();
        for (var fluid : group.members(BuiltInRegistries.FLUID))
            if (fluid != net.minecraft.world.level.material.Fluids.EMPTY)
                choices.add(FluidAmount.of(fluid, fluidInputs[index].amount()));
        return java.util.List.copyOf(choices);
    }

    public record MaterialInputDisplay(
            long amount,
            java.util.List<ItemStack> alternatives,
            gregtech.api.addon.recipe.MaterialUnitIngredient.Rounding rounding) {
        public MaterialInputDisplay {
            if (amount <= 0) throw new IllegalArgumentException("Material input amount");
            alternatives = java.util.List.copyOf(alternatives);
        }
    }

    private java.util.Map<Integer, MaterialInputDisplay> materialInputDisplays = java.util.Map.of();
    /** A unit icon describes a rule; its physical input is resolved to a whole-item batch at runtime. */
    public Recipe withMaterialInputDisplay(
            int index,
            long amount,
            java.util.List<ItemStack> alternatives,
            gregtech.api.addon.recipe.MaterialUnitIngredient.Rounding rounding) {
        if (index < 0 || index >= itemInputs.length || itemInputs[index].isEmpty())
            throw new IllegalArgumentException("Material display slot");
        var displays = new java.util.HashMap<>(materialInputDisplays);
        displays.put(index, new MaterialInputDisplay(amount, alternatives, rounding));
        materialInputDisplays = java.util.Map.copyOf(displays);
        return this;
    }

    public MaterialInputDisplay materialInputDisplay(int index) {
        return materialInputDisplays.get(index);
    }

    public java.util.Map<Integer, gregtech.api.addon.recipe.MaterialUnitIngredient> materialDeclarations =
            java.util.Map.of();

    public final ItemStack[] itemInputs;
    public final ItemStack[] itemOutputs;
    public final FluidAmount[] fluidInputs;
    public final FluidAmount[] fluidOutputs;
    public final long[] outputChances;
    public final long[] maxOutputChances;
    public final long durationTicks;
    public final long energyPerTick;
    public final long specialValue;

    public boolean enabled = true;
    public boolean hidden;
    public boolean fakeRecipe;
    public boolean canBeBuffered = true;
    public boolean needsEmptyOutput;
    public boolean materialRecovery;
    public boolean requiresEmptyContainerInputs;
    /** Unlike exactItemInputs this restricts identity, not custom names or other stack data. */
    boolean physicalItemInputs;
    /** Blueprint recipes require exact stack data and only their explicit retained inputs. */
    public boolean exactItemInputs, explicitCatalystsOnly;

    /**
     * Explicit selection order among rows that could otherwise match the same machine input.
     * A higher value wins regardless of registration order; equal priorities keep the row that the
     * map registered first. Every row defaults to zero, so built-in content is unaffected until a
     * producer states its intent.
     */
    public long priority;

    /**
     * Structured recovery ownership. Generic rows are fallback rows for an input family; explicit
     * rows are returned by the producer that owns the more specific receiver or form.
     */
    public RecoveryOwnership recoveryOwnership;

    public record RecoveryOwnership(String family, Scope scope) {
        public enum Scope {
            GENERIC,
            EXPLICIT
        }

        public RecoveryOwnership {
            if (family == null || family.isBlank() || scope == null)
                throw new IllegalArgumentException("Recovery ownership");
        }
    }

    /**
     * Which producer published this row ({@code datapack:<id>}, {@code addon}); empty means the
     * built-in content tables. Diagnostics and the recipe dump read it; it never participates in
     * matching.
     */
    public String source = "";

    /**
     * Map-assigned publication order. Used only as the deterministic tie-breaker between rows of
     * equal priority, replacing the accidental ordering of the backing collection.
     */
    long registrationOrder = -1L;

    public Recipe withMaterialRecovery() {
        materialRecovery = true;
        requiresEmptyContainerInputs = true;
        return this;
    }

    public Recipe withEmptyContainerInputs() {
        requiresEmptyContainerInputs = true;
        return this;
    }

    /** Marks the explicit selection order; see {@link #priority}. */
    public Recipe withPriority(long priority) {
        this.priority = priority;
        return this;
    }

    /** Marks generic or explicit recovery ownership; see {@link #recoveryOwnership}. */
    public Recipe withRecoveryOwnership(String family, RecoveryOwnership.Scope scope) {
        recoveryOwnership = new RecoveryOwnership(family, scope);
        return this;
    }

    /** Records the producing entry point; see {@link #source}. */
    public Recipe withSource(String source) {
        this.source = source == null ? "" : source;
        return this;
    }

    public Recipe(
            ItemStack[] itemInputs,
            ItemStack[] itemOutputs,
            long[] outputChances,
            FluidAmount[] fluidInputs,
            FluidAmount[] fluidOutputs,
            long durationTicks,
            long energyPerTick,
            long specialValue) {
        this.itemInputs = itemInputs != null ? itemInputs : NO_ITEMS;
        this.itemOutputs = itemOutputs != null ? itemOutputs : NO_ITEMS;
        for (int i = 0; i < this.itemOutputs.length; i++) {
            if (this.itemOutputs[i] != null)
                this.itemOutputs[i] =
                        gregtech.content.block.misc.LegacyConstructionBlockItem.canonical(this.itemOutputs[i]);
        }
        this.fluidInputs = fluidInputs != null ? fluidInputs : NO_FLUIDS;
        this.fluidOutputs = fluidOutputs != null ? fluidOutputs : NO_FLUIDS;
        this.outputChances = outputChances != null
                ? outputChances
                : this.itemOutputs.length == 0 ? NO_CHANCES : new long[this.itemOutputs.length];
        this.maxOutputChances = this.outputChances.length == 0 ? NO_CHANCES : new long[this.outputChances.length];
        for (int i = 0; i < this.outputChances.length; i++) {
            if (this.outputChances[i] <= 0) this.outputChances[i] = 10000;
            this.maxOutputChances[i] = 10000;
        }
        this.durationTicks = Math.max(1, durationTicks);
        this.energyPerTick = energyPerTick;
        this.specialValue = specialValue;
    }

    /** Allocated on the first mark; unmarked recipes keep every group absent. */
    private RecipeInputMarks catalystInputs;

    private java.util.Map<Integer, java.util.function.Predicate<ItemStack>> sameItemInputPredicates =
            java.util.Map.of();
    private java.util.Map<Integer, java.util.function.Predicate<ItemStack>> itemInputGuards = java.util.Map.of();

    /** Builds the executable row for a state-dependent stack, currently damaged recovery items. */
    @FunctionalInterface
    public interface RuntimeResolver {
        @javax.annotation.Nullable
        Recipe resolve(java.util.List<ItemStack> inputs);
    }

    private RuntimeResolver runtimeResolver;

    /**
     * Adds a runtime row builder without changing static viewer/map identity. The caller keeps the
     * template's ownership, priority and source on the returned row.
     */
    public Recipe withRuntimeResolver(RuntimeResolver resolver) {
        runtimeResolver = java.util.Objects.requireNonNull(resolver, "runtime resolver");
        return this;
    }

    public boolean hasRuntimeResolver() {
        return runtimeResolver != null;
    }

    @javax.annotation.Nullable
    public Recipe resolveRuntime(java.util.List<ItemStack> inputs) {
        return runtimeResolver == null ? null : runtimeResolver.resolve(inputs);
    }

    /**
     * Adds a restriction after ordinary ingredient matching, retaining material/tag aliases and any
     * same-item predicate. Configure the normalized recipe before publishing it. Guards must not
     * mutate stacks and are evaluated live for admission, lookup and consumption, never cached.
     * Repeated calls for a slot compose restrictions rather than replacing an earlier guard.
     */
    public Recipe withItemInputGuard(int index, java.util.function.Predicate<ItemStack> guard) {
        if (index < 0
                || index >= itemInputs.length
                || itemInputs[index] == null
                || itemInputs[index].isEmpty()
                || guard == null) throw new IllegalArgumentException("Item input guard " + index);
        var guards = new java.util.HashMap<>(itemInputGuards);
        guards.merge(index, guard, (previous, added) -> previous.and(added));
        itemInputGuards = java.util.Map.copyOf(guards);
        return this;
    }

    public boolean hasItemInputGuard(int index) {
        return itemInputGuards.containsKey(index);
    }

    boolean hasItemInputGuards() {
        return !itemInputGuards.isEmpty();
    }

    /**
     * Replace only this input's stack-data comparison, never its Item identity or consumption gates.
     * Configure the final, normalized recipe before publishing it to a map. Predicates must not mutate
     * the offered stack; they are evaluated again for each candidate slot, including consumption.
     */
    public Recipe withSameItemInputPredicate(int index, java.util.function.Predicate<ItemStack> predicate) {
        if (index < 0
                || index >= itemInputs.length
                || itemInputs[index] == null
                || itemInputs[index].isEmpty()
                || predicate == null) throw new IllegalArgumentException("Item input predicate " + index);
        var predicates = new java.util.HashMap<>(sameItemInputPredicates);
        predicates.put(index, predicate);
        sameItemInputPredicates = java.util.Map.copyOf(predicates);
        return this;
    }

    public boolean hasSameItemInputPredicate(int index) {
        return sameItemInputPredicates.containsKey(index);
    }

    boolean hasSameItemInputPredicates() {
        return !sameItemInputPredicates.isEmpty();
    }

    /** Viewers must not advertise automatic aliases for slots with their own acceptance policy. */
    public boolean allowsViewerAliases(int index) {
        return !physicalItemInputs
                && !exactItemInputs
                && !hasSameItemInputPredicate(index)
                && !hasItemInputGuard(index);
    }

    /** Identity check shared by the exact lookup stage and its candidate filter. */
    boolean acceptsItemIdentity(int index, ItemStack available) {
        var group = itemChoices(index);
        return group == null
                ? itemInputs[index].is(available.getItem())
                : group.accepts(available.getItem().builtInRegistryHolder());
    }

    /** Count-independent ingredient match. Exact-input, catalyst and recovery rules remain in Matcher. */
    public boolean matchesItemInput(int index, ItemStack available) {
        if (index < 0 || index >= itemInputs.length || available == null || available.isEmpty()) return false;
        ItemStack required = itemInputs[index];
        if (required == null || required.isEmpty()) return false;
        var predicate = sameItemInputPredicates.get(index);
        var choices = itemChoices(index);
        if (choices == null && predicate == null) {
            if (physicalItemInputs && !available.is(required.getItem())) return false;
            if (!RecipeInputs.matches(required, available)) return false;
        } else {
            if (!acceptsItemIdentity(index, available)) return false;
            // Only concrete inputs and legacy single tags derive container restrictions from their stack.
            if (!hasItemAlternatives(index) && !RecipeInputs.emptyContainerMatches(required, available)) return false;
            if (predicate != null && !predicate.test(available)) return false;
        }
        var guard = itemInputGuards.get(index);
        return guard == null || guard.test(available);
    }

    /** Batches keep the template's restrictions without matching the same ingredient a second time. */
    void copyItemInputRules(Recipe template, int index) {
        if (template.itemChoices(index) != null) withItemChoices(index, template.itemChoices(index));
        if (template.hasSameItemInputPredicate(index))
            withSameItemInputPredicate(index, template.sameItemInputPredicates.get(index));
        if (template.hasItemInputGuard(index)) withItemInputGuard(index, template.itemInputGuards.get(index));
    }

    private java.util.Map<Integer, java.util.List<ItemStack>> viewerInputAlternatives = java.util.Map.of();
    /** Informational choices for one displayed slot; this never broadens machine matching. */
    public Recipe withViewerInputAlternatives(int index, java.util.List<ItemStack> alternatives) {
        if (index < 0 || index >= itemInputs.length || alternatives.isEmpty())
            throw new IllegalArgumentException("Viewer input " + index);
        if (viewerInputAlternatives.isEmpty()) viewerInputAlternatives = new java.util.HashMap<>();
        viewerInputAlternatives.put(
                index, alternatives.stream().map(ItemStack::copy).toList());
        return this;
    }
    /** Machine inputs only. Display hints can include stacks the machine does not accept. */
    public java.util.List<ItemStack> itemInputMembers(int index) {
        var group = itemChoices(index);
        if (group == null) return java.util.List.of(itemInputs[index]);
        var choices = new java.util.ArrayList<ItemStack>();
        var guard = itemInputGuards.get(index);
        for (var item : group.members(BuiltInRegistries.ITEM)) {
            if (item == net.minecraft.world.item.Items.AIR) continue;
            var stack = new ItemStack(item, itemInputs[index].getCount());
            if (guard == null || guard.test(stack)) choices.add(stack);
        }
        return java.util.List.copyOf(choices);
    }

    public java.util.List<ItemStack> viewerInputAlternatives(int index) {
        if (itemChoices.containsKey(index)) return itemInputMembers(index);
        var stored = viewerInputAlternatives.get(index);
        if (stored == null)
            return allowsViewerAliases(index)
                    ? gregtech.content.block.misc.LegacyConstructionBlockItem.ingredientAlternatives(itemInputs[index])
                    : java.util.List.of();
        return stored.stream().map(ItemStack::copy).toList();
    }

    private java.util.Map<Integer, String> viewerInputNotes = java.util.Map.of();

    /** Viewer-only translation key; never stored on an ingredient or used for matching/collisions. */
    public Recipe withViewerInputNote(int index, String translationKey) {
        if (index < 0 || index >= itemInputs.length || translationKey == null || translationKey.isBlank())
            throw new IllegalArgumentException("Viewer input note " + index);
        var notes = new java.util.HashMap<>(viewerInputNotes);
        notes.put(index, translationKey);
        viewerInputNotes = java.util.Map.copyOf(notes);
        return this;
    }

    public String viewerInputNote(int index) {
        return viewerInputNotes.getOrDefault(index, "");
    }

    /** Mark non-consumable lenses/etc. before publishing this recipe to a map. */
    public Recipe withCatalystInputs(int... indices) {
        for (int index : indices) {
            if (index < 0 || index >= itemInputs.length) throw new IllegalArgumentException("Catalyst input " + index);
            if (catalystInputs == null) catalystInputs = new RecipeInputMarks();
            catalystInputs.set(index);
        }
        return this;
    }

    public boolean isCatalystInput(int index) {
        boolean marked = catalystInputs != null && catalystInputs.get(index);
        boolean itemCatalyst = !marked
                && !explicitCatalystsOnly
                && !hasItemAlternatives(index)
                && itemInputs[index].getItem() instanceof RecipeCatalystLike tool
                && tool.isCatalyst();
        return RecipeCatalystInputs.isCatalyst(explicitCatalystsOnly, marked, itemCatalyst);
    }

    /** Indexes passed to {@link #withCatalystInputs(int...)}, in ascending order. Implicit catalyst items are not listed. */
    public int[] explicitCatalystInputs() {
        return catalystInputs == null ? RecipeInputMarks.NO_INDEXES : catalystInputs.toArray();
    }

    private RecipeInputMarks catalystFluidInputs;

    /** Mark fluid inputs that are checked at their declared amount and not drained. */
    public Recipe withCatalystFluidInputs(int... indices) {
        for (int index : indices) {
            if (index < 0 || index >= fluidInputs.length)
                throw new IllegalArgumentException("Catalyst fluid input " + index);
            if (isPresenceFluidInput(index))
                throw new IllegalArgumentException("Fluid input " + index + " is presence-only");
            if (catalystFluidInputs == null) catalystFluidInputs = new RecipeInputMarks();
            catalystFluidInputs.set(index);
        }
        return this;
    }

    public boolean isCatalystFluidInput(int index) {
        return index >= 0
                && index < fluidInputs.length
                && catalystFluidInputs != null
                && catalystFluidInputs.get(index);
    }

    /** Indexes passed to {@link #withCatalystFluidInputs(int...)}, in ascending order. */
    public int[] explicitCatalystFluidInputs() {
        return catalystFluidInputs == null ? RecipeInputMarks.NO_INDEXES : catalystFluidInputs.toArray();
    }

    private RecipeInputMarks presenceFluidInputs;

    /** Presence-only gates use positive native representatives, never zero-sized native stacks. */
    public Recipe withPresenceFluidInputs(int... indices) {
        for (int index : RecipeKeptInputs.normalizeFluids(indices, fluidInputs.length)) {
            if (fluidInputs[index] == null || fluidInputs[index].isEmpty())
                throw new IllegalArgumentException(
                        "Presence fluid input " + index + " needs a positive representative");
            if (isCatalystFluidInput(index))
                throw new IllegalArgumentException("Fluid input " + index + " cannot be both kept and presence-only");
            fluidInputs[index] = fluidInputs[index].withAmount(1);
            if (presenceFluidInputs == null) presenceFluidInputs = new RecipeInputMarks();
            presenceFluidInputs.set(index);
        }
        return this;
    }

    public boolean isPresenceFluidInput(int index) {
        return index >= 0
                && index < fluidInputs.length
                && presenceFluidInputs != null
                && presenceFluidInputs.get(index);
    }

    /** Whether any fluid input is a presence-only gate. */
    boolean hasPresenceFluidInputs() {
        return presenceFluidInputs != null && !presenceFluidInputs.isEmpty();
    }

    public int[] explicitPresenceFluidInputs() {
        return presenceFluidInputs == null ? RecipeInputMarks.NO_INDEXES : presenceFluidInputs.toArray();
    }

    // ── Output helpers ───────────────────────────────────────────────────

    public int getOutputChance(int idx) {
        if (idx < 0 || idx >= outputChances.length) return 10000;
        return (int) outputChances[idx];
    }

    /** GT6 rolls each output item independently, including every parallel operation. */
    public long rollOutputCount(int index, int processes, java.util.function.IntUnaryOperator random) {
        if (index < 0 || index >= itemOutputs.length || processes <= 0) return 0;
        ItemStack output = itemOutputs[index];
        if (output == null || output.isEmpty()) return 0;
        return RecipeChanceRules.rollOutputCount(output.getCount(), getOutputChance(index), processes, random);
    }

    public ItemStack getOutput(int idx) {
        if (idx < 0 || idx >= itemOutputs.length) return ItemStack.EMPTY;
        ItemStack s = itemOutputs[idx];
        return s != null ? s.copy() : ItemStack.EMPTY;
    }

    public FluidAmount getFluidOutput(int idx) {
        if (idx < 0 || idx >= fluidOutputs.length) return FluidAmount.EMPTY;
        FluidAmount f = fluidOutputs[idx];
        return f != null ? f : FluidAmount.EMPTY;
    }

    public FluidAmount getRepresentativeFluidInput(int idx) {
        if (idx < 0 || idx >= fluidInputs.length) return FluidAmount.EMPTY;
        FluidAmount f = fluidInputs[idx];
        return f != null ? f : FluidAmount.EMPTY;
    }
}

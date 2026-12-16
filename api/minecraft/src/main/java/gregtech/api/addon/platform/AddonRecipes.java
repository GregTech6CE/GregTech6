package gregtech.api.addon.platform;

import gregtech.api.addon.platform.internal.AddonPlatform;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.FluidStack;
*///?} else {
import net.minecraftforge.fluids.FluidStack;
//?}
import gregtech.api.addon.recipe.RecipeOutputChances;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.NullUnmarked;
import org.jspecify.annotations.Nullable;

/** Handles for machine recipe maps that already exist, including maps an addon declared. */
public final class AddonRecipes {
    private AddonRecipes() {}

    /** The named map. An unknown name throws {@link IllegalArgumentException}. */
    public static RecipeMap map(String name) {
        RecipeMap map = AddonPlatform.get().map(name);
        if (map == null) throw new IllegalArgumentException("Unknown recipe map: " + name);
        return map;
    }

    public interface Dynamic {
        /**
         * The matching row, or null when this provider does not handle the input.
         * Each call receives unmodifiable lists containing detached stack copies. A provider may
         * inspect or locally modify a stack, but cannot alter the machine or another provider's input.
         * Retaining these snapshots does not give access to later inventory changes.
         */
        @Nullable Line find(List<ItemStack> items, List<FluidStack> fluids);
    }

    /** One machine recipe map. Named {@code RecipeMap} so it does not read as {@link java.util.Map}. */
    public interface RecipeMap {
        String name();

        /** Adds a static row. Null means the map rejected it. */
        @Nullable Line add(Line line);

        /** Replaces one input with a reusable material-unit rule. Null means the map rejected it. */
        @Nullable Line addMaterial(Line line, int inputIndex, gregtech.api.addon.recipe.MaterialUnitIngredient ingredient);

        /** A display row for JEI and EMI. Machines do not craft it. Null means the map rejected it. */
        @Nullable Line addDisplay(Line line);

        /** An existing static row whose inputs this line would cover, or null. */
        @Nullable Line collision(Line line);

        /** True when some static row already consumes this item. */
        boolean hasItemInput(ItemStack stack);

        /** Appends a provider behind the built-in one. A null provider is rejected. */
        void addDynamic(Dynamic provider);

        /**
         * The first matching row, including dynamic providers. Null when nothing matches.
         * This query does not consume or modify the supplied stacks or lists.
         */
        @Nullable Line find(List<ItemStack> items, List<FluidStack> fluids, boolean needsOutputs,
                            int inputSlots, int outputSlots);
    }

    /**
     * Accepted registry identities for a single input slot. One identity must supply the full amount,
     * even across multiple stacks or tanks. Values and tags retain their iteration order. Referenced
     * tags are resolved against the current registry so a reload can change membership.
     *
     * <p>For recipe-local choices the representative supplies only the amount. It contributes no
     * accepted identity or empty-container requirement. Mark retained slots explicitly with
     * {@link Line.Builder#keptInputs(int...)} or {@link Line.Builder#keptFluidInputs(int...)}.
     * A single item tag alone retains the legacy representative-based catalyst and empty-container checks.</p>
     */
    public record InputChoices<T>(Set<T> values, Set<TagKey<T>> tags) {
        public InputChoices {
            if (values.isEmpty() && tags.isEmpty()) throw new IllegalArgumentException("Empty input choices");
            var direct = new LinkedHashSet<T>();
            for (T value : values) {
                if (value instanceof Item item && item == Items.AIR || value instanceof Fluid fluid && fluid == Fluids.EMPTY)
                    throw new IllegalArgumentException("Empty input choice");
                direct.add(Objects.requireNonNull(value));
            }
            var references = new LinkedHashSet<TagKey<T>>();
            for (var tag : tags) {
                Objects.requireNonNull(tag.location(), "Input tag id");
                references.add(tag);
            }
            values = Collections.unmodifiableSet(direct);
            tags = Collections.unmodifiableSet(references);
        }

        public static <T> InputChoices<T> tagged(TagKey<T> tag) {
            return new InputChoices<>(Set.of(), Set.of(tag));
        }

        /** The public tag when it alone defines this input, or null for a recipe-local union. */
        public @Nullable TagKey<T> singleTag() {
            return values.isEmpty() && tags.size() == 1 ? tags.iterator().next() : null;
        }

        public boolean accepts(Holder<T> holder) {
            if (values.contains(holder.value())) return true;
            for (var tag : tags) if (holder.is(tag)) return true;
            return false;
        }

        public Set<T> members(Registry<T> registry) {
            if (tags.isEmpty()) return values;
            var members = new LinkedHashSet<>(values);
            for (var tag : tags)
                for (var holder : registry.getTagOrEmpty(tag)) members.add(holder.value());
            return Collections.unmodifiableSet(members);
        }
    }

    /**
     * An immutable recipe snapshot. Construction and array accessors copy arrays and their stacks;
     * changing a supplied or returned object never changes this row.
     * {@code keptInputs} lists item-input indexes the machine checks for and does not consume.
     * {@code keptFluidInputs} does the same for fluid-input indexes: the declared amount is checked and not drained.
     * {@code presenceFluidInputs} checks only that the original tanks contain that fluid, without reserving any amount.
     * Use positive native representatives for presence gates; native zero-sized stacks lose their fluid identity.
     * Null marks nothing. Kept and presence indexes must not overlap.
     * <p>
     * Every constructor checks that each input amount is positive. {@link #read} is the only path that keeps an
     * empty slot from a row already stored. Array accessors return copies; changing a returned array or stack
     * does not change this row. A duration below one tick is stored as one, and a presence-only fluid input's
     * stored amount is rewritten to one; the presence gate only checks that the fluid is there.
     * <p>
     * New code should build rows through {@link #builder()}; the public constructors and {@code read}
     * overloads exist for the host's own recipe readers.
     */
    @NullUnmarked
    public static final class Line {
        private final ItemStack[] itemInputs;
        private final ItemStack[] itemOutputs;
        private final FluidStack[] fluidInputs;
        private final FluidStack[] fluidOutputs;
        private final long duration;
        private final long energyPerTick;
        private final long special;
        private final int[] outputChances;
        private final int[] keptInputs;
        private final int[] keptFluidInputs;
        private final int[] presenceFluidInputs;
        private final Map<Integer, InputChoices<Item>> itemChoices;
        private final Map<Integer, InputChoices<Fluid>> fluidChoices;

        private java.util.Map<Integer, gregtech.api.addon.recipe.MaterialUnitIngredient> materialInputs = java.util.Map.of();
        public java.util.Map<Integer, gregtech.api.addon.recipe.MaterialUnitIngredient> materialInputs() { return materialInputs; }
        /** Material inputs are rules, never executable unit-item placeholders. */
        public Line withMaterialInput(int index, gregtech.api.addon.recipe.MaterialUnitIngredient ingredient) {
            if (ingredient == null || index < 0 || index >= itemInputs.length || itemChoices.containsKey(index)
                    || java.util.Arrays.stream(keptInputs).anyMatch(value -> value == index))
                throw new IllegalArgumentException("Material input " + index);
            if (!materialInputs.isEmpty() && !materialInputs.containsKey(index))
                throw new IllegalArgumentException("Only one material-unit input is supported per rule");
            var copy = new Line(this, itemChoices, fluidChoices);
            copy.materialInputs = java.util.Map.of(index, ingredient);
            return copy;
        }

        /** Single public tags, keyed by slot. See itemChoices and fluidChoices for all grouped inputs. */
        public Map<Integer, ResourceLocation> itemTags() { return tagIds(itemChoices); }
        public Map<Integer, ResourceLocation> fluidTags() { return tagIds(fluidChoices); }

        private static <T> Map<Integer, ResourceLocation> tagIds(Map<Integer, InputChoices<T>> groups) {
            if (groups.isEmpty()) return Map.of();
            var result = new HashMap<Integer, ResourceLocation>();
            groups.forEach((index, group) -> {
                var tag = group.singleTag();
                if (tag != null) result.put(index, tag.location());
            });
            return Map.copyOf(result);
        }

        public Map<Integer, InputChoices<Item>> itemChoices() { return itemChoices; }
        public Map<Integer, InputChoices<Fluid>> fluidChoices() { return fluidChoices; }

        /** Replace native tags, retaining recipe-local choices on other slots. */
        public Line withInputTags(Map<Integer, ResourceLocation> items, Map<Integer, ResourceLocation> fluids) {
            var newItems = privateChoices(itemChoices);
            var newFluids = privateChoices(fluidChoices);
            items.forEach((slot, id) -> newItems.put(slot, InputChoices.tagged(TagKey.create(Registries.ITEM, id))));
            fluids.forEach((slot, id) -> newFluids.put(slot, InputChoices.tagged(TagKey.create(Registries.FLUID, id))));
            return withInputChoices(newItems, newFluids);
        }

        private static <T> Map<Integer, InputChoices<T>> privateChoices(Map<Integer, InputChoices<T>> groups) {
            var result = new HashMap<>(groups);
            result.values().removeIf(group -> group.singleTag() != null);
            return result;
        }

        /** Replaces all input groups. Slots omitted from the maps keep their concrete stacks. */
        public Line withInputChoices(Map<Integer, InputChoices<Item>> items, Map<Integer, InputChoices<Fluid>> fluids) {
            for (int index : items.keySet()) if (index < 0 || index >= itemInputs.length || itemInputs[index].isEmpty())
                throw new IllegalArgumentException("Item choice input " + index);
            for (int index : fluids.keySet()) if (index < 0 || index >= fluidInputs.length || fluidInputs[index].isEmpty())
                throw new IllegalArgumentException("Fluid choice input " + index);
            for (int index : materialInputs.keySet()) if (items.containsKey(index))
                throw new IllegalArgumentException("Material input cannot also have choices");
            return new Line(this, items, fluids);
        }

        private Line(Line source, Map<Integer, InputChoices<Item>> items, Map<Integer, InputChoices<Fluid>> fluids) {
            materialInputs = source.materialInputs;
            itemInputs = source.itemInputs; itemOutputs = source.itemOutputs;
            fluidInputs = source.fluidInputs; fluidOutputs = source.fluidOutputs;
            duration = source.duration; energyPerTick = source.energyPerTick; special = source.special;
            outputChances = source.outputChances; keptInputs = source.keptInputs;
            keptFluidInputs = source.keptFluidInputs; presenceFluidInputs = source.presenceFluidInputs;
            itemChoices = Map.copyOf(items); fluidChoices = Map.copyOf(fluids);
        }

        /** Named construction with the same validation and defaults as the public constructors. */
        public static Builder builder() {
            return new Builder();
        }

        /** Detached copies, including each stack's native item data. */
        public ItemStack[] itemInputs() { return copyItems(itemInputs); }

        /** Detached copies, including each stack's native item data. */
        public ItemStack[] itemOutputs() { return copyItems(itemOutputs); }

        /** Detached copies, including each stack's native fluid data. */
        public FluidStack[] fluidInputs() { return copyFluids(fluidInputs); }

        /** Detached copies, including each stack's native fluid data. */
        public FluidStack[] fluidOutputs() { return copyFluids(fluidOutputs); }

        public long duration() { return duration; }
        public long energyPerTick() { return energyPerTick; }
        public long special() { return special; }

        public int[] outputChances() { return outputChances.clone(); }
        public int[] keptInputs() { return keptInputs.clone(); }
        public int[] keptFluidInputs() { return keptFluidInputs.clone(); }
        public int[] presenceFluidInputs() { return presenceFluidInputs.clone(); }

        /**
         * A stored row, including an empty slot a built-in recipe already kept.
         * Adding that row again still rejects an input whose amount is not positive.
         */
        public static Line read(ItemStack[] itemInputs, ItemStack[] itemOutputs, FluidStack[] fluidInputs,
                                FluidStack[] fluidOutputs, long duration, long energyPerTick, long special,
                                int[] outputChances, int[] keptInputs) {
            return read(itemInputs, itemOutputs, fluidInputs, fluidOutputs, duration, energyPerTick, special,
                    outputChances, keptInputs, null);
        }

        public static Line read(ItemStack[] itemInputs, ItemStack[] itemOutputs, FluidStack[] fluidInputs,
                                FluidStack[] fluidOutputs, long duration, long energyPerTick, long special,
                                int[] outputChances, int[] keptInputs, int[] keptFluidInputs) {
            return read(itemInputs, itemOutputs, fluidInputs, fluidOutputs, duration, energyPerTick, special,
                    outputChances, keptInputs, keptFluidInputs, null);
        }

        public static Line read(ItemStack[] itemInputs, ItemStack[] itemOutputs, FluidStack[] fluidInputs,
                                FluidStack[] fluidOutputs, long duration, long energyPerTick, long special,
                                int[] outputChances, int[] keptInputs, int[] keptFluidInputs, int[] presenceFluidInputs) {
            return new Line(true, copyItems(itemInputs), copyItems(itemOutputs), copyFluids(fluidInputs), copyFluids(fluidOutputs),
                    duration, energyPerTick, special, outputChances, keptInputs, keptFluidInputs, presenceFluidInputs);
        }

        /** Every item output is certain. No input is marked kept. */
        public Line(ItemStack[] itemInputs, ItemStack[] itemOutputs, FluidStack[] fluidInputs, FluidStack[] fluidOutputs,
                    long duration, long energyPerTick, long special) {
            this(itemInputs, itemOutputs, fluidInputs, fluidOutputs, duration, energyPerTick, special, null, null, null, null);
        }

        /** No input is marked kept. */
        public Line(ItemStack[] itemInputs, ItemStack[] itemOutputs, FluidStack[] fluidInputs, FluidStack[] fluidOutputs,
                    long duration, long energyPerTick, long special, int[] outputChances) {
            this(itemInputs, itemOutputs, fluidInputs, fluidOutputs, duration, energyPerTick, special, outputChances, null, null, null);
        }

        /** No fluid input is marked kept. */
        public Line(ItemStack[] itemInputs, ItemStack[] itemOutputs, FluidStack[] fluidInputs, FluidStack[] fluidOutputs,
                    long duration, long energyPerTick, long special, int[] outputChances, int[] keptInputs) {
            this(itemInputs, itemOutputs, fluidInputs, fluidOutputs, duration, energyPerTick, special,
                    outputChances, keptInputs, null, null);
        }

        /** Compatibility overload: positive kept amounts, no presence-only gates. */
        public Line(ItemStack[] itemInputs, ItemStack[] itemOutputs, FluidStack[] fluidInputs, FluidStack[] fluidOutputs,
                    long duration, long energyPerTick, long special, int[] outputChances, int[] keptInputs, int[] keptFluidInputs) {
            this(itemInputs, itemOutputs, fluidInputs, fluidOutputs, duration, energyPerTick, special,
                    outputChances, keptInputs, keptFluidInputs, null);
        }

        /** Positive input amounts, including presence-only gates. */
        public Line(ItemStack[] itemInputs, ItemStack[] itemOutputs, FluidStack[] fluidInputs, FluidStack[] fluidOutputs,
                    long duration, long energyPerTick, long special, int[] outputChances, int[] keptInputs,
                    int[] keptFluidInputs, int[] presenceFluidInputs) {
            this(false, copyItems(itemInputs), copyItems(itemOutputs), copyFluids(fluidInputs), copyFluids(fluidOutputs),
                    duration, energyPerTick, special, outputChances, keptInputs, keptFluidInputs, presenceFluidInputs);
        }

        // Stacks are already detached. Builder setters replace whole arrays, so only presence gates need a private copy.
        private Line(boolean reading, ItemStack[] itemInputs, ItemStack[] itemOutputs, FluidStack[] fluidInputs,
                     FluidStack[] fluidOutputs, long duration, long energyPerTick, long special, int[] outputChances,
                     int[] keptInputs, int[] keptFluidInputs, int[] presenceFluidInputs) {
            itemChoices = Map.of(); fluidChoices = Map.of();
            if (!reading) {
                for (int i = 0; i < itemInputs.length; i++)
                    if (itemInputs[i].isEmpty()) throw new IllegalArgumentException("Item input " + i + " is empty");
                for (int i = 0; i < fluidInputs.length; i++)
                    if (fluidInputs[i].isEmpty()) throw new IllegalArgumentException("Fluid input " + i + " is empty");
            }
            this.itemInputs = itemInputs;
            this.itemOutputs = itemOutputs;
            this.fluidOutputs = fluidOutputs;
            this.duration = Math.max(1, duration);
            this.energyPerTick = energyPerTick;
            this.special = special;
            this.outputChances = RecipeOutputChances.normalize(outputChances, this.itemOutputs.length);
            this.keptInputs = normalizeKeptInputs(keptInputs, this.itemInputs.length);
            this.keptFluidInputs = normalizeKeptFluids(keptFluidInputs, fluidInputs.length);
            this.presenceFluidInputs = normalizeKeptFluids(presenceFluidInputs, fluidInputs.length);
            this.fluidInputs = this.presenceFluidInputs.length == 0 ? fluidInputs : fluidInputs.clone();
            for (int index : this.presenceFluidInputs) {
                if (this.fluidInputs[index].isEmpty()) throw new IllegalArgumentException("Presence fluid input " + index + " is empty");
                for (int kept : this.keptFluidInputs) if (kept == index)
                    throw new IllegalArgumentException("Fluid input " + index + " cannot be both kept and presence-only");
                this.fluidInputs[index] = fluidInputs[index].copy();
                this.fluidInputs[index].setAmount(1);
            }
        }

        /**
         * Reusable named recipe construction. Setters replace the named field and copy mutable
         * arguments immediately. Defaults are no inputs/outputs, one tick, zero power/special value,
         * certain item outputs, and no kept or presence-only inputs. Validation happens in build().
         * This mutable builder is not intended to be shared between threads.
         */
        public static final class Builder {
            private ItemStack[] itemInputs = new ItemStack[0];
            private ItemStack[] itemOutputs = new ItemStack[0];
            private FluidStack[] fluidInputs = new FluidStack[0];
            private FluidStack[] fluidOutputs = new FluidStack[0];
            private long duration = 1;
            private long energyPerTick;
            private long special;
            private int[] outputChances;
            private int[] keptInputs;
            private int[] keptFluidInputs;
            private int[] presenceFluidInputs;

            private Builder() {}

            /** Item requirements in slot order. Each declared input must have a positive count. */
            public Builder itemInputs(ItemStack... stacks) {
                itemInputs = copyItems(stacks);
                return this;
            }

            public Builder itemOutputs(ItemStack... stacks) {
                itemOutputs = copyItems(stacks);
                return this;
            }

            /** Fluid requirements in tank order. Each declared input must have a positive amount. */
            public Builder fluidInputs(FluidStack... stacks) {
                fluidInputs = copyFluids(stacks);
                return this;
            }

            public Builder fluidOutputs(FluidStack... stacks) {
                fluidOutputs = copyFluids(stacks);
                return this;
            }

            /** Duration in game ticks; values below one normalize to one, as in the constructors. */
            public Builder duration(long ticks) {
                duration = ticks;
                return this;
            }

            /**
             * The recipe map's existing energy-per-tick work value, in the unit that map uses
             * (EU, TU, HU and so on). Its sign and interpretation are unchanged.
             */
            public Builder energyPerTick(long value) {
                energyPerTick = value;
                return this;
            }

            /** Map-specific value, such as the required temperature. */
            public Builder special(long value) {
                special = value;
                return this;
            }

            /** Item output chances in parts per 10,000. Null or empty means all outputs are certain. */
            public Builder outputChances(int... chances) {
                outputChances = copyIndexes(chances);
                return this;
            }

            /** Zero-based item input indexes that are checked but not consumed. */
            public Builder keptInputs(int... indexes) {
                keptInputs = copyIndexes(indexes);
                return this;
            }

            /** Zero-based fluid input indexes whose declared amounts are checked but not consumed. */
            public Builder keptFluidInputs(int... indexes) {
                keptFluidInputs = copyIndexes(indexes);
                return this;
            }

            /** Zero-based fluid input indexes checked for identity without reserving an amount. */
            public Builder presenceFluidInputs(int... indexes) {
                presenceFluidInputs = copyIndexes(indexes);
                return this;
            }

            /** Validates the fields and creates an independent immutable row. */
            public Line build() {
                return new Line(false, itemInputs, itemOutputs, fluidInputs, fluidOutputs, duration, energyPerTick,
                        special, outputChances, keptInputs, keptFluidInputs, presenceFluidInputs);
            }

            private static int[] copyIndexes(int[] indexes) {
                return indexes == null ? null : indexes.clone();
            }
        }

        @Override public boolean equals(Object other) {
            if (this == other) return true;
            if (!(other instanceof Line line)) return false;
            return materialInputs.equals(line.materialInputs) && sameItems(itemInputs, line.itemInputs)
                    && sameItems(itemOutputs, line.itemOutputs)
                    && sameFluids(fluidInputs, line.fluidInputs)
                    && sameFluids(fluidOutputs, line.fluidOutputs)
                    && duration == line.duration
                    && energyPerTick == line.energyPerTick
                    && special == line.special
                    && Arrays.equals(outputChances, line.outputChances)
                    && Arrays.equals(keptInputs, line.keptInputs)
                    && Arrays.equals(keptFluidInputs, line.keptFluidInputs)
                    && Arrays.equals(presenceFluidInputs, line.presenceFluidInputs)
                    && itemChoices.equals(line.itemChoices)
                    && fluidChoices.equals(line.fluidChoices);
        }

        @Override public int hashCode() {
            int result = 31 * hashItems(itemInputs) + materialInputs.hashCode();
            result = 31 * result + hashItems(itemOutputs);
            result = 31 * result + hashFluids(fluidInputs);
            result = 31 * result + hashFluids(fluidOutputs);
            result = 31 * result + Long.hashCode(duration);
            result = 31 * result + Long.hashCode(energyPerTick);
            result = 31 * result + Long.hashCode(special);
            result = 31 * result + Arrays.hashCode(outputChances);
            result = 31 * result + Arrays.hashCode(keptInputs);
            result = 31 * result + Arrays.hashCode(keptFluidInputs);
            result = 31 * result + Arrays.hashCode(presenceFluidInputs);
            result = 31 * result + itemChoices.hashCode();
            return 31 * result + fluidChoices.hashCode();
        }

        private static boolean sameItems(ItemStack[] left, ItemStack[] right) {
            if (left.length != right.length) return false;
            for (int i = 0; i < left.length; i++) {
                if (!ItemStack.matches(left[i], right[i])) return false;
            }
            return true;
        }

        private static boolean sameFluids(FluidStack[] left, FluidStack[] right) {
            if (left.length != right.length) return false;
            for (int i = 0; i < left.length; i++) {
//? if >=1.21.1 {
                /*if (!FluidStack.matches(left[i], right[i])) return false;
*///?} else {
                if (!left[i].isFluidStackIdentical(right[i])) return false;
//?}
            }
            return true;
        }

        private static int hashItems(ItemStack[] stacks) {
            int hash = 1;
            for (ItemStack stack : stacks) {
                hash = 31 * hash + (stack == null || stack.isEmpty() ? 0 : itemHash(stack));
            }
            return hash;
        }

        private static int itemHash(ItemStack stack) {
//? if >=1.21.1 {
            /*int hash = ItemStack.hashItemAndComponents(stack);
            return 31 * hash + stack.getCount();
*///?} else {
            return Objects.hash(stack.getItem(), stack.getCount(), stack.getTag());
//?}
        }

        private static int hashFluids(FluidStack[] stacks) {
            int hash = 1;
            for (FluidStack stack : stacks) {
                hash = 31 * hash + (stack == null || stack.isEmpty() ? 0 : fluidHash(stack));
            }
            return hash;
        }

        private static int fluidHash(FluidStack stack) {
//? if >=1.21.1 {
            /*int hash = FluidStack.hashFluidAndComponents(stack);
            return 31 * hash + stack.getAmount();
*///?} else {
            int hash = 31 * stack.getFluid().hashCode()
                    + (stack.getTag() == null ? 0 : stack.getTag().hashCode());
            return 31 * hash + stack.getAmount();
//?}
        }

        @Override public String toString() {
            return "Line[itemInputs=" + Arrays.toString(itemInputs)
                    + ", itemOutputs=" + Arrays.toString(itemOutputs)
                    + ", fluidInputs=" + Arrays.toString(fluidInputs)
                    + ", fluidOutputs=" + Arrays.toString(fluidOutputs)
                    + ", duration=" + duration
                    + ", energyPerTick=" + energyPerTick
                    + ", special=" + special
                    + ", outputChances=" + Arrays.toString(outputChances)
                    + ", keptInputs=" + Arrays.toString(keptInputs)
                    + ", keptFluidInputs=" + Arrays.toString(keptFluidInputs)
                    + ", presenceFluidInputs=" + Arrays.toString(presenceFluidInputs) + "]";
        }

        private static ItemStack[] copyItems(ItemStack[] stacks) {
            if (stacks == null) return new ItemStack[0];
            return Arrays.stream(stacks).map(stack -> stack == null ? ItemStack.EMPTY : stack.copy()).toArray(ItemStack[]::new);
        }

        private static FluidStack[] copyFluids(FluidStack[] stacks) {
            if (stacks == null) return new FluidStack[0];
            return Arrays.stream(stacks).map(stack -> stack == null || stack.isEmpty() ? FluidStack.EMPTY : stack.copy()).toArray(FluidStack[]::new);
        }

        /** Null and an empty list mark nothing. Out of range and duplicates fail. Order is kept. */
        private static int[] normalizeKeptInputs(int[] kept, int itemInputs) {
            return normalizeIndexes(kept, itemInputs, "item input count", "Kept input ", "Duplicate kept input ");
        }

        /** Null and an empty list mark nothing. Out of range and duplicates fail. Order is kept. */
        private static int[] normalizeKeptFluids(int[] kept, int fluidInputs) {
            return normalizeIndexes(kept, fluidInputs, "fluid input count", "Kept fluid input ",
                    "Duplicate kept fluid input ");
        }

        private static int[] normalizeIndexes(int[] kept, int count, String countLabel, String outside,
                                              String duplicate) {
            if (count < 0) throw new IllegalArgumentException("Invalid " + countLabel + ": " + count);
            if (kept == null || kept.length == 0) return new int[0];
            boolean[] seen = new boolean[count];
            int[] copy = new int[kept.length];
            for (int i = 0; i < kept.length; i++) {
                int index = kept[i];
                if (index < 0 || index >= count)
                    throw new IllegalArgumentException(outside + index + " is outside "
                            + (count == 0 ? "an empty range" : "0.." + (count - 1)));
                if (seen[index]) throw new IllegalArgumentException(duplicate + index);
                seen[index] = true;
                copy[i] = index;
            }
            return copy;
        }
    }
}

package gregtech.api.material.process;

import gregtech.api.material.MaterialKey;
import gregtech.api.material.form.FormKey;
import java.util.List;
import java.util.Objects;

/**
 * A target or reagent rule for one declared special process method. The sealed variants
 * copy their collections and contain only immutable keys, quantities and output records.
 * Arbitrary addon values in {@link MaterialProcessRule} do not have this structural guarantee.
 */
public sealed interface SpecialProcessValue permits SpecialProcessValue.Target, SpecialProcessValue.Reagent {
    private static <T> List<T> checkedList(List<T> values, String field) {
        Objects.requireNonNull(values, field);
        for (T value : values) {
            if (value == null) throw new IllegalArgumentException("Null entry in " + field);
        }
        return List.copyOf(values);
    }

    /**
     * One processable material's recipe plan. The process rule's form set names accepted inputs;
     * {@link #inputCounts()} supplies the exact item count for every accepted form.
     */
    record Target(
            java.util.Map<FormKey, Integer> inputCounts,
            List<ItemOutput> itemOutputs,
            List<FluidOutput> fluidOutputs,
            long reagentAmount,
            long duration,
            long euPerTick)
            implements SpecialProcessValue {
        public static Builder builder() { return new Builder(); }

        /** Inputs are the single source of accepted forms for this rule. */
        public MaterialProcessRule<SpecialProcessValue> rule() {
            return new MaterialProcessRule<>(inputCounts.keySet(), this);
        }

        public static final class Builder {
            private final java.util.Map<FormKey, Integer> inputs = new java.util.LinkedHashMap<>();
            private final List<ItemOutput> items = new java.util.ArrayList<>();
            private final List<FluidOutput> fluids = new java.util.ArrayList<>();
            private long reagentAmount;
            private long duration;
            private long euPerTick;

            private Builder() {}

            public Builder input(FormKey form, int count) {
                Objects.requireNonNull(form, "input form");
                if (count < 1) throw new IllegalArgumentException("Invalid input count for " + form.name());
                if (inputs.putIfAbsent(form, count) != null)
                    throw new IllegalArgumentException("Duplicate input form: " + form);
                return this;
            }

            public Builder item(ItemOutput output) {
                items.add(Objects.requireNonNull(output, "item output"));
                return this;
            }

            public Builder item(MaterialKey material, FormKey form, int count) {
                return item(new ItemOutput(material, List.of(new FormCount(form, count)), 10_000));
            }
            public Builder fluid(MaterialKey material, int amount, FormKey... phases) {
                Objects.requireNonNull(phases, "phases");
                fluids.add(new FluidOutput(material, amount, java.util.Arrays.asList(phases)));
                return this;
            }
            public Builder reagentAmount(long value) { reagentAmount = value; return this; }
            public Builder duration(long ticks) { duration = ticks; return this; }
            public Builder euPerTick(long value) { euPerTick = value; return this; }

            public Target build() {
                return new Target(inputs, items, fluids, reagentAmount, duration, euPerTick);
            }
        }

        public Target {
            Objects.requireNonNull(inputCounts, "inputCounts");
            if (inputCounts.isEmpty()) throw new IllegalArgumentException("Special process target has no input form");
            for (var entry : inputCounts.entrySet()) {
                Objects.requireNonNull(entry.getKey(), "input form");
                if (entry.getValue() == null || entry.getValue() < 1)
                    throw new IllegalArgumentException("Invalid input count for " + entry.getKey().name());
            }
            inputCounts = java.util.Map.copyOf(inputCounts);
            itemOutputs = checkedList(itemOutputs, "itemOutputs");
            fluidOutputs = checkedList(fluidOutputs, "fluidOutputs");
            if (itemOutputs.isEmpty() && fluidOutputs.isEmpty())
                throw new IllegalArgumentException("Special process target has no output");
            if (reagentAmount < 1 || duration < 1 || euPerTick < 0)
                throw new IllegalArgumentException("Invalid special process target quantities");
        }
    }

    /** Marks one reagent material and its accepted forms through the enclosing process rule. */
    record Reagent() implements SpecialProcessValue {}

    /** One output material and ordered form alternatives. The first available form wins. */
    record ItemOutput(MaterialKey material, List<FormCount> forms, int chance) {
        public ItemOutput {
            Objects.requireNonNull(material, "output material");
            forms = checkedList(forms, "forms");
            if (forms.isEmpty()) throw new IllegalArgumentException("Item output has no form");
            if (chance < 1 || chance > 10_000) throw new IllegalArgumentException("Invalid output chance");
        }
    }

    /** One certain output. The first available phase wins. */
    record FluidOutput(MaterialKey material, int millibuckets, List<FormKey> phases) {
        public FluidOutput {
            Objects.requireNonNull(material, "output material");
            phases = checkedList(phases, "phases");
            if (phases.isEmpty() || millibuckets < 1)
                throw new IllegalArgumentException("Invalid fluid output");
        }
    }

    /** A form and the item count emitted in that form. */
    record FormCount(FormKey form, int count) {
        public FormCount {
            Objects.requireNonNull(form, "form");
            if (count < 1) throw new IllegalArgumentException("Form count must be positive");
        }
    }
}

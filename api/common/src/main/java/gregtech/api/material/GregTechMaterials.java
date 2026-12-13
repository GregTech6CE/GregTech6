package gregtech.api.material;

import gregtech.api.internal.AddonRuntime;
import gregtech.api.internal.material.MaterialBridge;
import gregtech.api.material.form.MaterialFormBindings;
import gregtech.api.material.process.MaterialProcesses;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Material catalog entry. Materials are declared through addon declarations and read
 * through read-only definition snapshots from {@link #catalog()}.
 */
public final class GregTechMaterials {
    private GregTechMaterials() {}

    /** Read-only definition view. Requires completed material bootstrap. */
    public static MaterialCatalog catalog() {
        return AddonRuntime.services().materialCatalog();
    }

    /**
     * Resolves a registered name or alias to its canonical material key. Unknown names,
     * substitution groups and sentinel materials return empty.
     * Available from the material link callback and after material bootstrap.
     *
     * @throws IllegalStateException if the material registry is unavailable
     */
    public static Optional<MaterialKey> resolve(String name) {
        return AddonRuntime.services().resolveMaterial(name);
    }

    /** Read-only rules. Custom values are shared with the provider. */
    public static MaterialProcesses processes() {
        return catalog().processes();
    }

    /** Looks up a canonical material after definition publication. */
    public static Optional<Material> find(MaterialKey key) {
        return catalog().find(key);
    }

    /** Resolves a name or alias within the same published catalog. */
    public static Optional<Material> find(String name) {
        var catalog = catalog();
        return catalog.resolve(name).flatMap(catalog::find);
    }

    /** Native item, block and fluid bindings from the most recently published content generation. */
    public static MaterialFormBindings formBindings() {
        return catalog().formBindings();
    }

    /**
     * One material unit. {@code amount} is in GregTech units ({@link gregtech.api.material.GTValues#U}).
     * One ingot is {@code 1 U}.
     */
    public record Component(String material, long amount) {}

    /**
     * Prefix name and material units of one item. An unrecognized item is {@link #EMPTY}.
     * {@code prefix} is empty when the item has units and no prefix.
     */
    public record StackComposition(String prefix, List<Component> units) {
        public static final StackComposition EMPTY = new StackComposition("", List.of());

        /**
         * Stores {@code units} as given: an empty list stays empty, but individual entries are
         * not filtered. Use {@link #of(String, List)} to drop null units, empty material names
         * and non-positive amounts.
         */
        public StackComposition {
            if (prefix == null)
                throw new IllegalArgumentException("Stack composition prefix must not be null; pass an empty string");
            if (units == null)
                throw new IllegalArgumentException("Stack composition units must not be null; pass an empty list");
            units = units.isEmpty() ? List.of() : List.copyOf(units);
        }

        /**
         * Null units, empty material names and non-positive amounts are dropped.
         * A unit list with nothing left is empty. A null prefix is rejected; pass an empty name.
         */
        public static StackComposition of(String prefix, List<Component> units) {
            if (prefix == null)
                throw new IllegalArgumentException("Stack composition prefix must not be null; pass an empty string");
            if (units == null || units.isEmpty()) return EMPTY;
            var copy = new ArrayList<Component>();
            for (Component unit : units) {
                if (unit == null || unit.material() == null || unit.material().isEmpty() || unit.amount() <= 0)
                    continue;
                copy.add(new Component(unit.material(), unit.amount()));
            }
            if (copy.isEmpty()) return EMPTY;
            return new StackComposition(prefix, copy);
        }

        public boolean present() {
            return !units.isEmpty();
        }
    }

    /** Frozen tool profile, empty before publication or when absent. */
    public static Optional<MaterialToolProfile> tool(MaterialKey material) {
        return MaterialBridge.tool(material);
    }

    public static Optional<MaterialToolProfile> tool(String name) {
        return tool(new MaterialKey(name));
    }

    /** Frozen composition, empty before publication or when absent. */
    public static Optional<MaterialComposition> composition(MaterialKey material) {
        return MaterialBridge.composition(material);
    }
}

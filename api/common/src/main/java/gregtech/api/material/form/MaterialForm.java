package gregtech.api.material.form;

import gregtech.api.material.DataKey;
import gregtech.api.material.MaterialKey;
import java.util.Map;
import java.util.Objects;

/**
 * Intrinsic identity, independent of quantity, preferred output and registration source.
 * Keys in a query result are canonical. A declaration is validated by the host at registration.
 *
 * @param form process form, not necessarily a generated item prefix
 * @param primary main material, including Empty on declared placeholders
 * @param roles structural parts keyed by their unique names, independent of insertion order
 */
public record MaterialForm(FormKey form, MaterialKey primary, Map<DataKey, RoleValue> roles) {
    /** Takes an immutable copy; keys and values must be non-null. */
    public MaterialForm {
        Objects.requireNonNull(form, "form");
        Objects.requireNonNull(primary, "primary");
        roles = Map.copyOf(roles);
    }

    /** A part is either a canonical material or a reference into a named catalog. */
    public sealed interface RoleValue permits MaterialRef, IdRef {}

    /** A structural material, e.g. the iron base of a gem pickaxe head. */
    public record MaterialRef(MaterialKey material) implements RoleValue {
        /** The referenced material must be present. */
        public MaterialRef { Objects.requireNonNull(material, "material"); }
    }

    /** A stable catalog id, e.g. the host rock of an ore. */
    public record IdRef(DataKey id) implements RoleValue {
        /** The id must be present. */
        public IdRef { Objects.requireNonNull(id, "id"); }
    }
}

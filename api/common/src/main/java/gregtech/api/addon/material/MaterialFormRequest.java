package gregtech.api.addon.material;

import gregtech.api.internal.AddonNames;
import gregtech.api.material.MaterialKey;
import gregtech.api.material.form.FormKey;

/** One extra material form of a prefix GregTech already generates. A new prefix is a {@link PrefixDeclaration}. */
public record MaterialFormRequest(MaterialKey material, FormKey form) {
    public MaterialFormRequest {
        java.util.Objects.requireNonNull(material, "material");
        if (!AddonNames.matches(AddonNames.PREFIX_NAME, form.name()))
            throw new IllegalArgumentException("Invalid prefix name: " + form.name());
    }

    public MaterialFormRequest(String material, String prefix) {
        this(new MaterialKey(material), new FormKey(prefix));
    }

    public String materialName() { return material.name(); }
    public String prefixName() { return form.name(); }
}

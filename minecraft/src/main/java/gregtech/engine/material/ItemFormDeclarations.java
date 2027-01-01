package gregtech.engine.material;

import gregtech.api.material.form.MaterialForm;
import gregtech.content.block.OreHostStone;
import gregtech.content.data.MaterialPrefix;

/** The same structural checks apply to API declarations, extracted roles and pack overrides. */
public final class ItemFormDeclarations {
    private ItemFormDeclarations() {}

    public static FormIdentity resolve(MaterialForm value) {
        var form = FormIdentity.resolve(value);
        if (form.prefix() == MaterialPrefix.oreVanillastone)
            throw new IllegalArgumentException("Use ore with a gt6ce:host role, not a processing prefix");
        if (!form.material().isValid()
                && (form.prefix() == null || !form.prefix().hasEmptyForm()))
            throw new IllegalArgumentException("No Empty placeholder for " + form.name());
        boolean hosted = form.name().equals("ore") || form.name().equals("oreSmall");
        if (hosted != (form.hostId() != null))
            throw new IllegalArgumentException("Only ore and oreSmall require a gt6ce:host ID");
        if (!hosted) return form;
        var host = OreHostStone.find(form.hostId());
        if (host == null || !host.id().equals(form.hostId()))
            throw new IllegalArgumentException("Unknown or noncanonical host gt6ce:" + form.hostId());
        return form;
    }
}

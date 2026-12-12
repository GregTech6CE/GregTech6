package gregtech.api.material.form;

import gregtech.api.internal.AddonNames;

/** A resolved existing prefix name. Construction alone does not prove that a form exists. */
public record FormKey(String name) {
    public FormKey {
        if (!AddonNames.matches(AddonNames.MATERIAL, name))
            throw new IllegalArgumentException("Invalid form key: " + name);
    }
}

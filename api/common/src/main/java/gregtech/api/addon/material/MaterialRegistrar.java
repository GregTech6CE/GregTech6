package gregtech.api.addon.material;

import gregtech.api.material.DataKey;
import gregtech.api.material.MaterialComposition;
import gregtech.api.material.MaterialKey;
import gregtech.api.material.MaterialToolProfile;
import gregtech.api.material.form.FormKey;
import gregtech.api.material.process.MaterialProcessKey;
import gregtech.api.material.process.MaterialProcessRule;
import gregtech.api.material.process.SpecialProcessMethod;

/** Typed writes only; no untyped fact bag or arbitrary mutable property map. */
public interface MaterialRegistrar {
    MaterialRegistrar registerTool(MaterialKey material, MaterialToolProfile profile);

    MaterialRegistrar registerComposition(MaterialKey material, MaterialComposition composition);

    MaterialRegistrar registerForm(MaterialKey material, FormKey form);

    MaterialRegistrar registerTag(MaterialKey material, DataKey tag);

    MaterialRegistrar registerMetadata(MaterialMetadataDeclaration declaration);

    MaterialRegistrar registerTagDeclaration(MaterialTagDeclaration declaration);

    MaterialRegistrar registerGroup(MaterialGroupDeclaration declaration);

    /** Declares one special process method; target and reagent rules use its typed process key. */
    default MaterialRegistrar registerSpecialProcess(SpecialProcessMethod method) {
        throw new UnsupportedOperationException("This material info host does not expose special processes");
    }

    /**
     * Registers a typed process rule. The rule value must be treated as immutable after this call.
     */
    <T> MaterialRegistrar registerProcess(MaterialKey material, MaterialProcessKey<T> process, MaterialProcessRule<T> rule);

    default <T> MaterialRegistrar registerProcess(MaterialProcessDeclaration<T> declaration) {
        return registerProcess(
                declaration.material(),
                declaration.process(),
                new MaterialProcessRule<>(declaration.forms(), declaration.value()));
    }

    default MaterialRegistrar registerTool(String material, MaterialToolProfile profile) {
        return registerTool(new MaterialKey(material), profile);
    }

    default MaterialRegistrar registerForm(String material, String form) {
        return registerForm(new MaterialKey(material), new FormKey(form));
    }
}

package gregtech.api.material.view;

import gregtech.api.material.MaterialKey;

/** Definition snapshot for this host session; revision is not a persistent material identity.
 * Unknown keys return empty. Unsupported services and unready hosts throw explicitly.
 * The catalog freezes membership and rule containers. Custom process values remain shared
 * with their providers and must be treated as immutable by both providers and readers.
 * Content, resource tags, effective recipe sources and native bindings belong to later scoped services. */
public interface MaterialCatalogView {
    long revision();
    /** Resolves existing names and aliases to real materials; groups and sentinels return empty. */
    java.util.Optional<MaterialKey> resolve(String name);

    MaterialTagsView tags();

    java.util.Optional<MaterialView> find(MaterialKey key);

    java.util.List<MaterialView> materials();
    /** Immutable definition-time item-form rules. */
    default MaterialFormRulesView forms() {
        throw new UnsupportedOperationException("This material catalog does not expose form rules");
    }
    /** Native bindings published after item, block and fluid registration. */
    default MaterialFormsView formBindings() {
        throw new UnsupportedOperationException("This material catalog does not expose registered forms");
    }
    /** Immutable process rules captured with this definition view. */
    default MaterialProcessesView processes() {
        throw new UnsupportedOperationException("This material catalog does not expose process views");
    }
    /** Immutable special-process method declarations captured with this definition view. */
    default SpecialProcessesView specialProcesses() {
        throw new UnsupportedOperationException("This material catalog does not expose special processes");
    }
}

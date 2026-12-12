package gregtech.engine.addon;

import gregtech.api.internal.AddonRuntime;
import gregtech.api.internal.material.MaterialBridge;
import gregtech.api.material.MaterialKey;
import gregtech.api.material.view.MaterialCatalogView;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.MaterialInfoRegistry;
import gregtech.engine.material.MaterialViews;
import gregtech.engine.prefix.PrefixRegistry;
import java.util.Objects;
import java.util.Optional;

/** Installs the core addon entry. Call this before material initialization. */
public final class AddonCoreServices {
    private static boolean bound;

    private AddonCoreServices() {}

    public static synchronized void bind() {
        if (bound) return;
        AddonRuntime.bind(new Services());
        MaterialBridge.bindHost(MaterialInfoRegistry.host());
        bound = true;
    }

    private static final class Services implements AddonRuntime.Services {
        @Override
        public MaterialCatalogView materialCatalog() {
            return MaterialViews.catalog();
        }

        @Override
        public Optional<MaterialKey> resolveMaterial(String name) {
            Objects.requireNonNull(name, "material name");
            if (GTMaterialRegistry.registrationPhase() != GTMaterialRegistry.RegistrationPhase.LINKS)
                return materialCatalog().resolve(name);

            var material = GTMaterialRegistry.get(name);
            return material.isValid() ? Optional.of(new MaterialKey(material.getName())) : Optional.empty();
        }

        @Override
        public boolean prefixExists(String name) {
            return name != null && PrefixRegistry.byName(name) != null;
        }
    }
}

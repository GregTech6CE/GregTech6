package gregtech.content.material;

import gregtech.api.mod.ModData;
import gregtech.engine.material.GTMaterialRegistry;

/** One-time material catalog setup shared by JUnit 5 tests in the {@code :minecraft} test JVM. */
public final class MaterialCatalogSupport {
    private static boolean initialized;

    private MaterialCatalogSupport() {}

    public static synchronized void ensureInitialized() {
        if (initialized) return;
        try {
            ModData.bindPresence(id -> false);
        } catch (IllegalStateException alreadyBound) {
            // Another test class in this JVM bound the loader query first.
        }
        GTMaterialRegistry.init();
        GTMaterialRegistry.postInit();
        initialized = true;
    }
}

package gregtech.content.material;

import gregtech.api.mod.ModData;
import gregtech.content.data.FluidCatalog;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.prefix.BlockPrefixRegistry;
import gregtech.engine.prefix.PrefixRegistry;

/** One-time material registry setup shared by test classes in the same JVM. */
public final class MaterialTestFixture {
    private static boolean initialized;

    private MaterialTestFixture() {}

    public static synchronized void ensureInitialized() {
        if (initialized) return;
        try {
            ModData.bindPresence(id -> false);
        } catch (IllegalStateException alreadyBound) {
            // Another test class in this JVM bound the loader query first.
        }
        FluidCatalog.initialize();
        PrefixRegistry.initialize();
        BlockPrefixRegistry.initialize();
        GTMaterialRegistry.init();
        initialized = true;
    }
}

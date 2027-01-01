package gregtech.compat.common;

import gregtech.content.recipe.ToolAssemblyCatalog;
import gregtech.engine.material.MaterialPublication;
import java.util.List;
import java.util.Map;
import net.minecraft.world.level.Level;

/**
 * Per-generation read-only cache for {@link ToolAssemblyCatalog} and {@link MaterialAtlas} in
 * GameTests so read-only viewer assertions do not rebuild the full catalog and atlas repeatedly.
 * Tests that mutate an atlas via {@link MaterialAtlas#accept} or {@link MaterialAtlas#clearMachineRecipes}
 * must construct their own filtered instance instead of reusing {@link #sharedReadOnlyAtlas(Level)}.
 */
public final class MaterialAtlasTestFixtures {
    private static long cachedCatalogRevision = Long.MIN_VALUE;
    private static List<ToolAssemblyCatalog.ToolAssemblyInfo> cachedCatalog;
    private static long cachedAtlasRevision = Long.MIN_VALUE;
    private static MaterialAtlas cachedReadOnlyAtlas;

    private MaterialAtlasTestFixtures() {}

    public static synchronized List<ToolAssemblyCatalog.ToolAssemblyInfo> sharedCatalog() {
        long revision = MaterialPublication.current().recipeRevision();
        if (cachedCatalog == null || cachedCatalogRevision != revision) {
            cachedCatalog = List.copyOf(ToolAssemblyCatalog.build());
            cachedCatalogRevision = revision;
        }
        return cachedCatalog;
    }

    public static synchronized MaterialAtlas sharedReadOnlyAtlas(Level level) {
        long revision = MaterialPublication.current().recipeRevision();
        if (cachedReadOnlyAtlas == null || cachedAtlasRevision != revision) {
            cachedReadOnlyAtlas = new MaterialAtlas(sharedCatalog(), Map.of(), level);
            cachedAtlasRevision = revision;
        }
        return cachedReadOnlyAtlas;
    }
}

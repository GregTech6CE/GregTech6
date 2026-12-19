package gregtech.client;

import gregtech.content.worldgen.GTBedrockOreDimensions;
import gregtech.content.worldgen.OreGenerationSummary;
import gregtech.content.worldgen.OreSourceCatalog;
import gregtech.content.worldgen.WorldgenDatapackConfig;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;

/** Refreshes stale atlas pages and discards the previous server's data on disconnect. */
public final class RecipeViewerRefresh {
    private static long generation;
    private static Build built;
    private static OreGenerationSummary checked;
    private static BooleanSupplier refresh;
    private static boolean dispatched;

    private RecipeViewerRefresh() {}

    /** The inputs used by one viewer registration. An older registration cannot replace a newer one. */
    public record Build(long generation, OreGenerationSummary summary, OreSourceCatalog catalog) {}

    public static synchronized Build beginBuild() {
        return new Build(++generation, OreGenerationSummary.current(), OreSourceCatalog.current());
    }

    public static synchronized void finishBuild(Build build, BooleanSupplier refreshPages) {
        if (build.generation() != generation) return;
        dispatched = false;
        built = build;
        checked = build.summary();
        refresh = refreshPages;
    }

    private static synchronized BooleanSupplier takeRefresh() {
        if (refresh == null || dispatched) return null;
        var latest = OreGenerationSummary.received();
        if (built == null) {
            if (latest == null) return null;
        } else {
            if (latest != null && latest != checked && latest.equals(built.summary())) checked = latest;
            if ((latest == null || latest == checked) && built.catalog() == OreSourceCatalog.current()) return null;
        }
        dispatched = true;
        return refresh;
    }

    public static void tick() {
        if (Minecraft.getInstance().getConnection() == null) return;
        var refreshPages = takeRefresh();
        if (refreshPages != null && !refreshPages.getAsBoolean()) {
            synchronized (RecipeViewerRefresh.class) {
                dispatched = false;
            }
        }
    }

    public static synchronized void disconnected() {
        generation++;
        dispatched = false;
        built = null;
        checked = null;
        refresh = null;
        OreGenerationSummary.acceptClientSummary(null);
        WorldgenDatapackConfig.resetToDefaults();
        OreSourceCatalog.reloadDatapack();
        GTBedrockOreDimensions.clearCache();
    }
}

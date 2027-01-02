package gregtech.content.recipe;

import gregtech.bridge.recipe.CraftingRecipeCompat;
import gregtech.engine.material.PackFormOverrides;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.core.RegistryAccess;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.crafting.RecipeManager;

/**
 * The one ordered publication of generated crafting and furnace rows.
 *
 * <p>Platform nodes supply only their injector list; the sequence (contributions, deduplication,
 * furnace bridge, commit) and the unchanged-generation check live here. The rows are prepared on a
 * scratch manager, so a failing generation never clears the live table half-way.</p>
 */
public final class RecipePublication {
    // A processed crafting table can coexist with a failed overlay. Only MaterialPublication
    // records a successful overlay. Logins reuse the table. The next tag generation retries the overlay.
    private static final Map<Object, ProcessedTable> PROCESSED = Collections.synchronizedMap(new WeakHashMap<>());

    private record ProcessedTable(RecipeManager manager, Set<Object> rows, Consumer<RecipeManager> seed) {}

    /** Retain the untouched loader input, including third-party rows hidden by this generation. */
    private static Consumer<RecipeManager> originalRows(RecipeManager manager) {
        var rows = java.util.List.copyOf(manager.getRecipes());
        return scratch -> scratch.replaceRecipes(rows);
    }

    private RecipePublication() {}

    /** Publishes the current generation unless the manager already holds exactly these rows. */
    public static void publish(MinecraftServer server) {
        publish(server, false);
    }

    static void publish(MinecraftServer server, boolean tagsUpdated) {
        RecipeManager manager = server.getRecipeManager();
        RegistryAccess access = server.registryAccess();
        if (!publishTable(
                server,
                manager,
                access,
                tagsUpdated,
                () -> PackFormOverrides.load(server.getResourceManager()),
                working -> RuntimeRecipeLifecycle.contribute(working, access),
                MachineRecipeOverlay.production(),
                () -> {
                    // Integrated clients bind their own synced RecipeManager on the Render thread in
                    // MachineRecipeClient so lazy tooltip indexing never touches the server's live manager.
                    if (!server.isSingleplayer()) ShapelessRecipeTooltipIndex.rebuild(manager, access);
                })) return;
        // Indexes, previews and viewers read the committed generation, never a half-applied table.
        for (var map : gregtech.engine.recipe.RecipeMap.RECIPE_MAP_LIST) map.invalidateLookup();
        MachineRecipeLifecycle.prebuild(server);
        com.mojang.logging.LogUtils.getLogger()
                .info(
                        "[gregtech] Processed {} runtime recipes for generation {} with {}",
                        manager.getRecipes().size(),
                        MachineRecipeOverlay.generation(),
                        MachineRecipeOverlay.lastResult().failed() ? "machine baseline" : "machine overlay");
    }

    static boolean publishTable(
            Object key,
            RecipeManager manager,
            RegistryAccess access,
            boolean tagsUpdated,
            Supplier<PackFormOverrides> overrides,
            Consumer<RecipeManager> contribute,
            MachineRecipeOverlay overlay) {
        return publishTable(key, manager, access, tagsUpdated, overrides, contribute, overlay, () -> {});
    }

    private static boolean publishTable(
            Object key,
            RecipeManager manager,
            RegistryAccess access,
            boolean tagsUpdated,
            Supplier<PackFormOverrides> overrides,
            Consumer<RecipeManager> contribute,
            MachineRecipeOverlay overlay,
            Runnable afterCommit) {
        var current = manager.getRecipes();
        var table = PROCESSED.get(key);
        boolean sameTable = table != null
                && table.manager() == manager
                && table.rows().size() == current.size()
                && table.rows().containsAll(current);
        if (sameTable && !tagsUpdated) return false;
        var working = CraftingRecipeCompat.newScratchRecipeManager(access);
        var seed = sameTable ? table.seed() : originalRows(manager);
        seed.accept(working);
        overlay.publishPreparedOverlay(
                working,
                access,
                overrides.get(),
                () -> contribute.accept(working),
                () -> manager.replaceRecipes(working.getRecipes()));
        afterCommit.run();
        var snapshot = Collections.newSetFromMap(new IdentityHashMap<>());
        snapshot.addAll(manager.getRecipes());
        PROCESSED.put(key, new ProcessedTable(manager, snapshot, seed));
        return true;
    }

    /** Logs source rows removed during pre-commit generated-recipe deduplication. */
    static void logDuplicates(int duplicates) {
        if (duplicates > 0) {
            com.mojang.logging.LogUtils.getLogger()
                    .info("[gregtech] Removed {} duplicate source crafting rows", duplicates);
        }
    }

    /** Drops the generation snapshot after the server stops; the next world starts fresh. */
    static void clear(MinecraftServer server) {
        clearKey(server);
    }

    static void clearKey(Object key) {
        PROCESSED.remove(key);
    }
}

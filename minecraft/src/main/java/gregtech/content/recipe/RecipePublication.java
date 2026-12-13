package gregtech.content.recipe;

import gregtech.engine.material.MaterialPublication;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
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
    private static final Map<MinecraftServer, ProcessedTable> PROCESSED = new WeakHashMap<>();

    private record ProcessedTable(RecipeManager manager, Set<Object> rows) {}

    private RecipePublication() {}

    /** Publishes the current generation unless the manager already holds exactly these rows. */
    public static void publish(MinecraftServer server) {
        publish(server, false);
    }

    static void publish(MinecraftServer server, boolean tagsUpdated) {
        RecipeManager manager = server.getRecipeManager();
        var current = manager.getRecipes();
        var table = PROCESSED.get(server);
        boolean sameTable = table != null
                && table.manager() == manager
                && table.rows().size() == current.size()
                && table.rows().containsAll(current);
        if (sameTable && !tagsUpdated) return;
        RegistryAccess access = server.registryAccess();
        var working = CraftingRecipeCompat.newScratchRecipeManager(access);
        working.replaceRecipes(current);
        // Bind tag-derived material forms and refresh aliases once for this generation before
        // crafting form conversions are generated, so first load and /reload see the same aliases.
        var checkpoint = gregtech.engine.material.ItemMaterialRegistry.beginTagGeneration();
        try {
            ExternalOreProcessing.bindTagForms();
            if (!sameTable) {
                //? if >=1.21.1 {
                /*OvenRecipeLifecycle.contribute(working, access);
                *///?} else {
                RuntimeRecipeLifecycle.contribute(working, access);
                //?}
            } else {
                //? if >=1.21.1 {
                /*OvenRecipeLifecycle.rebindFormConversions(working, access);
                *///?} else {
                RuntimeRecipeLifecycle.rebindFormConversions(working, access);
                //?}
            }
            dedup(working, access);
        } catch (RuntimeException failure) {
            ExternalOreProcessing.resetTagBinding();
            gregtech.engine.material.ItemMaterialRegistry.restoreTagGeneration(checkpoint);
            throw failure;
        }
        var overlay = MachineRecipeOverlay.applyPrepared(working, access, checkpoint);
        MachineRecipeOverlay.publishFurnace(working, access);
        manager.replaceRecipes(working.getRecipes());
        if (!overlay.failed() && !overlay.skipped()) {
            MaterialPublication.commit(MachineRecipeOverlay.lastPublication());
        }
        ShapelessRecipeTooltipIndex.rebuild(manager, access);
        var snapshot = Collections.newSetFromMap(new IdentityHashMap<>());
        snapshot.addAll(manager.getRecipes());
        PROCESSED.put(server, new ProcessedTable(manager, snapshot));
        // Indexes, previews and viewers read the committed generation, never a half-applied table.
        for (var map : gregtech.engine.recipe.RecipeMap.RECIPE_MAP_LIST) map.invalidateLookup();
        MachineRecipeLifecycle.prebuild(server);
        com.mojang.logging.LogUtils.getLogger()
                .info(
                        "[gregtech] Processed {} runtime recipes for generation {} with {}",
                        snapshot.size(),
                        MachineRecipeOverlay.generation(),
                        overlay.failed() ? "machine baseline" : "machine overlay");
    }

    /** Drops source rows that a generated row already covers; input rows keep the first identity. */
    private static void dedup(RecipeManager manager, RegistryAccess access) {
        int duplicates = CraftingRecipeCompat.dedupRecipes(manager, access);
        if (duplicates > 0) {
            com.mojang.logging.LogUtils.getLogger()
                    .info("[gregtech] Removed {} duplicate source crafting rows", duplicates);
        }
    }

    /** Drops the generation snapshot after the server stops; the next world starts fresh. */
    static void clear(MinecraftServer server) {
        PROCESSED.remove(server);
    }
}

package gregtech.content.recipe;

import gregtech.bridge.platform.LoaderHooks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.players.PlayerList;

/** Publishes server recipes after tags bind and before the recipe packet is sent. */
public final class MachineRecipeLifecycle {
    private MachineRecipeLifecycle() {}

    public static void tags(boolean shouldUpdateStaticData) {
        // A client-side tags packet must not mutate the static maps shared with the integrated server.
        if (!shouldUpdateStaticData) return;
        MinecraftServer server = LoaderHooks.currentServer();
        if (server == null) return;
        for (var map : gregtech.engine.recipe.RecipeMap.RECIPE_MAP_LIST) map.invalidateLookup();
        RecipePublication.publish(server, true);
    }

    /**
     * Builds the lookup indexes once the overlay rows are final. Runs on the server task queue so
     * the build is charged to the next tick instead of the reload tick, which already carries the
     * overlay producers and can approach the server watchdog limit on large worlds.
     * <p>The generation captured when the task is queued is compared when it runs: a reload that
     * finishes first supersedes an earlier pass, whose queued build must not publish a stale row
     * set.</p>
     */
    static void prebuild(MinecraftServer server) {
        long generation = MachineRecipeOverlay.generation();
        server.execute(() -> {
            if (MachineRecipeOverlay.generation() != generation) return;
            gregtech.engine.recipe.RecipeMap.prebuildLookupIndexes();
        });
    }

    /**
     * Integrated startup binds tags before {@code getCurrentServer()} is set, so the handler above
     * skips that pass. A saved world's markers still have to be on the maps before the first player
     * syncs. {@code /reload} does not fire this event; the tag handler covers it.
     */
    public static void started(MinecraftServer server) {
        RecipePublication.publish(server);
    }

    public static void syncing(PlayerList players) {
        RecipePublication.publish(players.getServer());
    }

    public static void stopped(MinecraftServer server) {
        RecipePublication.clear(server);
        MachineRecipeOverlay.clear();
        ShapelessRecipeTooltipIndex.rebuild(null, null);
    }
}

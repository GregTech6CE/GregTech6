package gregtech.content.recipe;

import net.minecraft.server.MinecraftServer;
//? if >=1.21.1 {
/*import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
*///?} else {
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.event.TagsUpdatedEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.server.ServerLifecycleHooks;
//?}

/**
 * Applies the machine-recipe overlay after tags bind on the logical server.
 *
 * <p>Server publication order, all through {@link RecipePublication#publish}:</p>
 * <ul>
 *   <li>{@link #started} runs at {@code HIGHEST}: integrated startup binds tags before the server
 *       handle exists, so the tag pass is skipped there; the saved world's markers must be on the
 *       maps before the first player syncs.</li>
 *   <li>{@link #tags} runs at {@code LOW}: {@code /reload} and tag updates republish the overlay
 *       after the new static data is available. A client-side tags packet must not mutate the
 *       static maps shared with the integrated server.</li>
 *   <li>{@link #syncing} runs at {@code HIGH}: a joining or reloading player receives the recipe
 *       packet after this event, so the runtime rows are published first. Publication is
 *       idempotent per {@link RecipeManager}, so overlapping handlers skip an already published
 *       generation.</li>
 * </ul>
 */
@EventBusSubscriber(modid = gregtech.engine.mod.GregTechIdentity.MOD_ID)
public final class MachineRecipeLifecycle {
    private MachineRecipeLifecycle() {}

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void tags(TagsUpdatedEvent event) {
        // A client-side tags packet must not mutate the static maps shared with the integrated server.
        if (!event.shouldUpdateStaticData()) return;
        for (var map : gregtech.engine.recipe.RecipeMap.RECIPE_MAP_LIST) map.invalidateLookup();
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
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
     * <p>Runs before runtime recipe publication so the first apply captures the baseline and the
     * generators can use the tag-derived material compositions.</p>
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void started(ServerStartedEvent event) {
        RecipePublication.publish(event.getServer());
    }

    /**
     * Fires for a joining player before the recipe packet is sent, and once without a player for a
     * datapack reload of every connected client.
     */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void syncing(OnDatapackSyncEvent event) {
        RecipePublication.publish(event.getPlayerList().getServer());
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) {
        MachineRecipeOverlay.clear();
        RecipePublication.clear();
    }
}

package gregtech.client;

import gregtech.bridge.platform.LoaderHooks;
import gregtech.content.recipe.MachineRecipeOverlay;
import gregtech.engine.material.MaterialPublication;
import gregtech.engine.recipe.RecipeMap;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.crafting.RecipeManager;

/** Dedicated clients apply the synced markers locally, then let JEI and EMI re-read the maps. */
public final class MachineRecipeClient {
    private MachineRecipeClient() {}

    public static void recipes(RecipeManager recipes) {
        apply(recipes);
    }

    /** Tag inputs only expand against the tags the server sent, which can arrive after the recipes. */
    public static void tags(boolean clientPacketReceived) {
        if (!clientPacketReceived) return;
        var connection = Minecraft.getInstance().getConnection();
        if (connection != null) apply(connection.getRecipeManager());
    }

    private static void apply(RecipeManager recipes) {
        // Integrated server and client share the static maps. The server pass already applied them.
        if (LoaderHooks.currentServer() != null) return;
        var connection = Minecraft.getInstance().getConnection();
        if (connection == null) return;
        var access = connection.registryAccess();
        var overlay = MachineRecipeOverlay.apply(recipes, access);
        // Like the server, mirror vanilla smelting even after reverting the machine overlay to its baseline.
        MachineRecipeOverlay.publishFurnace(recipes, access);
        if (overlay.failed()) {
            refresh("jei", "gregtech.compat.jei.GregTechJEIPlugin", "overlayFailed");
            return;
        }
        MaterialPublication.commit(MachineRecipeOverlay.lastPublication());
        // The row set is final now; build on the task queue so the sync thread is not blocked.
        // A newer tag update supersedes this pass and its queued build.
        long generation = MachineRecipeOverlay.generation();
        Minecraft.getInstance().execute(() -> {
            if (MachineRecipeOverlay.generation() != generation) return;
            RecipeMap.prebuildLookupIndexes();
        });
        refresh("jei", "gregtech.compat.jei.GregTechJEIPlugin");
        refresh("emi", "gregtech.compat.emi.GregTechEMIPlugin");
    }

    private static void refresh(String modId, String plugin) {
        refresh(modId, plugin, "overlayChanged");
    }

    private static void refresh(String modId, String plugin, String method) {
        if (!LoaderHooks.isModLoaded(modId)) return;
        try {
            Class.forName(plugin).getMethod(method).invoke(null);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Could not refresh " + modId + " machine recipes", failure);
        }
    }
}

package gregtech.client;

import gregtech.bridge.platform.LoaderHooks;
import gregtech.compat.common.dynamic.DynamicLookupRegistry;
import gregtech.content.recipe.MachineRecipeOverlay;
import gregtech.content.recipe.ShapelessRecipeTooltipIndex;
import gregtech.engine.material.FormIdentity;
import gregtech.engine.material.ItemFormDeclarations;
import gregtech.engine.material.PackFormOverrides;
import gregtech.engine.recipe.RecipeMap;
import gregtech.network.PacketSyncMaterialForms;
import java.util.IdentityHashMap;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.Connection;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeManager;

/** Dedicated clients publish one complete server generation before the viewers index its rows. */
public final class MachineRecipeClient {
    private static final MaterialSyncInbox INBOX = new MaterialSyncInbox();

    private MachineRecipeClient() {}

    public static void forms(Connection sender, PacketSyncMaterialForms packet) {
        if (LoaderHooks.currentServer() != null) return;
        var client = Minecraft.getInstance().getConnection();
        if (client == null || client.getConnection() != sender) return;
        if (packet.total() > BuiltInRegistries.ITEM.size())
            throw new IllegalArgumentException("More material form decisions than registered items");
        INBOX.receive(client.getConnection(), sender, packet);
    }

    public static boolean waitingForTags() {
        return INBOX.waitingForTags();
    }

    public static void recipes(RecipeManager recipes) {
        var client = Minecraft.getInstance().getConnection();
        if (client == null || recipes != client.getRecipeManager()) return;
        // Integrated clients share the server's machine maps, but bind their own synced RecipeManager
        // for lazy tooltip indexing so the Render thread never reads the server's live RecipeManager.
        if (LoaderHooks.currentServer() != null || client.getConnection().isMemoryConnection()) {
            ClientShapelessRecipeTooltipIndexEvents.onRecipesUpdated(recipes);
            refresh(MachineRecipeOverlay.lastResult());
            return;
        }
        apply(client, INBOX.recipes(client.getConnection()));
    }

    public static void tags(boolean clientPacketReceived) {
        if (!clientPacketReceived || LoaderHooks.currentServer() != null) return;
        var client = Minecraft.getInstance().getConnection();
        if (client != null) apply(client, INBOX.tags(client.getConnection()));
    }

    private static void apply(ClientPacketListener client, @Nullable MaterialSyncInbox.Ready ready) {
        if (ready == null) return;
        var overrides = new IdentityHashMap<Item, Optional<FormIdentity>>();
        ready.entries().forEach((id, form) -> {
            Item item = BuiltInRegistries.ITEM.get(id);
            if (item == Items.AIR) throw new IllegalArgumentException("Unknown material form target " + id);
            overrides.put(item, form.map(ItemFormDeclarations::resolve));
        });
        var recipes = client.getRecipeManager();
        var overlay = MachineRecipeOverlay.publishClient(
                recipes, client.registryAccess(), new PackFormOverrides(overrides), ready.degraded());
        ClientShapelessRecipeTooltipIndexEvents.onRecipesUpdated(recipes);
        long generation = MachineRecipeOverlay.generation();
        Minecraft.getInstance().execute(() -> {
            if (Minecraft.getInstance().getConnection() != client || MachineRecipeOverlay.generation() != generation)
                return;
            RecipeMap.prebuildLookupIndexes();
        });
        refresh(overlay);
    }

    public static void disconnected(@Nullable Connection connection) {
        if (INBOX.disconnect(connection) && LoaderHooks.currentServer() == null) {
            MachineRecipeOverlay.clearClient();
        }
        ShapelessRecipeTooltipIndex.rebuild(null, null);
        DynamicLookupRegistry.global().invalidateCaches();
    }

    private static void refresh(MachineRecipeOverlay.Result overlay) {
        DynamicLookupRegistry.global().invalidateCaches();
        refresh("jei", "gregtech.compat.jei.GregTechJEIPlugin", overlay.failed() ? "overlayFailed" : "overlayChanged");
        refresh("emi", "gregtech.compat.emi.GregTechEMIPlugin", "overlayChanged");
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

package gregtech.content.recipe;

import gregtech.bridge.platform.LoaderHooks;
import gregtech.content.multiblock.StructureLayoutOverlayRuntime;
import gregtech.network.PacketSyncStructureLayouts;
import javax.annotation.Nullable;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;

/**
 * Applies addon structure layouts after tags bind, then sends them to clients.
 * A formed machine reads the layout again on its next structure check.
 */
public final class StructureLayoutLifecycle {
    private StructureLayoutLifecycle() {}

    public static void tags(boolean shouldUpdateStaticData) {
        if (!shouldUpdateStaticData) return;
        var server = LoaderHooks.currentServer();
        if (server != null) apply(server);
    }

    /** Integrated startup binds tags before the server handle exists. {@code /reload} uses {@link #tags}. */
    public static void started(MinecraftServer server) {
        apply(server);
    }

    private static void apply(MinecraftServer server) {
        StructureLayoutOverlayRuntime.apply(server);
        gregtech.engine.multiblock.tracking.StructureEpoch.bump(StructureLayoutOverlayRuntime.lastAffected());
    }

    /** Both loaders fire this before the recipe packet, once per joining player or once per reload. */
    public static void sync(@Nullable ServerPlayer player, PlayerList players) {
        if (player != null) PacketSyncStructureLayouts.send(player);
        else PacketSyncStructureLayouts.send(players.getServer());
    }
}

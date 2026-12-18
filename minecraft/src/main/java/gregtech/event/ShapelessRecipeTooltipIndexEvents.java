package gregtech.event;

import gregtech.content.recipe.ShapelessRecipeTooltipIndex;
import javax.annotation.Nullable;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;

/** Rebuilds the shapeless tooltip index when server recipes become available. */
public final class ShapelessRecipeTooltipIndexEvents {
    private ShapelessRecipeTooltipIndexEvents() {}

    public static void onServerStarted(MinecraftServer server) {
        ShapelessRecipeTooltipIndex.rebuild(server.getRecipeManager(), server.registryAccess());
    }

    public static void onDatapackSync(@Nullable ServerPlayer player, PlayerList players) {
        if (player != null) return;
        var server = players.getServer();
        ShapelessRecipeTooltipIndex.rebuild(server.getRecipeManager(), server.registryAccess());
    }
}

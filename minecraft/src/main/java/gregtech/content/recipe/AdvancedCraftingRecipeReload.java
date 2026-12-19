package gregtech.content.recipe;

import javax.annotation.Nullable;
import net.minecraft.server.level.ServerPlayer;

/** Invalidates both successful and empty worktable previews after a server datapack reload. */
public final class AdvancedCraftingRecipeReload {
    private static volatile long generation;

    private AdvancedCraftingRecipeReload() {}

    public static long generation() {
        return generation;
    }

    public static void reloaded(@Nullable ServerPlayer player) {
        if (player == null) invalidate();
    }

    public static void invalidate() {
        generation++;
    }
}

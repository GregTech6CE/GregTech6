package gregtech.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

/** Client-only chunk dirty refresh helper invoked from guarded client sync paths. */
public final class CrucibleClientSync {
    private CrucibleClientSync() {}

    public static void refreshHull(BlockPos pos) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.levelRenderer == null) {
            return;
        }
        minecraft.levelRenderer.setBlocksDirty(pos.getX(), pos.getY(), pos.getZ(), pos.getX(), pos.getY(), pos.getZ());
    }
}

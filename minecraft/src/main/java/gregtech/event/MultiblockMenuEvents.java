package gregtech.event;

import gregtech.engine.multiblock.MultiblockMenus;
import gregtech.platform.BlockRightClickContext;
import net.minecraft.world.InteractionResult;

public final class MultiblockMenuEvents {
    private MultiblockMenuEvents() {}

    /** Covers and direct vessel interactions run first; canceled/protected clicks never open a menu. */
    public static void use(BlockRightClickContext event) {
        if (event.isBlockUseDenied()) return;
        InteractionResult result = MultiblockMenus.use(event.player(), event.hand(), event.pos());
        if (result == InteractionResult.PASS) return;
        event.cancel(result);
    }
}

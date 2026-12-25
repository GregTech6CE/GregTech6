package gregtech.engine.inventory;

import gregtech.bridge.capability.BlockCapabilities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

/** Adjacent loaded inventory lookup without loading a neighboring chunk. */
public final class NativeItemInventories {
    private NativeItemInventories() {}

    public static GTItemHandler at(Level level, BlockPos pos, Direction side) {
        if (!level.hasChunkAt(pos)) return null;
        return BlockCapabilities.itemHandler(level, pos, side);
    }
}

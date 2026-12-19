package gregtech.engine.inventory;

import gregtech.engine.capability.BlockCapabilities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.items.IItemHandler;
*///?} else {
import net.minecraftforge.items.IItemHandler;
//?}

/** Adjacent loaded inventory lookup without loading a neighboring chunk. */
public final class NativeItemInventories {
    private NativeItemInventories() {}
    public static IItemHandler at(Level level, BlockPos pos, Direction side) {
        if (!level.hasChunkAt(pos)) return null;
        return BlockCapabilities.itemHandler(level, pos, side);
    }
}

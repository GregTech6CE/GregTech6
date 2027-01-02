package gregtech.content.block.machine;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Test bridge to package-private block-removal seams in {@code gregtech.content.block.machine}. */
public final class FuelGeneratorBlockTestAccess {
    private FuelGeneratorBlockTestAccess() {}

    public static void removeBasicMachine(
            BlockState state, Level level, BlockPos pos, BlockState next, Block block, Runnable remove) {
        BasicMachineBlock.removeMachine(state, level, pos, next, block, remove);
    }

    public static void removeFuelGenerator(
            BlockState state, Level level, BlockPos pos, BlockState next, Runnable remove) {
        FuelGeneratorBlock.removeGenerator(state, level, pos, next, remove);
    }
}

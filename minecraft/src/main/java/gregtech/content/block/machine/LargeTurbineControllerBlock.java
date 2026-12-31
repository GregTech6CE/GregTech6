package gregtech.content.block.machine;

import gregtech.content.blockentity.machine.LargeTurbineControllerBlockEntity;
import gregtech.content.multiblock.MachineDefinition;
import gregtech.content.multiblock.OriginalGeneratorParameters;
import gregtech.content.multiblock.OriginalGeneratorParameters.AxialGrade;
import gregtech.content.registry.GTBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;

public class LargeTurbineControllerBlock extends AxialGeneratorBlock {
    public LargeTurbineControllerBlock(Properties properties) {
        this(OriginalGeneratorParameters.STEAM.get(0), properties);
    }

    public LargeTurbineControllerBlock(AxialGrade grade, Properties properties) {
        super(grade, properties);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return MachineDefinition.finish(new LargeTurbineControllerBlockEntity(pos, state));
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        return MachineDefinition.serverTicker(level, type, GTBlockEntities.LARGE_TURBINE.get());
    }
}

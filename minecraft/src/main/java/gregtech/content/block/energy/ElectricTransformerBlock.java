package gregtech.content.block.energy;

import gregtech.content.blockentity.energy.EnergyNodeBlockEntity;
import gregtech.engine.energy.EnergyNodeSpec;
import net.minecraft.core.*;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

public final class ElectricTransformerBlock extends EnergyNodeBlock {
    public static final IntegerProperty ACTIVITY = IntegerProperty.create("activity", 0, 2);

    public ElectricTransformerBlock(EnergyNodeSpec spec, Properties properties) {
        super(spec, properties);
        registerDefaultState(defaultBlockState().setValue(ACTIVITY, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(ACTIVITY);
    }

    @Override
    protected boolean baseSignalSource(BlockState state) {
        return true;
    }

    @Override
    protected int baseSignal(BlockState state, BlockGetter level, BlockPos pos, Direction side) {
        return gregtech.content.cover.CoverWorldInteraction.existingBlockEntity(level, pos)
                        instanceof EnergyNodeBlockEntity node
                ? node.panels().signal(side.getOpposite())
                : 0;
    }

    @Override
    protected int baseDirectSignal(BlockState state, BlockGetter level, BlockPos pos, Direction side) {
        return gregtech.content.cover.CoverWorldInteraction.existingBlockEntity(level, pos)
                        instanceof EnergyNodeBlockEntity node
                ? node.panels().strongSignal(side.getOpposite())
                : 0;
    }
}

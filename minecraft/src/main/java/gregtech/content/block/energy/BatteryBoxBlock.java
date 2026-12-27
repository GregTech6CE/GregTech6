package gregtech.content.block.energy;

import gregtech.content.blockentity.energy.EnergyNodeBlockEntity;
import gregtech.engine.energy.EnergyNodeSpec;
import net.minecraft.core.*;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/** Original battery-box buffer indicator, distinct from the charge inside its batteries. */
public final class BatteryBoxBlock extends EnergyNodeBlock {
    public static final IntegerProperty CHARGE_STATE = IntegerProperty.create("charge_state", 0, 2);

    public BatteryBoxBlock(EnergyNodeSpec spec, Properties properties) {
        super(spec, properties);
        registerDefaultState(defaultBlockState().setValue(CHARGE_STATE, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(CHARGE_STATE);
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

package gregtech.content.block.misc;

import gregtech.content.multiblock.MachineDefinition;
import gregtech.content.registry.GTBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

public class AutoIgniterBlock extends AutoToolBlock {
    public AutoIgniterBlock(Properties properties) {
        this(properties, 32, 1);
    }

    public AutoIgniterBlock(Properties properties, long input, int quality) {
        super(properties, input, quality);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return GTBlockEntities.AUTO_IGNITER.get().create(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        return MachineDefinition.serverTicker(level, type, GTBlockEntities.AUTO_IGNITER.get());
    }
}

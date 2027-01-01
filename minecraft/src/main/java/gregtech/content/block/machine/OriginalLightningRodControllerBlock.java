package gregtech.content.block.machine;

import gregtech.bridge.block.TooltipBlock;
import gregtech.content.blockentity.machine.LightningRodControllerBlockEntity;
import gregtech.content.cover.CoveredBlock;
import gregtech.content.multiblock.MachineDefinition;
import gregtech.content.registry.GTBlockEntities;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** GT6 numeric ID 17998: the controller occupies the bottom-center tungsten wall. */
public final class OriginalLightningRodControllerBlock extends CoveredBlock
        implements gregtech.engine.multiblock.StructurePreviewSource, TooltipBlock {
    public OriginalLightningRodControllerBlock(Properties properties) {
        super(properties);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return MachineDefinition.finish(new LightningRodControllerBlockEntity(pos, state));
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        return MachineDefinition.serverTicker(level, type, GTBlockEntities.LIGHTNING_ROD.get());
    }

    @Override
    public void appendTooltip(ItemStack stack, @Nullable BlockGetter level, List<Component> tooltip, TooltipFlag flag) {
        gregtech.client.UtilityControllerTooltips.lightning(tooltip);
    }

    @Override
    public void setPlacedBy(
            Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        var saved = gregtech.bridge.stack.BlockEntityData.read(stack);
        if (saved != null && level.getBlockEntity(pos) instanceof LightningRodControllerBlockEntity rod)
            rod.restorePersistentState(saved, level.registryAccess());
    }
}

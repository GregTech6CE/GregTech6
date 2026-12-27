package gregtech.content.block.machine;

import gregtech.bridge.block.TooltipBlock;
import gregtech.content.blockentity.machine.VonDaGraaggControllerBlockEntity;
import gregtech.content.cover.CoveredBlock;
import gregtech.content.registry.GTBlockEntities;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The original GT6 17996 spawn inhibitor controller. Its front is fixed downward,
 * so placement and wrench use must not introduce a rotatable facing state.
 */
public final class VonDaGraaggControllerBlock extends CoveredBlock
        implements gregtech.engine.multiblock.StructurePreviewSource, TooltipBlock {

    public VonDaGraaggControllerBlock(Properties properties) {
        super(properties);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new VonDaGraaggControllerBlockEntity(pos, state);
    }

    @Nullable
    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != GTBlockEntities.VON_DA_GRAAGG.get()) return null;
        return (tickLevel, tickPos, tickState, machine) -> VonDaGraaggControllerBlockEntity.serverTick(
                tickLevel, tickPos, tickState, (VonDaGraaggControllerBlockEntity) machine);
    }

    @Override
    public void appendTooltip(ItemStack stack, @Nullable BlockGetter level, List<Component> tooltip, TooltipFlag flag) {
        gregtech.client.UtilityControllerTooltips.vonDaGraagg(tooltip);
    }

    @Override
    public List<ItemStack> getDrops(
            BlockState state, net.minecraft.world.level.storage.loot.LootParams.Builder context) {
        return List.of(new ItemStack(this));
    }
}

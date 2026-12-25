package gregtech.content.block.tool;

import gregtech.content.block.TooltipBlock;
import gregtech.content.blockentity.tool.ProcessingToolBlockEntity;
import net.minecraft.core.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** Existing GT6 utility meshes with real manual recipe processing. */
public final class ProcessingToolBlock extends ShapedToolBlock implements EntityBlock, TooltipBlock {

    public ProcessingToolBlock(String id, Properties properties) {
        super(id, properties);
    }

    private boolean wooden() {
        return toolId().equals("bathing_pot_wood") || toolId().equals("bathing_pot_table_wood");
    }

    @Override
    public int getFlammability(BlockState state, BlockGetter level, BlockPos pos, Direction face) {
        return wooden() ? 100 : super.getFlammability(state, level, pos, face);
    }

    @Override
    public int getFireSpreadSpeed(BlockState state, BlockGetter level, BlockPos pos, Direction face) {
        return wooden() ? 100 : super.getFireSpreadSpeed(state, level, pos, face);
    }

    @Override
    public int tintRgb() {
        return toolId().equals("bathing_pot") || toolId().equals("bathing_pot_table")
                ? gregtech.content.material.Materials.StainlessSteel.getColor()
                : super.tintRgb();
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ProcessingToolBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> net.minecraft.world.level.block.entity.BlockEntityTicker<T> getTicker(
            Level level, BlockState state, net.minecraft.world.level.block.entity.BlockEntityType<T> type) {
        if (level.isClientSide
                || type != gregtech.content.registry.GTBlockEntities.PROCESSING_TOOL.get()
                || toolId().equals("juicer")) return null;
        return (world, pos, blockState, entity) -> {
            if (gregtech.content.tool.OpenVesselRules.rainDue(world.getGameTime()))
                ((ProcessingToolBlockEntity) entity).collectRain();
        };
    }

    @Override
    public InteractionResult useBlock(
            BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        var rotation = super.useBlock(state, level, pos, player, hand, hit);
        if (rotation.consumesAction()) return rotation;
        if (level.getBlockEntity(pos) instanceof ProcessingToolBlockEntity tool) {
            if (level.isClientSide) return tool.clientResult(player, hand, hit.getDirection());
            tool.interact(player, hand, hit.getDirection());
            return InteractionResult.CONSUME;
        }
        return InteractionResult.PASS;
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (!state.is(next.getBlock())
                && !level.isClientSide
                && level.getBlockEntity(pos) instanceof ProcessingToolBlockEntity tool) tool.dropContents();
        super.onRemove(state, level, pos, next, moving);
    }

    @Override
    public java.util.List<net.minecraft.world.item.ItemStack> getDrops(
            BlockState state, net.minecraft.world.level.storage.loot.LootParams.Builder builder) {
        return java.util.List.of(new net.minecraft.world.item.ItemStack(this));
    }

    @Override
    public void appendTooltip(
            ItemStack stack,
            BlockGetter context,
            java.util.List<net.minecraft.network.chat.Component> tooltip,
            net.minecraft.world.item.TooltipFlag flag) {
        gregtech.client.FunctionalBlockTooltips.appendManual(toolId(), getExplosionResistance(), tooltip);
    }
}

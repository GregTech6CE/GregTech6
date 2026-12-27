package gregtech.content.block.machine;

import gregtech.bridge.block.InteractableBlock;
import gregtech.bridge.block.TooltipBlock;
import gregtech.bridge.capability.BlockCapabilities;
import gregtech.content.blockentity.machine.BedrockDrillControllerBlockEntity;
import gregtech.content.cover.CoveredBlock;
import gregtech.content.registry.GTBlockEntities;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/** GT6 numeric ID 17999: real top-center drilling controller, output on its upper side. */
public final class OriginalBedrockDrillControllerBlock extends CoveredBlock
        implements gregtech.engine.multiblock.StructurePreviewSource, TooltipBlock, InteractableBlock {
    @Override
    public InteractionResult useBlock(
            BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof BedrockDrillControllerBlockEntity drill))
            return InteractionResult.PASS;
        if (level.isClientSide) {
            return player.getItemInHand(hand).isEmpty()
                    ? InteractionResult.SUCCESS
                    : gregtech.engine.fluid.FluidContainerInteraction.clientResult(player, hand);
        }
        var tank = BlockCapabilities.fluidHandler(drill, hit.getDirection());
        if (tank != null && gregtech.engine.fluid.FluidContainerInteraction.canInteract(player, hand)) {
            gregtech.engine.fluid.FluidContainerInteraction.use(player, hand, tank);
            return InteractionResult.CONSUME;
        }
        if (player.getItemInHand(hand).isEmpty()) {
            var inventory = BlockCapabilities.itemHandler(drill, Direction.UP);
            if (inventory != null) {
                ItemStack taken = inventory.extractItem(0, 64, false);
                if (!taken.isEmpty() && !player.getInventory().add(taken)) player.drop(taken, false);
            }
            return InteractionResult.CONSUME;
        }
        return InteractionResult.PASS;
    }

    public OriginalBedrockDrillControllerBlock(Properties properties) {
        super(properties);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new BedrockDrillControllerBlockEntity(pos, state);
    }

    @Nullable
    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != GTBlockEntities.BEDROCK_DRILL.get()) return null;
        return (tickLevel, tickPos, tickState, blockEntity) -> BedrockDrillControllerBlockEntity.serverTick(
                tickLevel, tickPos, tickState, (BedrockDrillControllerBlockEntity) blockEntity);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (!state.is(next.getBlock())
                && !level.isClientSide
                && level.getBlockEntity(pos) instanceof BedrockDrillControllerBlockEntity drill) drill.dropContents();
        super.onRemove(state, level, pos, next, moving);
    }

    @Override
    public void appendTooltip(ItemStack stack, @Nullable BlockGetter level, List<Component> tooltip, TooltipFlag flag) {
        gregtech.client.OriginalControllerTooltips.standalone(
                gregtech.content.multiblock.OriginalControllerTooltipData.Family.BEDROCK_DRILL, tooltip);
    }

    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder context) {
        ItemStack stack = new ItemStack(this);
        if (context.getOptionalParameter(LootContextParams.BLOCK_ENTITY)
                instanceof BedrockDrillControllerBlockEntity drill) {
            var data = gregtech.content.cover.ComponentCoverFallback.forItem(
                    drill,
                    gregtech.bridge.stack.NbtCompat.saveForBlockItem(
                            drill, context.getLevel().registryAccess()));
            data.remove("gt.output");
            data.remove("gt.drill_energy");
            data.remove("gt.stone_type");
            data.remove("gt.lubricant");
            // The output slot is dropped separately by onRemove.
            gregtech.bridge.stack.BlockEntityData.write(stack, data);
        }
        return List.of(stack);
    }

    @Override
    protected ItemStack onGetCloneItemStack(
            BlockState state, @Nullable HitResult target, BlockGetter level, BlockPos pos, @Nullable Player player) {
        ItemStack stack = new ItemStack(this);
        if (level.getBlockEntity(pos) instanceof BedrockDrillControllerBlockEntity drill) {
            var data = gregtech.content.cover.ComponentCoverFallback.forItem(
                    drill,
                    gregtech.bridge.stack.NbtCompat.saveForBlockItem(
                            drill, drill.getLevel().registryAccess()));
            data.remove("gt.output");
            data.remove("gt.drill_energy");
            data.remove("gt.stone_type");
            data.remove("gt.lubricant");
            gregtech.bridge.stack.BlockEntityData.write(stack, data);
        }
        return stack;
    }

    @Override
    public void setPlacedBy(
            Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        var saved = gregtech.bridge.stack.BlockEntityData.read(stack);
        if (saved != null && level.getBlockEntity(pos) instanceof BedrockDrillControllerBlockEntity drill)
            drill.restorePersistentState(saved, level.registryAccess());
    }
}

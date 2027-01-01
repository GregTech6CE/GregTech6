package gregtech.content.block.machine;

import gregtech.bridge.block.InteractableBlock;
import gregtech.bridge.block.TooltipBlock;
import gregtech.bridge.stack.BlockEntityData;
import gregtech.content.block.BlockDrops;
import gregtech.content.blockentity.machine.OriginalLargeBoilerControllerBlockEntity;
import gregtech.content.cover.CoveredHorizontalDirectionalBlock;
import gregtech.content.multiblock.MachineDefinition;
import gregtech.content.multiblock.OriginalLargeBoilerParameters.Variant;
import gregtech.content.registry.GTBlockEntities;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.MachineRotationType;
import gregtech.engine.tool.ToolInteractionSpec;
import gregtech.engine.tool.ToolInteractionTarget;
import gregtech.engine.tool.ToolInteractions;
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
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/** Material-specific GT6 large boiler main barometer, original IDs 17201–17205. */
public final class OriginalLargeBoilerControllerBlock extends CoveredHorizontalDirectionalBlock
        implements gregtech.engine.multiblock.StructurePreviewSource,
                ToolInteractionTarget,
                TooltipBlock,
                InteractableBlock {
    private final Variant variant;

    public OriginalLargeBoilerControllerBlock(Variant variant, Properties properties) {
        super(properties);
        this.variant = variant;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    public Variant variant() {
        return variant;
    }

    @Override
    public InteractionResult useBlock(
            BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (ToolInteractions.use(state, level, pos, player, hand, hit))
            return InteractionResult.sidedSuccess(level.isClientSide);
        if (!(level.getBlockEntity(pos) instanceof OriginalLargeBoilerControllerBlockEntity boiler))
            return InteractionResult.PASS;
        InteractionResult tool = boiler.onToolUse(player, hand);
        if (tool != InteractionResult.PASS) return tool;
        if (boiler.isStructureOk()) {
            if (level.isClientSide) return gregtech.engine.fluid.FluidContainerInteraction.clientResult(player, hand);
            return gregtech.engine.fluid.FluidContainerInteraction.interact(player, hand, boiler.directFluidHandler());
        }
        return InteractionResult.PASS;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState()
                .setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    public ToolInteractionSpec toolInteraction(BlockState state, ItemStack tool) {
        return GTToolHelper.isMachineWrench(tool)
                ? ToolInteractionSpec.facing(FACING, MachineRotationType.HORIZONTAL)
                : null;
    }

    @Override
    public void toolStateChanged(Level level, BlockPos pos, BlockState state) {
        if (level.getBlockEntity(pos) instanceof OriginalLargeBoilerControllerBlockEntity boiler)
            gregtech.engine.multiblock.tracking.StructureTracking.invalidate(boiler);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return MachineDefinition.finish(new OriginalLargeBoilerControllerBlockEntity(pos, state));
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        return MachineDefinition.serverTicker(level, type, GTBlockEntities.ORIGINAL_LARGE_BOILER.get());
    }

    @Override
    public void appendTooltip(ItemStack stack, @Nullable BlockGetter level, List<Component> tooltip, TooltipFlag flag) {
        var data = gregtech.bridge.stack.BlockEntityData.read(stack);
        int efficiency = data != null && data.contains("gt.efficiency") ? data.getInt("gt.efficiency") : 10000;
        gregtech.client.FunctionalBlockTooltips.appendLargeBoiler(
                variant.originalId(), efficiency, getExplosionResistance(), tooltip);
    }

    @Override
    protected List<ItemStack> baseDrops(BlockState state, LootParams.Builder context) {
        var entity = context.getOptionalParameter(LootContextParams.BLOCK_ENTITY);
        if (entity instanceof OriginalLargeBoilerControllerBlockEntity boiler && boiler.barometerValue() > 4)
            return java.util.List.of();
        var drops = super.baseDrops(state, context);
        if (entity instanceof OriginalLargeBoilerControllerBlockEntity boiler)
            BlockDrops.updateSelf(
                    this,
                    drops,
                    stack ->
                            BlockEntityData.update(stack, boiler.getType(), tag -> tag.merge(boiler.saveItemConfig())));
        return drops;
    }

    @Override
    protected ItemStack onGetCloneItemStack(
            BlockState state, @Nullable HitResult target, BlockGetter level, BlockPos pos, @Nullable Player player) {
        ItemStack stack = new ItemStack(this);
        if (level.getBlockEntity(pos) instanceof OriginalLargeBoilerControllerBlockEntity boiler)
            BlockEntityData.write(stack, boiler.saveItemConfig(), boiler.getType());
        return stack;
    }

    @Override
    public void setPlacedBy(
            Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        var saved = gregtech.bridge.stack.BlockEntityData.read(stack);
        if (saved != null && level.getBlockEntity(pos) instanceof OriginalLargeBoilerControllerBlockEntity boiler)
            boiler.loadItemConfig(saved);
    }

    @Override
    protected void onPlayerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide
                && !player.isCreative()
                && level.getBlockEntity(pos) instanceof OriginalLargeBoilerControllerBlockEntity boiler
                && boiler.barometerValue() > 4) boiler.explode();
    }
}

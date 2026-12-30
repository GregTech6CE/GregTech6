package gregtech.content.block.machine;

import gregtech.bridge.block.InteractableBlock;
import gregtech.bridge.block.TooltipBlock;
import gregtech.content.cover.CoveredBlock;
import gregtech.content.registry.GTBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class MultiblockPortBlock extends CoveredBlock implements EntityBlock, TooltipBlock, InteractableBlock {
    @Override
    public net.minecraft.world.InteractionResult useBlock(
            BlockState state,
            net.minecraft.world.level.Level level,
            BlockPos pos,
            net.minecraft.world.entity.player.Player player,
            net.minecraft.world.InteractionHand hand,
            net.minecraft.world.phys.BlockHitResult hit) {
        if (level.getBlockEntity(pos) instanceof gregtech.content.blockentity.machine.MultiblockPortBlockEntity part)
            return gregtech.content.logistics.LogisticsCoverInteraction.use(part, level, player, hand, hit);
        return net.minecraft.world.InteractionResult.PASS;
    }

    @Override
    protected void baseStepOn(
            net.minecraft.world.level.Level level,
            BlockPos pos,
            BlockState state,
            net.minecraft.world.entity.Entity entity) {
        if (!level.isClientSide
                && !entity.isSpectator()
                && entity instanceof net.minecraft.world.entity.LivingEntity
                && level.getBlockEntity(pos)
                        instanceof gregtech.content.blockentity.machine.MultiblockPortBlockEntity port) {
            var crucible = port.crucibleController();
            if (crucible != null)
                gregtech.util.GTEntityHelper.applyTemperatureDamage(entity, crucible.getCrucibleTemperature());
        }
        super.baseStepOn(level, pos, state, entity);
    }

    @Override
    public void appendTooltip(
            net.minecraft.world.item.ItemStack stack,
            @javax.annotation.Nullable net.minecraft.world.level.BlockGetter level,
            java.util.List<net.minecraft.network.chat.Component> lines,
            net.minecraft.world.item.TooltipFlag flag) {
        var registryId = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(this);
        if (gregtech.content.multiblock.OriginalMultiblockPartData.byPath(registryId.getPath())
                .isEmpty()) return;
        for (var key : gregtech.content.multiblock.OriginalMultiblockPartData.TOOLTIP_KEYS)
            if (!gregtech.client.CommonBlockTooltips.containsKey(lines, key))
                lines.add(net.minecraft.network.chat.Component.translatable(key)
                        .withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
    }

    public static final net.minecraft.world.level.block.state.properties.BooleanProperty CRUCIBLE_FORMED =
            net.minecraft.world.level.block.state.properties.BooleanProperty.create("crucible_formed");

    @Override
    public int getFlammability(
            BlockState state,
            net.minecraft.world.level.BlockGetter level,
            BlockPos pos,
            net.minecraft.core.Direction side) {
        var registryId = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(this);
        return gregtech.content.multiblock.OriginalMultiblockPartData.byPath(registryId.getPath())
                .map(gregtech.content.multiblock.OriginalMultiblockPartData.Part::flammability)
                .orElse(0);
    }

    @Override
    public int getFireSpreadSpeed(
            BlockState state,
            net.minecraft.world.level.BlockGetter level,
            BlockPos pos,
            net.minecraft.core.Direction side) {
        return getFlammability(state, level, pos, side);
    }

    public MultiblockPortBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(CRUCIBLE_FORMED, false));
    }

    @Override
    protected void createBlockStateDefinition(
            net.minecraft.world.level.block.state.StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(CRUCIBLE_FORMED);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return state.getValue(CRUCIBLE_FORMED) ? RenderShape.INVISIBLE : RenderShape.MODEL;
    }

    @Override
    public net.minecraft.world.phys.shapes.VoxelShape getOcclusionShape(
            BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos) {
        return state.getValue(CRUCIBLE_FORMED)
                ? net.minecraft.world.phys.shapes.Shapes.empty()
                : super.getOcclusionShape(state, level, pos);
    }

    @Override
    public int getLightBlock(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos) {
        return state.getValue(CRUCIBLE_FORMED) ? 0 : super.getLightBlock(state, level, pos);
    }

    @Override
    protected void baseOnRemove(
            BlockState state, net.minecraft.world.level.Level level, BlockPos pos, BlockState next, boolean moving) {
        if (!state.is(next.getBlock())
                && level.getBlockEntity(pos)
                        instanceof gregtech.content.blockentity.machine.MultiblockPortBlockEntity part) {
            MachineRemoval.finish(part::replaced, () -> super.baseOnRemove(state, level, pos, next, moving));
            return;
        }
        super.baseOnRemove(state, level, pos, next, moving);
    }

    /** Base structural-part drop; {@link gregtech.content.cover.CoveredBlock} handles cover loot separately. */
    @Override
    protected java.util.List<net.minecraft.world.item.ItemStack> baseDrops(
            BlockState state, net.minecraft.world.level.storage.loot.LootParams.Builder context) {
        return java.util.List.of(new net.minecraft.world.item.ItemStack(asItem()));
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return GTBlockEntities.MULTIBLOCK_PORT.get().create(pos, state);
    }

    @Override
    protected int baseSignal(
            BlockState state,
            net.minecraft.world.level.BlockGetter level,
            BlockPos pos,
            net.minecraft.core.Direction side) {
        return gregtech.content.logistics.LogisticsCoverSignals.at(level, pos, side.getOpposite());
    }

    @Override
    protected int baseDirectSignal(
            BlockState state,
            net.minecraft.world.level.BlockGetter level,
            BlockPos pos,
            net.minecraft.core.Direction side) {
        return baseSignal(state, level, pos, side);
    }
}

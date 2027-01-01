package gregtech.content.block.misc;

import gregtech.bridge.block.InteractableBlock;
import gregtech.bridge.block.TooltipBlock;
import gregtech.content.block.machine.MachineRemoval;
import gregtech.content.cover.CoverPlacement;
import gregtech.content.cover.CoveredDirectionalBlock;
import gregtech.content.logistics.ExtenderSpec;
import gregtech.content.multiblock.MachineDefinition;
import gregtech.content.registry.GTBlockEntities;
import gregtech.engine.tool.*;
import net.minecraft.core.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;

/** GT6 double-facing extender; bridges independently forward each face straight across. */
public final class SourceExtenderBlock extends CoveredDirectionalBlock
        implements EntityBlock, ToolInteractionTarget, TooltipBlock, InteractableBlock {
    public static final DirectionProperty SECONDARY = DirectionProperty.create("secondary");
    private final ExtenderSpec spec;

    public SourceExtenderBlock(ExtenderSpec spec, Properties properties) {
        super(properties);
        this.spec = spec;
        registerDefaultState(
                defaultBlockState().setValue(FACING, Direction.NORTH).setValue(SECONDARY, Direction.SOUTH));
    }

    public ExtenderSpec spec() {
        return spec;
    }

    @Override
    public InteractionResult useBlock(
            BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        var tool = player.getItemInHand(hand);
        if (level.getBlockEntity(pos) instanceof ExtenderBlockEntity host) {
            var result = gregtech.content.cover.PanelCoverInteraction.use(
                    host, player, hand, CoverPlacement.coverHit(player, hand, hit), true);
            if (result != InteractionResult.PASS) return result;
        }
        if (spec.universal()
                && (GTToolHelper.isSoftHammer(tool) || GTToolHelper.isScrewdriver(tool))
                && level.getBlockEntity(pos) instanceof ExtenderBlockEntity relay) {
            if (!level.isClientSide) {
                var control = relay.machineControl(spec.bridge ? hit.getDirection() : null);
                if (!control.available() || (GTToolHelper.isScrewdriver(tool) && !control.supportsMode())) {
                    player.displayClientMessage(
                            net.minecraft.network.chat.Component.translatable("message.gt6ce.extender.unavailable"),
                            true);
                    return InteractionResult.CONSUME;
                }
                if (GTToolHelper.isScrewdriver(tool)) {
                    int mode = control.setMode((control.mode() + 1) & 15);
                    player.displayClientMessage(
                            net.minecraft.network.chat.Component.translatable("message.gt6ce.extender.mode", mode),
                            true);
                } else {
                    boolean enabled = control.setEnabled(!control.enabled());
                    player.displayClientMessage(
                            net.minecraft.network.chat.Component.translatable(
                                    "message.gt6ce.extender." + (enabled ? "enabled" : "disabled")),
                            true);
                }
                GTToolHelper.damageForUse(tool, 1, player);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        return ToolInteractions.use(state, level, pos, player, hand, hit)
                ? InteractionResult.sidedSuccess(level.isClientSide)
                : InteractionResult.PASS;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, SECONDARY);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var front = context.getNearestLookingDirection();
        return defaultBlockState().setValue(FACING, front).setValue(SECONDARY, front.getOpposite());
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return GTBlockEntities.EXTENDER.get().create(pos, state);
    }

    @Override
    public <T extends BlockEntity> net.minecraft.world.level.block.entity.BlockEntityTicker<T> getTicker(
            Level level, BlockState state, net.minecraft.world.level.block.entity.BlockEntityType<T> type) {
        return MachineDefinition.serverTicker(level, type, GTBlockEntities.EXTENDER.get());
    }

    @Override
    protected int baseSignal(BlockState state, BlockGetter level, BlockPos pos, Direction query) {
        return gregtech.content.cover.CoverWorldInteraction.existingBlockEntity(level, pos)
                        instanceof ExtenderBlockEntity relay
                ? relay.signal(query)
                : 0;
    }

    @Override
    protected int baseDirectSignal(BlockState state, BlockGetter level, BlockPos pos, Direction query) {
        return gregtech.content.cover.CoverWorldInteraction.existingBlockEntity(level, pos)
                        instanceof ExtenderBlockEntity relay
                ? relay.coverStrongSignal(query)
                : 0;
    }

    @Override
    public boolean hasAnalogOutputSignal(BlockState state) {
        return spec.universal();
    }

    @Override
    public int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof ExtenderBlockEntity relay ? relay.comparator(null) : 0;
    }

    @Override
    public ToolInteractionSpec toolInteraction(BlockState state, ItemStack tool) {
        if (spec.bridge) return null;
        if (GTToolHelper.isMonkeyWrench(tool))
            return ToolInteractionSpec.facing(SECONDARY, gregtech.engine.tool.MachineRotationType.ALL);
        return GTToolHelper.isMachineWrench(tool)
                ? ToolInteractionSpec.facing(FACING, gregtech.engine.tool.MachineRotationType.ALL)
                : null;
    }

    @Override
    public void appendTooltip(
            ItemStack stack,
            BlockGetter level,
            java.util.List<net.minecraft.network.chat.Component> lines,
            TooltipFlag flag) {
        lines.add(net.minecraft.network.chat.Component.translatable(
                "tooltip.gt6ce.extender." + (spec.bridge ? "bridge" : "routing")));
        if (!spec.bridge) lines.add(net.minecraft.network.chat.Component.translatable("tooltip.gt6ce.extender.tools"));
        if (spec.universal())
            lines.add(net.minecraft.network.chat.Component.translatable("tooltip.gt6ce.extender.control"));
    }

    @Override
    protected void baseOnRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        MachineRemoval.drop(
                state,
                level,
                pos,
                next,
                ExtenderBlockEntity.class,
                () -> level.updateNeighborsAt(pos, this),
                () -> super.baseOnRemove(state, level, pos, next, moving));
    }

    @Override
    protected java.util.List<ItemStack> baseDrops(
            BlockState state, net.minecraft.world.level.storage.loot.LootParams.Builder builder) {
        return java.util.List.of(new ItemStack(this));
    }
}

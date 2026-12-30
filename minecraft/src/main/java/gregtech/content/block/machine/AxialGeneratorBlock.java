package gregtech.content.block.machine;

import gregtech.bridge.block.InteractableBlock;
import gregtech.bridge.block.TooltipBlock;
import gregtech.content.blockentity.machine.AxialGeneratorBlockEntity;
import gregtech.content.cover.CoveredDirectionalBlock;
import gregtech.content.multiblock.OriginalGeneratorParameters.AxialGrade;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.tool.MachineRotationType;
import java.util.List;
import net.minecraft.core.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;

/** Shared placement, wrench, stop switch and stored-content drops for axial generators. */
public abstract class AxialGeneratorBlock extends CoveredDirectionalBlock
        implements gregtech.engine.multiblock.StructurePreviewSource,
                gregtech.engine.tool.ToolInteractionTarget,
                TooltipBlock,
                InteractableBlock {
    @Override
    public gregtech.engine.tool.ToolInteractionSpec toolInteraction(BlockState state, ItemStack tool) {
        return gregtech.engine.tool.GTToolHelper.isMachineWrench(tool)
                ? gregtech.engine.tool.ToolInteractionSpec.facing(FACING, MachineRotationType.ALL)
                : null;
    }

    private final AxialGrade grade;

    protected AxialGeneratorBlock(AxialGrade grade, Properties properties) {
        super(properties);
        this.grade = grade;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    public AxialGrade grade() {
        return grade;
    }

    @Override
    public InteractionResult useBlock(
            BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (MachineRotationType.handleWrench(state, level, pos, player, hand, hit, FACING, MachineRotationType.ALL))
            return InteractionResult.sidedSuccess(level.isClientSide);
        if (level.getBlockEntity(pos) instanceof AxialGeneratorBlockEntity machine) {
            if (player.isShiftKeyDown() && player.getItemInHand(hand).isEmpty()) {
                if (!level.isClientSide) machine.toggleStopped();
                return InteractionResult.sidedSuccess(level.isClientSide);
            }
            var held = player.getItemInHand(hand);
            if (gregtech.engine.tool.GTToolHelper.matchesTool(held, gregtech.engine.tool.GTToolType.SOFT_HAMMER)) {
                if (!level.isClientSide) {
                    machine.toggleStopped();
                    gregtech.engine.tool.GTToolHelper.damageForToolClickReturn(
                            held,
                            10000,
                            player,
                            hand == InteractionHand.MAIN_HAND
                                    ? net.minecraft.world.entity.EquipmentSlot.MAINHAND
                                    : net.minecraft.world.entity.EquipmentSlot.OFFHAND);
                }
                return InteractionResult.sidedSuccess(level.isClientSide);
            }
            if (machine instanceof gregtech.content.blockentity.machine.LargeTurbineControllerBlockEntity turbine
                    && gregtech.engine.tool.GTToolHelper.matchesTool(held, gregtech.engine.tool.GTToolType.PLUNGER)) {
                if (!level.isClientSide)
                    gregtech.engine.tool.GTToolHelper.damageForToolClickReturn(
                            held,
                            turbine.purgeFluid(),
                            player,
                            hand == InteractionHand.MAIN_HAND
                                    ? net.minecraft.world.entity.EquipmentSlot.MAINHAND
                                    : net.minecraft.world.entity.EquipmentSlot.OFFHAND);
                return InteractionResult.sidedSuccess(level.isClientSide);
            }
            if (machine instanceof GTFluidHandler fluids) {
                if (level.isClientSide)
                    return gregtech.engine.fluid.FluidContainerInteraction.clientResult(player, hand);
                return gregtech.engine.fluid.FluidContainerInteraction.interact(player, hand, fluids);
            }
        }
        return InteractionResult.PASS;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState()
                .setValue(FACING, context.getNearestLookingDirection().getOpposite());
    }

    @Override
    protected List<ItemStack> baseDrops(BlockState state, LootParams.Builder builder) {
        var stack = new ItemStack(this);
        if (builder.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof AxialGeneratorBlockEntity machine) {
            var data = gregtech.content.cover.ComponentCoverFallback.forItem(
                    machine,
                    gregtech.bridge.stack.NbtCompat.saveForBlockItem(
                            machine, builder.getLevel().registryAccess()));
            data.remove("gt.axial.energy");
            data.remove("gt.stopped");
            data.remove("gt.overloaded");
            data.remove("gt.rotor_formed");
            data.remove("gt.rotor_active");
            gregtech.bridge.stack.BlockEntityData.write(stack, data);
        }
        return List.of(stack);
    }

    @Override
    public void appendTooltip(
            ItemStack stack, BlockGetter level, List<net.minecraft.network.chat.Component> lines, TooltipFlag flag) {
        gregtech.client.GeneratorSourceTooltips.append(
                gregtech.content.multiblock.OriginalGeneratorTooltipData.find(grade.id()), lines);
    }
}

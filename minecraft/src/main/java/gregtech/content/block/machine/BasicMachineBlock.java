package gregtech.content.block.machine;

import gregtech.content.blockentity.machine.BasicMachineBlockEntity;
import gregtech.content.blockentity.machine.MachineBlockEntity;
import gregtech.content.blockentity.machine.RecipePanels;
import gregtech.content.multiblock.MachineDefinition;
import gregtech.engine.inventory.BlockContents;
import gregtech.engine.inventory.menu.MachineMenuHost;
import gregtech.engine.machine.BasicMachineSpec;
import gregtech.engine.machine.MachineSpec;
import gregtech.engine.tool.GTToolHelper;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;

/** GT6 basic machine block with wrench rotation (3x3 grid face selection) and right-click GUI. */
public class BasicMachineBlock extends GTFacingMachineBlock
        implements gregtech.engine.multiblock.StructurePreviewSource {

    public static final BooleanProperty RUNNING = BooleanProperty.create("running");

    private final MachineDefinition<BasicMachineSpec, ? extends MachineBlockEntity> definition;

    private Supplier<BlockEntityType<?>> beTypeSupplier = () -> null;

    @Override
    public boolean usesEmptyHand() {
        return true;
    }

    @Override
    public InteractionResult useBlock(
            BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof RecipePanels host) {
            var cover = host.useCovers(player, hand, hit);
            if (cover != InteractionResult.PASS) return cover;
        }
        var wrench = super.useBlock(state, level, pos, player, hand, hit);
        if (wrench != InteractionResult.PASS) return wrench;
        if (be instanceof RecipePanels machine) {
            var result = machine.useMachineTool(player, hand, hit);
            if (result != InteractionResult.PASS) return result;
        }
        // Fluid injection from held fluid container (GT6: right-click machine with fluid cell)
        if (be instanceof RecipePanels basicBe
                && basicSpec().recipeMap().fluidInputTanks > 0
                && gregtech.engine.fluid.FluidContainerInteraction.canInteract(player, hand)) {
            if (level.isClientSide) return InteractionResult.SUCCESS;
            if (gregtech.engine.fluid.FluidContainerInteraction.pour(
                    player, hand, basicBe.componentFluids(hit.getDirection()))) {
                be.setChanged();
                return InteractionResult.CONSUME;
            }
        }

        return useRemainder(state, level, pos, player, hand, be);
    }

    public BasicMachineBlock(
            MachineDefinition<BasicMachineSpec, ? extends MachineBlockEntity> definition, Properties properties) {

        super(
                new MachineSpec(
                        definition.spec().id(),
                        definition.spec().material().getLocalName(),
                        definition.spec().material().getColor(),
                        0,
                        0,
                        definition.spec().textureFolder(),
                        definition.spec().hardness(),
                        definition.spec().blastResistance()),
                properties);

        this.definition = definition;

        registerDefaultState(defaultBlockState()
                .setValue(FACING, Direction.NORTH)
                .setValue(LIT, false)
                .setValue(RUNNING, false));
    }

    public BasicMachineSpec basicSpec() {
        return definition.spec();
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {

        builder.add(FACING, LIT, RUNNING);
    }

    public void setBeTypeSupplier(Supplier<BlockEntityType<?>> supplier) {

        this.beTypeSupplier = supplier;
    }

    @Nullable
    public BlockEntityType<?> beType() {

        return beTypeSupplier.get();
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        return definition.serverTicker(level, type);
    }

    @Override
    public MachineBlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return definition.create(beType(), pos, state);
    }

    // ── Redstone emission from cover_redstone_torch / cover_redstone_repeater ──

    /**
     *
     * GT6's asphalt cover boosts whoever walks over it ({@code CoverAsphalt}: the entity's
     *
     * horizontal motion is multiplied while it moves, is on the ground, is not sneaking and is not in
     *
     * water). It is bound to the Asphalt Panel block ({@code Loader_MultiTileEntities}), so the
     *
     * face that matters is the one being walked on - the machine's top.
     *
     */
    @Override
    protected void baseStepOn(Level level, BlockPos pos, BlockState state, net.minecraft.world.entity.Entity entity) {

        super.baseStepOn(level, pos, state, entity);
    }

    @Override
    protected int baseSignal(BlockState state, BlockGetter level, BlockPos pos, Direction side) {

        BlockEntity be = gregtech.content.cover.CoverWorldInteraction.existingBlockEntity(level, pos);

        if (be instanceof RecipePanels bmbe) {

            return bmbe.panels().signal(side.getOpposite());
        }

        return 0;
    }

    @Override
    protected int baseDirectSignal(BlockState state, BlockGetter level, BlockPos pos, Direction side) {

        return gregtech.content.cover.CoverWorldInteraction.existingBlockEntity(level, pos)
                        instanceof RecipePanels machine
                ? machine.panels().strongSignal(side.getOpposite())
                : 0;
    }

    @Override
    public gregtech.engine.tool.ToolInteractionSpec toolInteraction(BlockState state, ItemStack tool) {
        // The monkey wrench controls automatic transfers on recipe machines, not their facing.
        return GTToolHelper.isMonkeyWrench(tool)
                ? null
                : super.toolInteraction(state, tool);
    }

    private InteractionResult useRemainder(
            BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockEntity be) {

        // Tool-specific actions already ran; an unhandled tool may open the GUI.
        // Igniters run at the item level after the block declines; do not swallow them with the GUI.
        var held = player.getItemInHand(hand);
        if (be instanceof BasicMachineBlockEntity machine
                && gregtech.content.item.behavior.ItemBehaviors.isIgniter(held)
                && machine.consumesTool(held)) return InteractionResult.PASS;

        if (!level.isClientSide && be instanceof MachineMenuHost machine && player instanceof ServerPlayer sp)
            machine.openRecipeMenu(sp);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void neighborChanged(
            BlockState state, Level level, BlockPos pos, Block neighbor, BlockPos neighborPos, boolean moving) {

        if (!level.isClientSide && level.getBlockEntity(pos) instanceof BasicMachineBlockEntity machine)
            machine.adjacentEnergySourcesChanged();

        super.neighborChanged(state, level, pos, neighbor, neighborPos, moving);
    }

    @Override
    protected void baseOnRemove(
            net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.world.level.Level level,
            net.minecraft.core.BlockPos pos,
            net.minecraft.world.level.block.state.BlockState next,
            boolean moving) {
        removeMachine(state, level, pos, next, this, () -> super.baseOnRemove(state, level, pos, next, moving));
    }

    static void removeMachine(
            BlockState state, Level level, BlockPos pos, BlockState next, Block block, Runnable remove) {
        if (!state.is(next.getBlock())
                && level.getBlockEntity(pos) instanceof MachineBlockEntity machine
                && machine instanceof BlockContents contents) {
            // Release adjacent sources before disabling the machine's ports and settling its contents.
            if (level.isClientSide) MachineRemoval.finish(machine::replaced, remove);
            else
                MachineRemoval.finish(
                        () -> {
                            if (machine instanceof BasicMachineBlockEntity basic)
                                basic.machineControl(null).setEnabled(true);
                        },
                        machine::replaced,
                        contents::dropContents,
                        () -> level.updateNeighbourForOutputSignal(pos, block),
                        remove);
            return;
        }
        remove.run();
    }
}

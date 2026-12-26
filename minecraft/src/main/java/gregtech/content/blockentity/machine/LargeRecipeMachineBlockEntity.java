package gregtech.content.blockentity.machine;

import gregtech.api.energy.EnergyType;
import gregtech.api.machine.IoTarget;
import gregtech.api.multiblock.PortChannel;
import gregtech.content.data.GregTechTags;
import gregtech.content.multiblock.LargeMachineLayouts;
import gregtech.engine.energy.FaceConfig;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.machine.MachineAutoIO.Routes;
import gregtech.engine.machine.MachineToolSettings.Transfer;
import gregtech.engine.multiblock.*;
import gregtech.engine.multiblock.tracking.LayoutStructures;
import gregtech.engine.multiblock.tracking.PatternMatch;
import gregtech.engine.multiblock.tracking.StructureDefinition;
import gregtech.engine.multiblock.tracking.StructureLink;
import gregtech.engine.multiblock.tracking.TrackedMultiblock;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import java.util.*;
import javax.annotation.Nullable;
import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** Shared execution, part ownership and tool routing for original large recipe-machine layouts. */
public class LargeRecipeMachineBlockEntity extends BasicMachineBlockEntity
        implements MultiblockPortOwner, TrackedMultiblock, MultiblockToolTarget {
    protected final StructureLink structure = new StructureLink(this);
    private boolean structureFormed;

    public LargeRecipeMachineBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    private boolean originalProcessingController() {
        return spec() != null && spec().suppressSideAutoInput();
    }

    private boolean sourceUnlimitedOutputs() {
        return spec() != null && spec().unlimitedOutputTanks();
    }

    private BlockPos sourcePosition(int right, int up, int back) {
        var front = getBlockState().getValue(HorizontalDirectionalBlock.FACING);
        return worldPosition.relative(front.getClockWise(), right).above(up).relative(front.getOpposite(), back);
    }

    /** Relative coordinates are transformed at transfer time, including after rotation. */
    private BlockPos sourcePosition(IoTarget target) {
        return sourcePosition(target.right(), target.up(), target.back());
    }

    private StructureOutput outlet(PortChannel channel, IoTarget target) {
        return originalProcessingController()
                ? StructureOutput.buffered(channel, target)
                : StructureOutput.port(channel, target);
    }

    private StructureOutput faceOutlet(PortChannel channel, Direction outward) {
        return StructureOutputs.at(
                this, channel, worldPosition.relative(outward), outward.getOpposite(), originalProcessingController());
    }

    // The source multiblock parent suppresses ordinary six-neighbor requests; only explicit layouts opt in.
    protected record EnergySourceCell(int right, int up, int back, String face) {}
    /** Cells whose neighbor is toggled with this controller. Empty means the six neighbors are left alone. */
    protected java.util.List<EnergySourceCell> energySourceCells() {
        if (spec() == null) return java.util.List.of();
        var list = new java.util.ArrayList<EnergySourceCell>();
        for (var source : spec().energySources())
            list.add(new EnergySourceCell(source.right(), source.up(), source.back(), source.face()));
        return list;
    }

    protected String energySourceText() {
        var text = new StringBuilder();
        for (var source : energySourceCells()) {
            if (!text.isEmpty()) text.append(';');
            text.append(source.right())
                    .append(',')
                    .append(source.up())
                    .append(',')
                    .append(source.back())
                    .append(',')
                    .append(source.face());
        }
        return text.toString();
    }

    private Direction energySourceFace(String face) {
        var front = getBlockState().getValue(HorizontalDirectionalBlock.FACING);
        return switch (face) {
            case "UP" -> Direction.UP;
            case "DOWN" -> Direction.DOWN;
            case "LEFT" -> front.getCounterClockWise();
            case "RIGHT" -> front.getClockWise();
            case "FRONT" -> front;
            default -> throw new IllegalStateException("Unknown energy source face: " + face);
        };
    }

    @Override
    protected void updateAdjacentToggleableEnergySources() {
        if (level == null || level.isClientSide || spec() == null || isRemoved()) return;
        for (var source : energySourceCells()) {
            var pos = sourcePosition(source.right(), source.up(), source.back());
            if (level.hasChunkAt(pos))
                gregtech.engine.machine.AdjacentEnergyControl.update(
                        level.getBlockEntity(pos),
                        spec().energyTag(),
                        energySourceFace(source.face()),
                        machineControl(null).enabled());
        }
    }

    private StructureOutput earlyFluidOutput;

    @Override
    public void setSpec(gregtech.engine.machine.BasicMachineSpec spec) {
        super.setSpec(spec);
        if (sourceUnlimitedOutputs()) for (var tank : getTanksOutput()) tank.setCapacity(Long.MAX_VALUE);
        earlyFluidOutput =
                spec.fluidOutputTarget() == null ? null : outlet(PortChannel.FLUID_OUTPUT, spec.fluidOutputTarget());
        var itemSource = spec.itemInputSource();
        var fluidSource = spec.fluidInputSource();
        var itemTarget = spec.itemOutputTarget();
        var inputItems = inputRoute(Transfer.ITEM_INPUT, itemSource, routes.itemInput());
        var inputFluids = inputRoute(Transfer.FLUID_INPUT, fluidSource, routes.fluidInput());
        Runnable outputItems;
        if (itemTarget == null) {
            outputItems = autoIO.face(
                    Transfer.ITEM_OUTPUT,
                    side -> pushItems(faceOutlet(PortChannel.ITEM_OUTPUT, side).withAirDrop()));
        } else {
            var output = outlet(PortChannel.ITEM_OUTPUT, itemTarget);
            outputItems = () -> pushItems(output);
        }
        routes = new Routes(
                inputItems,
                outputItems,
                inputFluids,
                earlyFluidOutput == null ? autoIO.face(Transfer.FLUID_OUTPUT, this::pushFaceFluid) : Routes.NONE);
    }

    private Runnable inputRoute(Transfer transfer, @Nullable IoTarget source, Runnable adjacent) {
        if (source == null) return originalProcessingController() ? Routes.NONE : adjacent;
        if (FaceConfig.autoValid(transfer.side(faceConfig()))) return Routes.NONE;
        return () -> {
            var pos = sourcePosition(source);
            var face = relativeToAbsolute(source.receiver().index());
            if (transfer == Transfer.ITEM_INPUT) autoIO.inputItemsAt(pos, face);
            else autoIO.inputFluidsAt(pos, face);
        };
    }

    private void pushItems(StructureOutput output) {
        StructureOutputs.items(this, output, itemView(), visibleInputSlots());
    }

    @Override
    protected void beforeMachineTick() {
        if (earlyFluidOutput == null || !automaticTransferEnabled(Transfer.FLUID_OUTPUT)) return;
        var tanks = getTanksOutput();
        for (int tank = 0; tank < tanks.length; tank++)
            StructureOutputs.fluid(
                    this, earlyFluidOutput, getTanksInput().length + tank, tanks[tank], Integer.MAX_VALUE);
    }

    private void pushFaceFluid(Direction outward) {
        // A face outlet moves at most 1000 mB of the first available species per tick.
        var tanks = getTanksOutput();
        for (int tank = 0; tank < tanks.length; tank++) {
            if (tanks[tank].isEmpty()) continue;
            StructureOutputs.fluid(
                    this,
                    faceOutlet(PortChannel.FLUID_OUTPUT, outward),
                    getTanksInput().length + tank,
                    tanks[tank],
                    1000);
            break;
        }
    }

    @Override
    protected void loadData(net.minecraft.nbt.CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.loadData(tag, lookup);
        if (sourceUnlimitedOutputs()) for (var tank : getTanksOutput()) tank.setCapacity(Long.MAX_VALUE);
    }

    @Override
    protected boolean usesTimeEnergy() {
        return spec() != null && spec().energyTag() == GregTechTags.Energy.TU;
    }

    @Override
    public long getEnergySizeInputRecommended(EnergyType type, Direction side) {
        return usesTimeEnergy() ? 1 : 512;
    }

    @Override
    public long getEnergySizeInputMin(EnergyType type, Direction side) {
        return inputMinimum();
    }

    @Override
    public long getEnergySizeInputMax(EnergyType type, Direction side) {
        return inputMaximum();
    }

    @Override
    protected boolean structureComplete() {
        return structureOk() && structure.conditionsMet();
    }

    @Override
    protected boolean structureOk() {
        return structureFormed;
    }

    @Override
    public void structureFormedChanged(boolean formed) {
        structureFormed = formed;
    }

    @Override
    public int structureDesign(LargeMachineLayouts.Cell cell, BlockPos pos) {
        if (spec() == null
                || level == null
                || gregtech.content.multiblock.SharedLargeMachineLayouts.overlaid()
                        .contains(spec().machineName())) return cell.design();
        var state = getBlockState();
        return gregtech.content.multiblock.OriginalMultiblockDesigns.resolve(
                spec().machineName(),
                cell.part(),
                cell.design(),
                cell.right(),
                cell.back(),
                gregtech.api.machine.BlockFace.of(LayoutStructures.facing(this).ordinal()),
                state.hasProperty(gregtech.content.block.machine.BasicMachineBlock.RUNNING)
                        && state.getValue(gregtech.content.block.machine.BasicMachineBlock.RUNNING),
                state.hasProperty(gregtech.content.block.machine.BasicMachineBlock.LIT)
                        && state.getValue(gregtech.content.block.machine.BasicMachineBlock.LIT),
                bound -> level.random.nextInt(bound));
    }

    @Override
    public void onStructureBroken() {
        structure.broken();
    }

    /** The declaration owns the layout; no machine-name fallback is allowed here. */
    protected LargeMachineLayouts.Layout structureLayout() {
        return gregtech.content.registry.MultiblockRegistration.layout(this);
    }

    protected boolean validStructureParts() {
        return true;
    }

    protected boolean matchesPart(
            LargeMachineLayouts.Cell cell,
            net.minecraft.world.level.block.Block expected,
            net.minecraft.world.level.block.Block actual) {
        return actual == expected;
    }

    public LargeMachineLayouts.Layout trackedLayout() {
        return structureLayout();
    }

    @Override
    public boolean acceptsTrackedPart(
            LargeMachineLayouts.Cell cell,
            net.minecraft.world.level.block.Block expected,
            net.minecraft.world.level.block.Block actual) {
        return matchesPart(cell, expected, actual);
    }

    @Override
    public boolean structurePartsValid() {
        return validStructureParts();
    }

    public StructureDefinition.Declarative createStructureDefinition() {
        return createLayoutDefinition(this);
    }

    public static StructureDefinition.Declarative createLayoutDefinition(LargeRecipeMachineBlockEntity machine) {
        return LayoutStructures.definition(machine, machine::trackedLayout, () -> {
            var spec = machine.spec();
            return spec == null ? null : spec.machineName();
        });
    }

    @Override
    public boolean isStructureOk() {
        return structure.formed();
    }

    @Override
    public boolean containsToolPosition(BlockPos pos) {
        return worldPosition.equals(pos)
                || structureDefinition().declaredFootprint(this).contains(pos);
    }

    @Override
    public long useMultiblockTool(UseOnContext context, List<Component> messages) {
        if (level == null
                || level.isClientSide
                || isRemoved()
                || spec() == null
                || !containsToolPosition(context.getClickedPos())) return 0;
        if (GTToolHelper.matchesTool(context.getItemInHand(), GTToolType.BUILDER_WAND)) {
            return gregtech.engine.multiblock.MultiblockTools.buildTracked(context, this);
        }
        if (GTToolHelper.matchesTool(context.getItemInHand(), GTToolType.MAGNIFYING_GLASS)) {
            appendMachineInspection(messages);
            messages.add(Component.literal(MultiblockToolRules.structureMessage(structureFormed, isStructureOk())));
            if (!structureFormed) MultiblockTools.appendDiagnosis(this, messages);
            return MultiblockToolRules.MAGNIFIER_COST;
        }
        return 0;
    }

    @Override
    public boolean applyStructure(PatternMatch match) {
        return spec() != null && structure.bind(match, StructureDefinition.ClaimPolicy.PER_CELL);
    }

    @Override
    public void applyIncompleteStructure(PatternMatch match) {
        if (structureLayout() == null) releaseStructureClaims();
        else if (spec() != null) structure.bindForTools(match);
    }

    @Override
    public void releaseStructureClaims() {
        structure.releaseClaims();
    }

    @Override
    public void onLoad() {
        super.onLoad();
        structure.attach();
    }

    @Override
    public void onChunkUnloaded() {
        structure.unload();
        super.onChunkUnloaded();
    }

    @Override
    public void setRemoved() {
        structure.remove();
        super.setRemoved();
    }

    @Override
    public GTItemHandler portItems(MultiblockLayout.Role role) {
        return ioPorts == null ? null : ioPorts.structureItems(role);
    }

    @Override
    public GTFluidHandler portFluids(MultiblockLayout.Role role) {
        return ioPorts == null ? null : ioPorts.structureFluids(role);
    }

    @Override
    public GTFluidHandler portFluidTank(MultiblockLayout.Role role, int tank) {
        return ioPorts == null ? null : ioPorts.structureTank(role, tank);
    }

    @Override
    public long portEnergyInputMin(MultiblockLayout.Role role, EnergyType type) {
        return inputMinimum();
    }

    @Override
    public long portEnergyInputMax(MultiblockLayout.Role role, EnergyType type) {
        return inputMaximum();
    }

    @Override
    public Collection<EnergyType> portEnergyTypes(MultiblockLayout.Role role) {
        return role != null && !usesTimeEnergy() && role.allows(gregtech.api.multiblock.PortChannel.ENERGY_INPUT)
                ? List.of(spec().energyTag())
                : List.of();
    }

    @Override
    public long portEnergyStored(MultiblockLayout.Role role, EnergyType type) {
        return portEnergyTypes(role).contains(type) ? getEnergyTick() : 0;
    }

    @Override
    public long portEnergyCapacity(MultiblockLayout.Role role, EnergyType type) {
        return portEnergyTypes(role).contains(type) ? inputMaximum() : 0;
    }

    @Override
    public long injectPortEnergy(MultiblockLayout.Role role, EnergyType type, long size, long amount, boolean execute) {
        return portEnergyTypes(role).contains(type) && isStructureOk()
                ? doEnergyInjection(type, null, size, amount, execute)
                : 0;
    }
}

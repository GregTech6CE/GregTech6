package gregtech.content.blockentity.machine;

import gregtech.api.energy.EnergyType;
import gregtech.content.data.GregTechTags;
import gregtech.content.multiblock.LargeMachineLayouts;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.machine.MachineAutoIO;
import gregtech.engine.multiblock.*;
import gregtech.engine.multiblock.tracking.LayoutStructures;
import gregtech.engine.multiblock.tracking.PatternMatch;
import gregtech.engine.multiblock.tracking.StructureClaims;
import gregtech.engine.multiblock.tracking.StructureDefinition;
import gregtech.engine.multiblock.tracking.StructureTracking;
import gregtech.engine.multiblock.tracking.TrackedMultiblock;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import java.util.*;
import javax.annotation.Nullable;
import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** Shared execution, part ownership and tool routing for original large recipe-machine layouts. */
public class LargeRecipeMachineBlockEntity extends BasicMachineBlockEntity
        implements MultiblockPortOwner, TrackedMultiblock, MultiblockToolTarget {
    private final PartBindings<BlockPos, MultiblockLayout.Role> bindings = new PartBindings<>();
    private boolean structureFormed;
    private java.util.List<AddonEnergyPartBlockEntity> conditionParts = java.util.List.of();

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

    private Direction declaredFace(gregtech.api.machine.MachineFace face) {
        return relativeToAbsolute(face.index());
    }

    private record Placed(BlockPos pos, Direction face) {}

    private Placed place(int right, int up, int back, Direction face) {
        return new Placed(sourcePosition(right, up, back), face);
    }

    private Placed declared(gregtech.api.machine.IoTarget target) {
        return target == null
                ? null
                : place(target.right(), target.up(), target.back(), declaredFace(target.receiver()));
    }

    private record OutputCell(int right, int up, int back, Direction face, String label) {}

    private OutputCell outputCell(boolean items) {
        if (spec() == null) return null;
        var declared = items ? spec().itemOutputTarget() : spec().fluidOutputTarget();
        if (declared == null) return null;
        return new OutputCell(
                declared.right(),
                declared.up(),
                declared.back(),
                declaredFace(declared.receiver()),
                declared.right() + "," + declared.up() + "," + declared.back() + ","
                        + outputLabelFace(declared.receiver()));
    }
    /** The snapshot still prints the original UP and DOWN tokens. TOP and BOTTOM are those directions. */
    private static String outputLabelFace(gregtech.api.machine.MachineFace face) {
        return switch (face) {
            case TOP -> "UP";
            case BOTTOM -> "DOWN";
            default -> face.name();
        };
    }
    /** Relative cell the processing path pushes to. Empty when this controller does not name one. */
    protected String outputCellLabel(boolean items) {
        var cell = outputCell(items);
        return cell == null ? "" : cell.label();
    }

    private Placed itemOutput() {
        var cell = outputCell(true);
        return cell == null ? null : place(cell.right(), cell.up(), cell.back(), cell.face());
    }

    private Placed fluidOutput() {
        var cell = outputCell(false);
        return cell == null ? null : place(cell.right(), cell.up(), cell.back(), cell.face());
    }

    private GTItemHandler itemsAt(BlockPos pos, Direction face) {
        if (level == null || !level.hasChunkAt(pos)) return null;
        var be = level.getBlockEntity(pos);
        if (be instanceof gregtech.engine.multiblock.BoundMachinePort part && part.isBoundTo(worldPosition))
            return null;
        return gregtech.engine.capability.BlockCapabilities.itemHandler(be, face);
    }

    private GTFluidHandler fluidsAt(BlockPos pos, Direction face) {
        if (level == null || !level.hasChunkAt(pos)) return null;
        var be = level.getBlockEntity(pos);
        if (be instanceof gregtech.engine.multiblock.BoundMachinePort part && part.isBoundTo(worldPosition))
            return null;
        return gregtech.engine.capability.BlockCapabilities.fluidHandler(be, face);
    }

    private void pushItems(BlockPos pos, Direction face) {
        StructureOutputs.items(
                this,
                StructureOutputs.at(
                        this,
                        gregtech.api.multiblock.PortChannel.ITEM_OUTPUT,
                        pos,
                        face,
                        originalProcessingController()),
                itemView(),
                visibleInputSlots());
    }

    private void pushFluids(BlockPos pos, Direction face) {
        var tanks = getTanksOutput();
        if (tanks == null) return;
        var output = StructureOutputs.at(
                this, gregtech.api.multiblock.PortChannel.FLUID_OUTPUT, pos, face, originalProcessingController());
        for (int tank = 0; tank < tanks.length; tank++)
            StructureOutputs.fluid(this, output, getTanksInput().length + tank, tanks[tank], Integer.MAX_VALUE);
    }

    private void pullItems(BlockPos pos, Direction face) {
        var source = itemsAt(pos, face);
        if (source == null) return;
        int inputCount = visibleInputSlots();
        if (inputCount <= 0) return;
        for (int srcSlot = 0; srcSlot < source.getSlots(); srcSlot++) {
            ItemStack stack = source.getStackInSlot(srcSlot);
            if (stack.isEmpty()) continue;
            for (int i = 0; i < inputCount; i++) {
                if (!canInsertAutomatically(i, stack)) continue;
                ItemStack remaining = itemView().insertItem(i, stack.copy(), true);
                int toTake = stack.getCount() - remaining.getCount();
                if (toTake <= 0) continue;
                ItemStack extracted = source.extractItem(srcSlot, toTake, false);
                if (!extracted.isEmpty()) {
                    ItemStack leftover = itemView().insertItem(i, extracted, false);
                    returnOrDrop(leftover, source);
                    if (source.getStackInSlot(srcSlot).isEmpty()) break;
                    stack = source.getStackInSlot(srcSlot);
                }
            }
        }
    }

    private void pullFluids(BlockPos pos, Direction face) {
        var source = fluidsAt(pos, face);
        if (source == null) return;
        MachineAutoIO.pullFluids(source, this);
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

    @Override
    public void setSpec(gregtech.engine.machine.BasicMachineSpec spec) {
        super.setSpec(spec);
        if (sourceUnlimitedOutputs()) for (var tank : getTanksOutput()) tank.setCapacity(Long.MAX_VALUE);
    }

    @Override
    protected void autoInputItems(net.minecraft.world.level.Level level, BlockPos pos, int side) {
        if (declared(spec() == null ? null : spec().itemInputSource()) != null || originalProcessingController())
            return;
        super.autoInputItems(level, pos, side); // Source getItemInputTarget returns null.
    }

    @Override
    protected void autoInputFluids(net.minecraft.world.level.Level level, BlockPos pos, int side) {
        if (declared(spec() == null ? null : spec().fluidInputSource()) != null || originalProcessingController())
            return;
        super.autoInputFluids(level, pos, side); // Source getFluidInputTarget returns null.
    }

    @Override
    protected void positionedItemInput() {
        var source = declared(spec() == null ? null : spec().itemInputSource());
        if (source != null) pullItems(source.pos(), source.face());
    }

    @Override
    protected void positionedFluidInput() {
        var source = declared(spec() == null ? null : spec().fluidInputSource());
        if (source != null) pullFluids(source.pos(), source.face());
    }

    @Override
    protected void positionedItemOutput() {
        var output = itemOutput();
        if (output != null) pushItems(output.pos(), output.face());
    }

    @Override
    protected void beforeMachineTick() {
        super.beforeMachineTick();
        if (!automaticTransferEnabled(gregtech.engine.machine.MachineToolSettings.Transfer.FLUID_OUTPUT)) return;
        var output = fluidOutput();
        if (output == null) return;
        if (spec().fluidOutputTarget() == null && faceConfig().fluidAutoOutput() < 0) return;
        pushFluids(output.pos(), output.face());
    }

    @Override
    protected void autoOutputFluids(net.minecraft.world.level.Level level, BlockPos pos, int side) {
        if (fluidOutput() != null) return; // Already moved before work, including while stopped/unformed.
        Direction outward = relativeToAbsolute(side);
        var output = StructureOutputs.at(
                this,
                gregtech.api.multiblock.PortChannel.FLUID_OUTPUT,
                pos.relative(outward),
                outward.getOpposite(),
                originalProcessingController());
        var tanks = getTanksOutput();
        // Face auto-output keeps the basic machine's one-fluid, 1000 L per tick limit.
        for (int tank = 0; tank < tanks.length; tank++)
            if (!tanks[tank].isEmpty()) {
                StructureOutputs.fluid(this, output, getTanksInput().length + tank, tanks[tank], 1000);
                break;
            }
    }

    @Override
    protected void autoOutputItems(net.minecraft.world.level.Level level, BlockPos pos, int side) {
        var output = itemOutput();
        if (output == null) {
            Direction outward = relativeToAbsolute(side);
            StructureOutputs.items(
                    this,
                    StructureOutputs.at(
                                    this,
                                    gregtech.api.multiblock.PortChannel.ITEM_OUTPUT,
                                    pos.relative(outward),
                                    outward.getOpposite(),
                                    originalProcessingController())
                            .withAirDrop(),
                    itemView(),
                    visibleInputSlots());
            return;
        }
        pushItems(output.pos(), output.face());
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
    protected int efficiency() {
        return spec().processingEfficiency();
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
        return structureOk() && conditionPartsMet();
    }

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
    /** Only the edge rebuilds this list; a formed tick never walks the shell. */
    @Override
    public void onStructureFormed() {
        java.util.ArrayList<AddonEnergyPartBlockEntity> found = new java.util.ArrayList<>();
        if (level != null)
            for (BlockPos pos : bindings.positions())
                if (level.getBlockEntity(pos) instanceof AddonEnergyPartBlockEntity part) found.add(part);
        conditionParts = java.util.List.copyOf(found);
    }

    @Override
    public void onStructureBroken() {
        conditionParts = java.util.List.of();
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
        return StructureTracking.query(this);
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
    /** Claims a match the incremental evaluator already built, without reading the layout again. */
    @Override
    public boolean applyStructure(PatternMatch match) {
        return updateStructureBindings(matchedParts(match), true);
    }

    @Override
    public void applyIncompleteStructure(PatternMatch match) {
        // Custom subclasses with their own claim table retain their existing release policy.
        if (structureLayout() == null) {
            releaseStructureClaims();
            return;
        }
        updateStructureBindings(matchedParts(match), false);
    }

    private List<LargeMachineLayouts.Placed> matchedParts(PatternMatch match) {
        var parts = new ArrayList<LargeMachineLayouts.Placed>();
        for (var fixed : match.fixedCells()) parts.add(new LargeMachineLayouts.Placed(fixed.cell(), fixed.pos()));
        parts.addAll(match.repeatPlaced());
        return parts;
    }
    /** Incomplete shells keep tool routing; port capabilities still require a formed controller. */
    private boolean updateStructureBindings(List<LargeMachineLayouts.Placed> matched, boolean complete) {
        if (level == null || spec() == null || isRemoved()) return false;
        var parts = new LinkedHashMap<BlockPos, MultiblockLayout.Role>();
        for (var placed : matched) {
            var cell = placed.cell();
            if (cell.role() == MultiblockLayout.Role.AIR || cell.plainBlock()) continue;
            if (level.getBlockEntity(placed.pos()) instanceof MultiblockPortBlockEntity port
                    && port.canBind(worldPosition)) {
                parts.put(placed.pos(), cell.role());
            } else complete = false;
        }
        var claimed = StructureClaims.update(
                this,
                bindings,
                parts,
                pos -> ((MultiblockPortBlockEntity) level.getBlockEntity(pos)).canBind(worldPosition),
                (pos, role) -> ((MultiblockPortBlockEntity) level.getBlockEntity(pos)).bind(worldPosition, role),
                this::release);
        if (claimed == StructureClaims.Result.FAILED) return false;
        return complete;
    }

    @Override
    public void releaseStructureClaims() {
        bindings.clear(this::release);
        StructureClaims.cleared(this);
    }

    /** Bound condition parts must all be satisfied. A structure with none works as before. */
    private boolean conditionPartsMet() {
        if (level == null) return true;
        for (AddonEnergyPartBlockEntity part : conditionParts) if (!part.satisfied()) return false;
        return true;
    }

    private void release(BlockPos pos) {
        if (level != null
                && level.hasChunkAt(pos)
                && level.getBlockEntity(pos) instanceof MultiblockPortBlockEntity part) part.release(worldPosition);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide) StructureTracking.attach(this);
    }

    @Override
    public void onChunkUnloaded() {
        StructureTracking.onChunkUnloaded(this);
        super.onChunkUnloaded();
    }

    @Override
    public void setRemoved() {
        if (!StructureTracking.unloading(this)) bindings.clear(this::release);
        StructureTracking.onRemoved(this);
        super.setRemoved();
    }

    private final Map<MultiblockLayout.Role, GTItemHandler> itemPorts = new EnumMap<>(MultiblockLayout.Role.class);
    private final Map<MultiblockLayout.Role, GTFluidHandler> fluidPorts = new EnumMap<>(MultiblockLayout.Role.class);

    @Override
    public GTItemHandler portItems(MultiblockLayout.Role role) {
        if (role == null) return null;
        return !role.allows(gregtech.api.multiblock.PortChannel.ITEM_INPUT)
                        && !role.allows(gregtech.api.multiblock.PortChannel.ITEM_OUTPUT)
                ? null
                : itemPorts.computeIfAbsent(role, this::createItemPort);
    }

    private GTItemHandler createItemPort(MultiblockLayout.Role role) {
        return new GTItemHandler() {
            public int getSlots() {
                return itemView().getSlots();
            }

            public ItemStack getStackInSlot(int slot) {
                return itemView().getStackInSlot(slot);
            }

            public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                return role.allows(gregtech.api.multiblock.PortChannel.ITEM_INPUT)
                                && slot >= 0
                                && slot < visibleInputSlots()
                                && canInsertAutomatically(slot, stack)
                        ? itemView().insertItem(slot, stack, simulate)
                        : stack;
            }

            public ItemStack extractItem(int slot, int amount, boolean simulate) {
                return role.allows(gregtech.api.multiblock.PortChannel.ITEM_OUTPUT) && slot >= visibleInputSlots()
                        ? itemView().extractItem(slot, amount, simulate)
                        : ItemStack.EMPTY;
            }

            public int getSlotLimit(int slot) {
                return itemView().getSlotLimit(slot);
            }

            public boolean isItemValid(int slot, ItemStack stack) {
                return role.allows(gregtech.api.multiblock.PortChannel.ITEM_INPUT)
                        && slot >= 0
                        && slot < visibleInputSlots()
                        && canInsertAutomatically(slot, stack)
                        && itemView().isItemValid(slot, stack);
            }
        };
    }

    @Override
    public GTFluidHandler portFluids(MultiblockLayout.Role role) {
        if (role == null) return null;
        return !role.allows(gregtech.api.multiblock.PortChannel.FLUID_INPUT)
                        && !role.allows(gregtech.api.multiblock.PortChannel.FLUID_OUTPUT)
                ? null
                : fluidPorts.computeIfAbsent(role, this::createFluidPort);
    }

    private GTFluidHandler createFluidPort(MultiblockLayout.Role role) {
        return new GTFluidHandler() {
            public int getTanks() {
                return LargeRecipeMachineBlockEntity.this.getTanks();
            }

            public FluidAmount getFluidInTank(int tank) {
                return LargeRecipeMachineBlockEntity.this.getFluidInTank(tank);
            }

            public int getTankCapacity(int tank) {
                return LargeRecipeMachineBlockEntity.this.getTankCapacity(tank);
            }

            public boolean isFluidValid(int tank, FluidAmount stack) {
                return role.allows(gregtech.api.multiblock.PortChannel.FLUID_INPUT)
                        && tank >= 0
                        && tank < getTanks()
                        && LargeRecipeMachineBlockEntity.this.isFluidValid(tank, stack);
            }

            public int fill(FluidAmount stack, FluidAction action) {
                return role.allows(gregtech.api.multiblock.PortChannel.FLUID_INPUT)
                        ? LargeRecipeMachineBlockEntity.this.fill(stack, action)
                        : 0;
            }

            public FluidAmount drain(FluidAmount stack, FluidAction action) {
                return role.allows(gregtech.api.multiblock.PortChannel.FLUID_OUTPUT)
                        ? LargeRecipeMachineBlockEntity.this.drain(stack, action)
                        : FluidAmount.EMPTY;
            }

            public FluidAmount drain(int amount, FluidAction action) {
                return role.allows(gregtech.api.multiblock.PortChannel.FLUID_OUTPUT)
                        ? LargeRecipeMachineBlockEntity.this.drain(amount, action)
                        : FluidAmount.EMPTY;
            }
        };
    }

    @Override
    public GTFluidHandler portFluidTank(MultiblockLayout.Role role, int tank) {
        if (role == null || tank < 0 || tank >= getTanks()) return null;
        var inputs = getTanksInput();
        boolean input = tank < inputs.length;
        var storage = input ? inputs[tank] : getTanksOutput()[tank - inputs.length];
        return new gregtech.engine.fluid.FluidPort(
                storage,
                input && role.allows(gregtech.api.multiblock.PortChannel.FLUID_INPUT),
                !input && role.allows(gregtech.api.multiblock.PortChannel.FLUID_OUTPUT));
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

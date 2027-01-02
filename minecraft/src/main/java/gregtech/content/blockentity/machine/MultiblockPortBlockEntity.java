package gregtech.content.blockentity.machine;

import gregtech.api.energy.EnergyType;
import gregtech.api.multiblock.PortChannel;
import gregtech.api.platform.machine.MachineControl;
import gregtech.bridge.platform.ModelValues;
import gregtech.content.blockentity.WithMachineEnergy;
import gregtech.content.logistics.LogisticsCovers;
import gregtech.engine.energy.EnergyBlockDefaults;
import gregtech.engine.fluid.FluidToolTarget;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.machine.ControlPanel;
import gregtech.engine.machine.NativeMachinePorts;
import gregtech.engine.multiblock.*;
import gregtech.engine.multiblock.tracking.WorldStructureClaims;
import java.util.*;
import java.util.function.Function;
import javax.annotation.Nullable;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/** Transient binding is rebuilt after chunk load; no duplicated inventory or heat is stored here. */
public class MultiblockPortBlockEntity extends MachineBlockEntity
        implements WithMachineEnergy,
                gregtech.content.logistics.LogisticsCoverHost,
                gregtech.engine.machine.ITileEntityCrucible,
                gregtech.engine.multiblock.BoundMachinePort,
                FluidToolTarget,
                MultiblockToolTarget,
                MachineControl.Provider {
    private final LogisticsCovers covers = new LogisticsCovers(this, this);
    private BlockPos controller;
    private MultiblockLayout.Role role;
    private boolean chunkUnloading;
    /** Original {@code gt.design}. Zero is the default texture and is omitted from NBT. */
    private int design;

    public static final ModelValues.Key<Integer> DESIGN = ModelValues.key();
    private int designSaved;
    private boolean designHeld;

    public MultiblockPortBlockEntity(BlockPos pos, BlockState state) {
        this(gregtech.content.registry.GTBlockEntities.MULTIBLOCK_PORT.get(), pos, state);
    }

    protected MultiblockPortBlockEntity(
            net.minecraft.world.level.block.entity.BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state, StateFormat.FLAT);
        exposeFluids(this::fluidView);
        exposeItems(this::itemView);
    }

    protected BlockPos controllerPos() {
        return level instanceof ServerLevel server ? WorldStructureClaims.owner(server, worldPosition) : controller;
    }

    protected MultiblockLayout.Role boundRole() {
        return role;
    }

    private MultiblockPortOwner owner() {
        BlockPos ownerPos = controllerPos();
        if (isRemoved() || level == null || ownerPos == null || !level.hasChunkAt(ownerPos)) return null;
        var entity = level.getBlockEntity(ownerPos);
        return entity instanceof MultiblockPortOwner owner && !entity.isRemoved() ? owner : null;
    }

    public boolean hasFormedController() {
        var target = owner();
        return target != null && target.isStructureOk();
    }

    /** Read-only lookup for cover and shape queries; never create a pending controller. */
    public @Nullable gregtech.engine.multiblock.tracking.TrackedMultiblock coverController() {
        var entity = gregtech.content.cover.CoverWorldInteraction.existingBlockEntity(level, controllerPos());
        return entity instanceof gregtech.engine.multiblock.tracking.TrackedMultiblock tracked ? tracked : null;
    }

    private @Nullable MachineControl controllerControl(Direction side) {
        if (!canRead()) return null;
        var target = owner();
        return target instanceof net.minecraft.world.level.block.entity.BlockEntity entity && target.isStructureOk()
                ? MachineControl.find(entity, side)
                : null;
    }

    @Override
    public @Nullable MachineControl machineControl(Direction side) {
        connect();
        if (controllerControl(side) == null) return null;
        return new ControlPanel.Relay(context) {
            @Override
            protected <T> T forward(T absent, Function<MachineControl, T> operation) {
                var target = controllerControl(side);
                return target == null ? absent : operation.apply(target);
            }

            public long progress() {
                return forward(0L, MachineControl::progress);
            }

            public long progressMax() {
                return forward(0L, MachineControl::progressMax);
            }

            public long progressPerTick() {
                return forward(0L, MachineControl::progressPerTick);
            }

            public long energy() {
                return forward(0L, MachineControl::energy);
            }

            public long energyCapacity() {
                return forward(0L, MachineControl::energyCapacity);
            }

            public int externalSignal(Direction face) {
                return forward(0, target -> target.externalSignal(face));
            }

            public boolean setExternalSignal(Direction face, int signal) {
                return forward(
                        false, target -> canMutate() && context.revalidate() && target.setExternalSignal(face, signal));
            }
        };
    }

    /** Original SensorTE reads the cached controller directly, preserving the measured side.
     * This does not expose an item/fluid transport capability or bypass its role restrictions. */
    public net.minecraft.world.level.block.entity.BlockEntity sensorTarget() {
        var target = owner();
        return target instanceof net.minecraft.world.level.block.entity.BlockEntity entity && !entity.isRemoved()
                ? entity
                : this;
    }
    /** Original part funnel/tap access checks the formed controller, not transport role bits. */
    @Override
    public GTFluidHandler fluidToolHandler(Direction side, boolean filling) {
        connect();
        if (!canRead()) return null;
        return NativeMachinePorts.tool(context, FluidToolTarget.relay(this::toolController, host -> {
            var tools = ProtocolSlot.FLUID_TOOL.find(host, side);
            if (tools != null) return tools.fluidToolHandler(side, filling);
            // Preserve existing access for controllers whose original tool path is not ported yet.
            return fallbackFluidToolHandler(side);
        }));
    }

    protected @Nullable GTFluidHandler fallbackFluidToolHandler(Direction side) {
        return gregtech.bridge.capability.BlockCapabilities.fluidHandler(this, side);
    }

    private @Nullable MultiblockPortOwner toolController() {
        if (!canRead()) return null;
        var host = owner();
        return host != null && host.isStructureOk() ? host : null;
    }

    @Override
    public boolean containsToolPosition(BlockPos pos) {
        return worldPosition.equals(pos);
    }

    @Override
    public long useMultiblockTool(
            net.minecraft.world.item.context.UseOnContext context,
            List<net.minecraft.network.chat.Component> messages) {
        if (level == null || level.isClientSide || isRemoved()) return 0;
        var held = context.getItemInHand();
        if (!gregtech.engine.tool.GTToolHelper.matchesTool(held, gregtech.engine.tool.GTToolType.BUILDER_WAND)
                && !gregtech.engine.tool.GTToolHelper.matchesTool(
                        held, gregtech.engine.tool.GTToolType.MAGNIFYING_GLASS)) return 0;
        var host = owner();
        if (host == null) {
            // Atomic structures have no transport bindings until complete. Tool lookup is read-only.
            var target = level instanceof ServerLevel server
                    ? gregtech.engine.multiblock.tracking.StructureWatchIndex.toolTarget(server, worldPosition)
                    : null;
            if (target != null) {
                if (gregtech.engine.tool.GTToolHelper.matchesTool(held, gregtech.engine.tool.GTToolType.BUILDER_WAND))
                    return MultiblockTools.buildTracked(context, target);
                MultiblockTools.appendDiagnosis(target, messages);
                return MultiblockToolRules.MAGNIFIER_COST;
            }
            messages.add(net.minecraft.network.chat.Component.translatable(MultiblockToolRules.NO_CONTROLLER));
            return MultiblockToolRules.MAGNIFIER_COST;
        }
        if (host instanceof MultiblockToolTarget tools) {
            if (tools.containsToolPosition(worldPosition)) return tools.useMultiblockTool(context, messages);
            release(controllerPos()); // A stale binding must not route a click outside the owner's shell.
        }
        if (host instanceof gregtech.engine.multiblock.tracking.TrackedMultiblock tracked
                && tracked.structureDefinition().declaredFootprint(tracked).contains(worldPosition))
            return gregtech.engine.multiblock.MultiblockTools.buildTracked(context, tracked);
        return 0;
    }

    public boolean isBoundTo(BlockPos owner) {
        return owner != null && owner.equals(controllerPos());
    }
    /** Per-cell claim diffing checks the derived cache too after a part BE was recreated. */
    public boolean hasBindingCache(BlockPos owner, MultiblockLayout.Role role) {
        return isBoundTo(owner) && owner.equals(controller) && this.role == role;
    }

    public boolean canBind(BlockPos owner) {
        if (level instanceof ServerLevel server) return WorldStructureClaims.canClaim(server, worldPosition, owner);
        return controller == null || controller.equals(owner) || owner() == null;
    }

    public int structureDesign() {
        return design;
    }

    /** Remembers the previous index, then writes {@code gt.design}. A second call keeps the first remembered value. */
    public void applyStructureDesign(int next) {
        if (next < 0) return;
        if (!designHeld) {
            designSaved = design;
            designHeld = true;
        }
        setStructureDesign(next);
    }

    /** Puts back the index from before {@link #applyStructureDesign}. */
    public void restoreStructureDesign() {
        if (!designHeld) return;
        int previous = designSaved;
        designHeld = false;
        designSaved = 0;
        setStructureDesign(previous);
    }

    private void setStructureDesign(int next) {
        int clamped = Math.max(0, Math.min(255, next));
        if (design == clamped && level != null) {
            setChanged();
            return;
        }
        design = clamped;
        setChanged();
        if (level != null && !level.isClientSide)
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        if (level != null && level.isClientSide) requestModelDataUpdate();
    }

    public void bind(BlockPos owner, MultiblockLayout.Role role) {
        if (level instanceof ServerLevel server && !WorldStructureClaims.claim(server, worldPosition, owner)) return;
        this.controller = owner.immutable();
        this.role = role;
        gregtech.engine.multiblock.tracking.ClientFormedSync.send(this);
        updateCrucibleVisual(owner() instanceof gregtech.engine.multiblock.CrucibleStructureOwner);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (!canMutate()) return;
        chunkUnloading = false;
        // Bindings are rebuilt by the controller; never keep a saved invisible orphan wall.
        updateCrucibleVisual(false);
        if (designHeld && canMutate()) restoreStructureDesign();
    }

    @Override
    public void onChunkUnloaded() {
        chunkUnloading = true;
        if (level instanceof ServerLevel server) WorldStructureClaims.partUnloaded(server, worldPosition);
        super.onChunkUnloaded();
    }

    @Override
    public void setRemoved() {
        if (!chunkUnloading && level instanceof ServerLevel server)
            WorldStructureClaims.partRemoved(server, worldPosition);
        super.setRemoved();
    }

    private void updateCrucibleVisual(boolean formed) {
        if (level == null || level.isClientSide) return;
        var property = gregtech.content.block.machine.MultiblockPortBlock.CRUCIBLE_FORMED;
        var state = level.getBlockState(worldPosition);
        if (state.hasProperty(property) && state.getValue(property) != formed)
            level.setBlock(worldPosition, state.setValue(property, formed), 3);
    }

    public void release(BlockPos owner) {
        if (isBoundTo(owner)) {
            if (level instanceof ServerLevel server) WorldStructureClaims.release(server, worldPosition, owner);
            controller = null;
            role = null;
            gregtech.engine.multiblock.tracking.ClientFormedSync.send(this);
            updateCrucibleVisual(false);
            restoreStructureDesign();
        }
    }

    @Override
    public boolean canLogistics(Direction side) {
        // GT6 multiblock parts delegate logistics to their owner; only a Logistics Core opts in.
        return (role == MultiblockLayout.Role.LOGISTICS || role == MultiblockLayout.Role.ENERGY_INPUT)
                && owner() instanceof gregtech.content.logistics.LogisticsHost host
                && host.canLogistics(side);
    }
    /** GT6 crucible's middle wall serves faucets and molds; upper wall serves hand access. */
    public gregtech.engine.multiblock.CrucibleStructureOwner crucibleController() {
        var host = owner();
        return host instanceof gregtech.engine.multiblock.CrucibleStructureOwner crucible ? crucible : null;
    }

    public boolean isCrucibleUpperPort() {
        return role == MultiblockLayout.Role.ITEM_FLUID_IO && crucibleController() != null;
    }
    /** Bound crucible wall: the controller whose hollow this wall face can open into. */
    public BlockPos crucibleControllerPos() {
        return crucibleController() != null ? controllerPos() : null;
    }

    @Override
    public boolean fillMoldAtSide(gregtech.engine.machine.ITileEntityMold mold, int crucibleSide, int moldSide) {
        if (!permitsWorldTransfer(true)) return false;
        var crucible = crucibleController();
        return role == MultiblockLayout.Role.CRUCIBLE
                && crucible != null
                && crucible.isStructureOk()
                && context.revalidate()
                && crucible.fillMoldAtSide(mold, crucibleSide, moldSide);
    }

    @Override
    public long getCrucibleTemperature() {
        var crucible = crucibleController();
        return role == MultiblockLayout.Role.CRUCIBLE && crucible != null && crucible.isStructureOk()
                ? crucible.getCrucibleTemperature()
                : 0;
    }

    @Override
    public long getCrucibleContentAmount() {
        var crucible = crucibleController();
        return role == MultiblockLayout.Role.CRUCIBLE && crucible != null && crucible.isStructureOk()
                ? crucible.getCrucibleContentAmount()
                : 0;
    }

    @Override
    public gregtech.content.logistics.LogisticsCovers logisticsCovers() {
        return covers;
    }

    @Override
    protected void writeMachine(net.minecraft.nbt.CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        covers.save(tag, lookup);
        saveDesign(tag);
    }

    @Override
    protected void readMachine(net.minecraft.nbt.CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        covers.load(tag, lookup);
        loadDesign(tag);
    }

    private void saveDesign(net.minecraft.nbt.CompoundTag tag) {
        if (design != 0) tag.putByte("gt.design", (byte) design);
        if (designHeld) {
            tag.putBoolean("gt.design_held", true);
            tag.putByte("gt.design_saved", (byte) designSaved);
        }
    }

    private void loadDesign(net.minecraft.nbt.CompoundTag tag) {
        // Client preview only; server ownership is always rebuilt from structure claims.
        if ((level == null || level.isClientSide) && tag.contains("gt.port_sync")) {
            controller = tag.contains("gt.port_controller") ? BlockPos.of(tag.getLong("gt.port_controller")) : null;
            role = null;
            for (var candidate : MultiblockLayout.Role.values())
                if (candidate.name().equals(tag.getString("gt.port_role"))) role = candidate;
        }
        design = tag.contains("gt.design") ? tag.getByte("gt.design") & 255 : 0;
        designHeld = tag.getBoolean("gt.design_held");
        designSaved = designHeld && tag.contains("gt.design_saved") ? tag.getByte("gt.design_saved") & 255 : 0;
        if (level != null && level.isClientSide) {
            requestModelDataUpdate();
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
        }
    }

    private final GTItemHandler[] itemViews = new GTItemHandler[7];
    private final GTFluidHandler[] fluidViews = new GTFluidHandler[7];

    private gregtech.api.multiblock.StructurePorts portRules(MultiblockPortOwner host) {
        if (host instanceof net.minecraft.world.level.block.entity.BlockEntity entity) {
            var tracker = gregtech.engine.multiblock.tracking.StructureTracking.tracker(entity);
            if (tracker != null) return tracker.ports(worldPosition);
        }
        return gregtech.api.multiblock.StructurePorts.DEFAULT;
    }

    private gregtech.api.machine.MachineFace portFace(MultiblockPortOwner host, Direction side) {
        if (side == null) return null;
        Direction front = host instanceof net.minecraft.world.level.block.entity.BlockEntity entity
                ? gregtech.engine.multiblock.tracking.LayoutStructures.facing(entity)
                : Direction.NORTH;
        if (side == Direction.DOWN) return gregtech.api.machine.MachineFace.BOTTOM;
        if (side == Direction.UP) return gregtech.api.machine.MachineFace.TOP;
        if (!front.getAxis().isHorizontal()) front = Direction.NORTH;
        if (side == front) return gregtech.api.machine.MachineFace.FRONT;
        if (side == front.getOpposite()) return gregtech.api.machine.MachineFace.BACK;
        return side == front.getClockWise()
                ? gregtech.api.machine.MachineFace.LEFT
                : gregtech.api.machine.MachineFace.RIGHT;
    }

    private StructurePortHandlers.View portView(Direction side) {
        if (!canRead()) return null;
        var host = owner();
        return host == null || !host.isStructureOk() || role == null
                ? null
                : new StructurePortHandlers.View(host, role, portRules(host), portFace(host, side));
    }

    private boolean portAllows(MultiblockPortOwner host, PortChannel channel, Direction side) {
        return portRules(host).rule(channel).allowsFace(portFace(host, side));
    }

    private static int sideIndex(Direction side) {
        return side == null ? 6 : side.ordinal();
    }

    private GTItemHandler itemView(Direction side) {
        int index = sideIndex(side);
        if (itemViews[index] == null) itemViews[index] = StructurePortHandlers.items(() -> portView(side));
        return itemViews[index];
    }

    private GTFluidHandler fluidView(Direction side) {
        int index = sideIndex(side);
        if (fluidViews[index] == null) fluidViews[index] = StructurePortHandlers.fluids(() -> portView(side));
        return fluidViews[index];
    }

    @Override
    public Collection<EnergyType> getEnergyTypes(Direction side) {
        var o = owner();
        return o == null
                ? List.of()
                : o.portEnergyTypes(role).stream()
                        .filter(t -> emits(o, t, side) || accepts(o, t, side))
                        .toList();
    }

    private boolean accepts(MultiblockPortOwner host, EnergyType type, Direction side) {
        return host.acceptsPortEnergy(role, type) && portAllows(host, PortChannel.ENERGY_INPUT, side);
    }

    private boolean emits(MultiblockPortOwner host, EnergyType type, Direction side) {
        return host.emitsPortEnergy(role, type) && portAllows(host, PortChannel.ENERGY_OUTPUT, side);
    }

    @Override
    public boolean isEnergyType(EnergyType t, Direction side, boolean emitting) {
        var o = owner();
        return o != null && (emitting ? emits(o, t, side) : accepts(o, t, side));
    }

    @Override
    public boolean isEnergyAcceptingFrom(EnergyType t, Direction side, boolean theoretical) {
        var o = owner();
        if (o == null || !accepts(o, t, side) || !o.isStructureOk()) return false;
        return !(o instanceof LargeRecipeMachineBlockEntity machine)
                || machine.isEnergyAcceptingFrom(t, null, theoretical);
    }

    @Override
    public boolean isEnergyEmittingTo(EnergyType t, Direction side, boolean theoretical) {
        var o = owner();
        return o != null && emits(o, t, side) && o.isStructureOk();
    }

    @Override
    public long getEnergySizeInputRecommended(EnergyType t, Direction side) {
        var o = owner();
        return o != null && accepts(o, t, side) ? o.portEnergyInputRecommended(role, t) : 0;
    }

    @Override
    public long getEnergySizeInputMin(EnergyType t, Direction side) {
        var o = owner();
        return o == null ? 0 : o.portEnergyInputMin(role, t);
    }

    @Override
    public long getEnergySizeInputMax(EnergyType t, Direction side) {
        var o = owner();
        return o == null ? 0 : o.portEnergyInputMax(role, t);
    }

    @Override
    public long getEnergySizeOutputRecommended(EnergyType t, Direction side) {
        var o = owner();
        return o == null ? 0 : o.portEnergyOutputSize(role, t);
    }

    @Override
    public long getEnergyOffered(EnergyType t, Direction side, long size) {
        return 0;
    }

    @Override
    public long getEnergyDemanded(EnergyType t, Direction side, long size) {
        var o = owner();
        return o != null && accepts(o, t, side) && o.isStructureOk() ? o.portEnergyDemanded(role, t, size) : 0;
    }

    @Override
    public long getEnergyStored(EnergyType t, Direction side) {
        var o = owner();
        return o == null ? 0 : o.portEnergyStored(role, t);
    }

    @Override
    public long getEnergyCapacity(EnergyType t, Direction side) {
        var o = owner();
        return o == null ? 0 : o.portEnergyCapacity(role, t);
    }

    @Override
    public synchronized long doEnergyInjection(
            EnergyType type, Direction side, long size, long amount, boolean execute) {
        if (!permitsTransfer(execute)) return 0;
        var o = owner();
        if (!(o instanceof LargeRecipeMachineBlockEntity machine))
            return EnergyBlockDefaults.doEnergyInjection(this, type, side, size, amount, execute);
        // The controller's structure entry already gates the primary bank, including undersized packets.
        return EnergyBlockDefaults.validPacket(type, size, amount)
                        && portAllows(machine, PortChannel.ENERGY_INPUT, side)
                ? machine.injectPortEnergy(role, type, portFace(machine, side), size, amount, execute)
                : 0;
    }

    @Override
    public long doInject(EnergyType t, Direction side, long size, long amount, boolean execute) {
        var o = owner();
        return o != null && o.isStructureOk() && portAllows(o, PortChannel.ENERGY_INPUT, side)
                ? o.injectPortEnergy(role, t, portFace(o, side), size, amount, execute)
                : 0;
    }

    @Override
    protected ModelValues buildModelData() {
        return ModelValues.builder().with(DESIGN, design).build();
    }

    @Override
    protected void writeUpdateTag(net.minecraft.nbt.CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.writeUpdateTag(tag, lookup);
        writeClientBinding(tag);
    }

    private void writeClientBinding(net.minecraft.nbt.CompoundTag tag) {
        tag.putBoolean("gt.port_sync", true);
        if (controller != null && role != null) {
            tag.putLong("gt.port_controller", controller.asLong());
            tag.putString("gt.port_role", role.name());
        }
    }
}

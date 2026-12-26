package gregtech.content.blockentity.machine;

import gregtech.api.energy.EnergyType;
import gregtech.content.multiblock.LargeMachineLayouts;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.multiblock.MultiblockLayout;
import gregtech.engine.multiblock.MultiblockPortOwner;
import gregtech.engine.multiblock.PartBindings;
import java.util.LinkedHashMap;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** Multiblock fuel generator. The structure is an existing large-machine layout of GregTech parts. */
public class FuelTurbineBlockEntity extends FuelGeneratorBlockEntity
        implements MultiblockPortOwner, gregtech.engine.multiblock.tracking.TrackedMultiblock {
    private final PartBindings<BlockPos, MultiblockLayout.Role> bindings = new PartBindings<>();
    private final gregtech.engine.multiblock.tracking.StructureDefinition.Declarative definition =
            gregtech.engine.multiblock.tracking.LayoutStructures.definition(
                    this,
                    () -> gregtech.content.registry.MultiblockRegistration.layout(this),
                    () -> declaration().casing().machineType());

    FuelTurbineBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        formed = false;
    }

    @Override
    protected boolean refreshStructure() {
        return isFormed();
    }

    @Override
    public boolean isFormed() {
        // The legacy field is a saved mirror, not proof that a reloaded layout is still valid.
        if (level == null) return super.isFormed();
        if (level.isClientSide) return gregtech.engine.multiblock.tracking.ClientFormedSync.get(this);
        var tracker = gregtech.engine.multiblock.tracking.StructureTracking.tracker(this);
        return tracker != null && tracker.formed();
    }

    @Override
    protected boolean acceptsFluid(@Nullable Direction side) {
        return side == null || side == front();
    }

    public java.util.List<LargeMachineLayouts.Cell> trackedCells() {
        return LargeMachineLayouts.cells(declaration().casing().machineType());
    }

    public gregtech.engine.multiblock.tracking.StructureDefinition.Declarative createStructureDefinition() {
        return definition;
    }

    @Override
    public boolean applyStructure(gregtech.engine.multiblock.tracking.PatternMatch match) {
        var layout = trackedCells();
        if (level == null || isRemoved() || layout == null) {
            releaseStructureClaims();
            return false;
        }
        var parts = new LinkedHashMap<BlockPos, MultiblockLayout.Role>();
        for (var fixed : match.fixedCells()) {
            var cell = fixed.cell();
            if (cell.role() != MultiblockLayout.Role.AIR && !cell.plainBlock()) parts.put(fixed.pos(), cell.role());
        }
        for (var repeated : match.repeatPlaced()) {
            var cell = repeated.cell();
            if (cell.role() != MultiblockLayout.Role.AIR && !cell.plainBlock()) parts.put(repeated.pos(), cell.role());
        }
        var claimed = gregtech.engine.multiblock.tracking.StructureClaims.update(
                this,
                bindings,
                parts,
                pos -> ((gregtech.content.blockentity.machine.MultiblockPortBlockEntity) level.getBlockEntity(pos))
                        .canBind(worldPosition),
                (pos, role) -> ((gregtech.content.blockentity.machine.MultiblockPortBlockEntity)
                                level.getBlockEntity(pos))
                        .bind(worldPosition, role),
                this::release);
        return claimed != gregtech.engine.multiblock.tracking.StructureClaims.Result.FAILED;
    }
    /** Placed housing parts stay bound while the machine is incomplete so a wand click keeps building. */
    @Override
    public void applyIncompleteStructure(gregtech.engine.multiblock.tracking.PatternMatch match) {
        if (level == null || isRemoved()) return;
        gregtech.engine.multiblock.tracking.StructureClaims.bindMatched(this, bindings, match, false, this::release);
    }

    @Override
    public void releaseStructureClaims() {
        bindings.clear(this::release);
        gregtech.engine.multiblock.tracking.StructureClaims.cleared(this);
    }

    @Override
    public boolean isStructureOk() {
        return gregtech.engine.multiblock.tracking.StructureTracking.query(this);
    }

    @Override
    public void structureFormedChanged(boolean now) {
        formed = now;
    }

    private void release(BlockPos pos) {
        if (level != null
                && level.hasChunkAt(pos)
                && level.getBlockEntity(pos)
                        instanceof gregtech.content.blockentity.machine.MultiblockPortBlockEntity part)
            part.release(worldPosition);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide) gregtech.engine.multiblock.tracking.StructureTracking.attach(this);
    }

    @Override
    public void onChunkUnloaded() {
        gregtech.engine.multiblock.tracking.StructureTracking.onChunkUnloaded(this);
        super.onChunkUnloaded();
    }

    @Override
    public void setRemoved() {
        if (!gregtech.engine.multiblock.tracking.StructureTracking.unloading(this)) bindings.clear(this::release);
        gregtech.engine.multiblock.tracking.StructureTracking.onRemoved(this);
        super.setRemoved();
    }

    @Override
    protected void writeUpdateTag(
            net.minecraft.nbt.CompoundTag tag, @Nullable net.minecraft.core.HolderLookup.Provider lookup) {
        super.writeUpdateTag(tag, lookup);
        gregtech.engine.multiblock.tracking.ClientFormedSync.write(this, tag);
    }

    @Override
    protected void readUpdateTag(
            net.minecraft.nbt.CompoundTag tag, @Nullable net.minecraft.core.HolderLookup.Provider lookup) {
        // A formed-bit update is not a full save. The default bridge reader would also reset stored energy.
        gregtech.engine.multiblock.tracking.ClientFormedSync.read(this, tag);
    }

    @Override
    protected void handleDataPacket(
            net.minecraft.network.Connection net,
            net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket packet,
            @Nullable net.minecraft.core.HolderLookup.Provider lookup) {
        if (packet.getTag() != null) readUpdateTag(packet.getTag(), lookup);
    }

    @Override
    public net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket getUpdatePacket() {
        return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public GTFluidHandler portFluids(MultiblockLayout.Role role) {
        boolean input = input(role);
        boolean output = output(role);
        if (!input && !output) return null;
        return portFuelTanks(input, output);
    }

    private static boolean input(MultiblockLayout.Role role) {
        return role != null && role.allows(gregtech.api.multiblock.PortChannel.FLUID_INPUT);
    }

    private static boolean output(MultiblockLayout.Role role) {
        return role != null && role.allows(gregtech.api.multiblock.PortChannel.FLUID_OUTPUT);
    }

    @Override
    public GTFluidHandler portFluidTank(MultiblockLayout.Role role, int tank) {
        return portFuelTank(tank, input(role), output(role));
    }

    @Override
    public java.util.Collection<EnergyType> portEnergyTypes(MultiblockLayout.Role role) {
        return role != null && role.allows(gregtech.api.multiblock.PortChannel.ENERGY_OUTPUT) && energyType() != null
                ? List.of(energyType())
                : List.of();
    }

    @Override
    public boolean emitsPortEnergy(MultiblockLayout.Role role, EnergyType type) {
        return portEnergyTypes(role).contains(type);
    }

    @Override
    public long portEnergyOutputSize(MultiblockLayout.Role role, EnergyType type) {
        return emitsPortEnergy(role, type) ? declaration().output().perTick() : 0;
    }

    @Override
    protected long emitGeneratedEnergy(long packet, long packets) {
        var tracker = gregtech.engine.multiblock.tracking.StructureTracking.tracker(this);
        // Legacy layouts without output parts retain their declared controller/offset output.
        if (tracker != null && !tracker.energyOutputs().isEmpty())
            return gregtech.engine.multiblock.StructurePortHandlers.emitEnergy(this, energyType(), packet, packets);
        var output = declaration().output();
        Direction outward = output.front() && output.behind() == 0 ? front() : front().getOpposite();
        var target = worldPosition.relative(outward, Math.max(1, output.behind()));
        return gregtech.engine.multiblock.StructureOutputs.energy(
                this,
                gregtech.engine.multiblock.StructureOutputs.at(
                        this, gregtech.api.multiblock.PortChannel.ENERGY_OUTPUT, target, outward.getOpposite(), false),
                energyType(),
                packet,
                packets);
    }
}

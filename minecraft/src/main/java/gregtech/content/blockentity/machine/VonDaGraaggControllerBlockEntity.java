package gregtech.content.blockentity.machine;

import gregtech.api.energy.EnergyType;
import gregtech.api.machine.BlockFace;
import gregtech.content.blockentity.GTEnergyBlockEntity;
import gregtech.content.data.GregTechTags;
import gregtech.content.multiblock.VonDaGraaggRules;
import gregtech.content.multiblock.VonDaGraaggSpawnInhibitor;
import gregtech.content.registry.GTBlockEntities;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.multiblock.MultiblockLayout;
import gregtech.engine.multiblock.MultiblockPortOwner;
import gregtech.engine.multiblock.PartBindings;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** GT6 17996: 41 galvanized base walls, 5 copper coils and the dense-steel top. */
public final class VonDaGraaggControllerBlockEntity extends GTEnergyBlockEntity
        implements MultiblockPortOwner,
                gregtech.api.sensor.ProgressSensorSource,
                gregtech.api.sensor.CompressionSensorSource,
                gregtech.engine.multiblock.tracking.TrackedMultiblock {
    public static final long CAPACITY = VonDaGraaggRules.CAPACITY;
    private final PartBindings<BlockPos, MultiblockLayout.Role> bindings = new PartBindings<>();
    private final gregtech.engine.multiblock.tracking.StructureDefinition.Declarative definition =
            gregtech.engine.multiblock.tracking.FixedStructures.declarative(this, this::structureCells, List.of());
    private long energy;
    private int range;

    public VonDaGraaggControllerBlockEntity(BlockPos pos, BlockState state) {
        super(GTBlockEntities.VON_DA_GRAAGG.get(), pos, state);
    }

    public long storedEnergy() {
        return energy;
    }

    public int currentRange() {
        return range;
    }

    @Override
    public long progressValue(BlockFace side) {
        return range;
    }

    @Override
    public long progressMaximum(BlockFace side) {
        return gregtech.content.multiblock.VonDaGraaggRules.SENSOR_MAXIMUM;
    }

    @Override
    public long gibblValue(BlockFace side) {
        return 1000L * range;
    }

    @Override
    public long gibblMaximum(BlockFace side) {
        return 1000L * progressMaximum(side);
    }

    public gregtech.engine.multiblock.tracking.StructureDefinition.Declarative createStructureDefinition() {
        return definition;
    }

    private List<gregtech.engine.multiblock.tracking.CompiledPattern.FixedCell> structureCells(Direction front) {
        var defs = VonDaGraaggRules.layout();
        var cells = new java.util.ArrayList<gregtech.engine.multiblock.tracking.CompiledPattern.FixedCell>(defs.size());
        for (var cell : defs) {
            var role = cell.energyInput() ? MultiblockLayout.Role.ENERGY_INPUT : MultiblockLayout.Role.CASING;
            var spec = new gregtech.content.multiblock.LargeMachineLayouts.Cell(
                    cell.x(), cell.y(), cell.z(), cell.partId(), role);
            cells.add(new gregtech.engine.multiblock.tracking.CompiledPattern.FixedCell(
                    cell.x(), cell.y(), cell.z(), spec));
        }
        return cells;
    }

    @Override
    public boolean applyStructure(gregtech.engine.multiblock.tracking.PatternMatch match) {
        if (level == null || isRemoved()) return false;
        var parts = new LinkedHashMap<BlockPos, MultiblockLayout.Role>();
        for (var fixed : match.fixedCells()) {
            var cell = fixed.cell();
            if (cell.role() != MultiblockLayout.Role.AIR) parts.put(fixed.pos(), cell.role());
        }
        return gregtech.engine.multiblock.tracking.StructureClaims.update(
                        this,
                        bindings,
                        parts,
                        position -> level.getBlockEntity(position) instanceof MultiblockPortBlockEntity port
                                && port.canBind(worldPosition),
                        (position, role) ->
                                ((MultiblockPortBlockEntity) level.getBlockEntity(position)).bind(worldPosition, role),
                        this::release)
                != gregtech.engine.multiblock.tracking.StructureClaims.Result.FAILED;
    }
    /** Placed tower walls stay bound while the machine is incomplete so a wand click keeps building. */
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

    private boolean structureFormed;

    @Override
    public void structureFormedChanged(boolean formed) {
        structureFormed = formed;
    }

    private boolean structureOk() {
        return structureFormed;
    }

    private void release(BlockPos pos) {
        if (level != null
                && level.hasChunkAt(pos)
                && level.getBlockEntity(pos) instanceof MultiblockPortBlockEntity port) port.release(worldPosition);
    }

    public static void serverTick(
            Level level, BlockPos pos, BlockState state, VonDaGraaggControllerBlockEntity machine) {
        if (!(level instanceof ServerLevel server)) return;
        boolean formed = machine.structureOk();
        int nextRange = VonDaGraaggRules.range(machine.energy, formed);
        long nextEnergy = VonDaGraaggRules.afterDrain(machine.energy);
        boolean changed = nextRange != machine.range || nextEnergy != machine.energy;
        machine.range = nextRange;
        machine.energy = nextEnergy;
        if (machine.range > 0) VonDaGraaggSpawnInhibitor.register(server, pos);
        else VonDaGraaggSpawnInhibitor.unregister(server, pos);
        if (changed) machine.syncToClient();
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
        if (level instanceof ServerLevel server) VonDaGraaggSpawnInhibitor.unregister(server, worldPosition);
        super.setRemoved();
    }

    /** Current port: EU enters the controller bottom or the base walls. */
    @Override
    public boolean isEnergyType(EnergyType type, @Nullable Direction side, boolean emitting) {
        return !emitting && type == GregTechTags.Energy.ELECTRICITY && (side == null || side == Direction.DOWN);
    }

    @Override
    public Collection<EnergyType> getEnergyTypes(@Nullable Direction side) {
        return side == null || side == Direction.DOWN ? List.of(GregTechTags.Energy.ELECTRICITY) : List.of();
    }

    @Override
    public boolean hasEnergySurface(@Nullable Direction side) {
        return side == null || side == Direction.DOWN;
    }

    @Override
    public long getEnergySizeInputRecommended(EnergyType type, @Nullable Direction side) {
        return 2048;
    }

    @Override
    public long getEnergySizeInputMin(EnergyType type, @Nullable Direction side) {
        return 256;
    }

    @Override
    public long getEnergySizeInputMax(EnergyType type, @Nullable Direction side) {
        return 4096;
    }

    @Override
    public long getEnergySizeOutputRecommended(EnergyType type, @Nullable Direction side) {
        return 0;
    }

    @Override
    public long getEnergyOffered(EnergyType type, @Nullable Direction side, long size) {
        return 0;
    }

    @Override
    public long getEnergyDemanded(EnergyType type, @Nullable Direction side, long size) {
        return type == GregTechTags.Energy.ELECTRICITY && size > 0 && size <= 4096
                ? Math.max(0, CAPACITY - energy) / size
                : 0;
    }

    @Override
    public long doInject(EnergyType type, @Nullable Direction side, long size, long amount, boolean execute) {
        if (!isEnergyType(type, side, false) || size == Long.MIN_VALUE || amount <= 0) return 0;
        long packet = Math.abs(size);
        if (packet < 256 || packet > 4096) return 0;
        // GT6's doInject accumulates every same-tick packet and drains only 4096 EU per tick.
        // The reported capacitor size is 4096, but direct wall injection may temporarily exceed it.
        long accepted = Math.min(amount, (Long.MAX_VALUE - energy) / packet);
        if (execute && accepted > 0) {
            energy += packet * accepted;
            setChanged();
        }
        return accepted;
    }

    @Override
    public long getEnergyStored(EnergyType type, @Nullable Direction side) {
        return type == GregTechTags.Energy.ELECTRICITY ? energy : 0;
    }

    @Override
    public long getEnergyCapacity(EnergyType type, @Nullable Direction side) {
        return type == GregTechTags.Energy.ELECTRICITY ? CAPACITY : 0;
    }

    @Override
    public GTFluidHandler portFluids(MultiblockLayout.Role role) {
        return null;
    }

    @Override
    public Collection<EnergyType> portEnergyTypes(MultiblockLayout.Role role) {
        return role == MultiblockLayout.Role.ENERGY_INPUT ? List.of(GregTechTags.Energy.ELECTRICITY) : List.of();
    }

    @Override
    public long portEnergyInputRecommended(MultiblockLayout.Role role, EnergyType type) {
        return 2048;
    }

    @Override
    public long portEnergyInputMin(MultiblockLayout.Role role, EnergyType type) {
        return 256;
    }

    @Override
    public long portEnergyInputMax(MultiblockLayout.Role role, EnergyType type) {
        return 4096;
    }

    @Override
    public long portEnergyStored(MultiblockLayout.Role role, EnergyType type) {
        return getEnergyStored(type, null);
    }

    @Override
    public long portEnergyCapacity(MultiblockLayout.Role role, EnergyType type) {
        return getEnergyCapacity(type, null);
    }

    @Override
    public long injectPortEnergy(MultiblockLayout.Role role, EnergyType type, long size, long amount, boolean execute) {
        return role == MultiblockLayout.Role.ENERGY_INPUT && isStructureOk()
                ? doInject(type, null, size, amount, execute)
                : 0;
    }

    @Override
    protected void saveData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.saveData(tag, lookup);
        tag.putLong("gt.energy", energy);
        tag.putInt("gt.range", range);
    }

    @Override
    protected void loadData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.loadData(tag, lookup);
        energy = Math.max(0, tag.getLong("gt.energy"));
        range = Math.max(0, Math.min(255, tag.getInt("gt.range")));
    }
}

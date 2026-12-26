package gregtech.content.blockentity.machine;

import gregtech.api.energy.EnergyType;
import gregtech.api.machine.BlockFace;
import gregtech.api.platform.machine.DetachReason;
import gregtech.api.platform.machine.LinkedPart;
import gregtech.api.platform.machine.PartKey;
import gregtech.content.blockentity.WithMachineEnergy;
import gregtech.content.cover.CoverDrops;
import gregtech.content.data.GregTechTags;
import gregtech.content.multiblock.VonDaGraaggRules;
import gregtech.content.multiblock.VonDaGraaggSpawnInhibitor;
import gregtech.content.registry.GTBlockEntities;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.multiblock.MultiblockLayout;
import gregtech.engine.multiblock.MultiblockPortOwner;
import gregtech.engine.multiblock.tracking.PatternMatch;
import gregtech.engine.multiblock.tracking.StructureDefinition.ClaimPolicy;
import gregtech.engine.multiblock.tracking.StructureLink;
import gregtech.engine.multiblock.tracking.TrackedMultiblock;
import java.util.Collection;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/** GT6 17996: 41 galvanized base walls, 5 copper coils and the dense-steel top. */
public final class VonDaGraaggControllerBlockEntity extends MachineBlockEntity
        implements WithMachineEnergy,
                CoverDrops.Machine,
                MultiblockPortOwner,
                gregtech.api.sensor.ProgressSensorSource,
                gregtech.api.sensor.CompressionSensorSource,
                TrackedMultiblock {
    public static final long CAPACITY = VonDaGraaggRules.CAPACITY;
    private static final PartKey<SpawnField> FIELD = new PartKey<>("gt6ce:spawn_field", SpawnField.class);
    private final StructureLink structure = installStructure(this);
    private final SpawnField field = parts.add(FIELD, context -> new SpawnField());
    private final gregtech.engine.multiblock.tracking.StructureDefinition.Declarative definition =
            gregtech.engine.multiblock.tracking.FixedStructures.declarative(this, this::structureCells, List.of());
    private long energy;
    private int range;

    public VonDaGraaggControllerBlockEntity(BlockPos pos, BlockState state) {
        super(GTBlockEntities.VON_DA_GRAAGG.get(), pos, state, StateFormat.FLAT);
    }

    /** The saved display range must never register a field before a server tick validates the shell. */
    private final class SpawnField implements LinkedPart {
        private ServerLevel server;
        private boolean active;

        @Override
        public void attach() {
            if (level instanceof ServerLevel world) server = world;
        }

        void update(boolean enabled) {
            if (server == null || enabled == active) return;
            if (enabled) VonDaGraaggSpawnInhibitor.register(server, worldPosition);
            else VonDaGraaggSpawnInhibitor.unregister(server, worldPosition);
            active = enabled;
        }

        @Override
        public void detach(DetachReason reason) {
            update(false);
            server = null;
        }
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
    public boolean applyStructure(PatternMatch match) {
        return structure.bind(match, ClaimPolicy.ATOMIC);
    }

    @Override
    public void applyIncompleteStructure(PatternMatch match) {
        structure.bindForTools(match);
    }

    @Override
    public void releaseStructureClaims() {
        structure.releaseClaims();
    }

    @Override
    public boolean isStructureOk() {
        return structure.formed();
    }

    @Override
    protected void tickServer(ServerLevel level) {
        boolean formed = isStructureOk();
        int nextRange = VonDaGraaggRules.range(energy, formed);
        long nextEnergy = VonDaGraaggRules.afterDrain(energy);
        boolean changed = nextRange != range || nextEnergy != energy;
        range = nextRange;
        energy = nextEnergy;
        field.update(range > 0);
        if (changed) syncMachineToClient();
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
    protected void writeMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.writeMachine(tag, lookup);
        tag.putLong("gt.energy", energy);
        tag.putInt("gt.range", range);
    }

    @Override
    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.readMachine(tag, lookup);
        energy = Math.max(0, tag.getLong("gt.energy"));
        range = Math.max(0, Math.min(255, tag.getInt("gt.range")));
    }
}

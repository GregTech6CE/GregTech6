package gregtech.content.blockentity.machine;

import gregtech.api.energy.EnergyInput;
import gregtech.api.energy.EnergyType;
import gregtech.api.machine.MachineFace;
import gregtech.content.block.machine.AddonEnergyPartBlock;
import gregtech.engine.addon.PartEnergyRules;
import gregtech.engine.energy.EnergyBlockDefaults;
import gregtech.engine.machine.BasicMachineEnergy;
import gregtech.engine.machine.EnergyBuffer;
import gregtech.engine.machine.MachineDirections;
import gregtech.engine.multiblock.tracking.StructureLink;
import java.util.Collection;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/** A condition part pays its own per-tick energy cost, independently of the controller's buffer. */
public class AddonEnergyPartBlockEntity extends MultiblockPortBlockEntity implements StructureLink.Condition {
    private final EnergyBuffer energy;
    private boolean satisfied;
    private boolean satisfiedStateSynced;

    public AddonEnergyPartBlockEntity(BlockPos pos, BlockState state) {
        super(gregtech.content.registry.GTBlockEntities.ADDON_ENERGY_PART.get(), pos, state);
        energy = new EnergyBuffer(context, input().capacity());
    }

    @Override
    protected void tickServer(ServerLevel level) {
        BlockState state = getBlockState();
        var drained = PartEnergyRules.drain(energy.stored(), block().conditionPerTick());
        boolean changed = drained.stored() != energy.stored() || drained.satisfied() != satisfied;
        energy.restore(drained.stored());
        satisfied = drained.satisfied();
        if (!changed && satisfiedStateSynced) return;
        satisfiedStateSynced = true;
        if (state.getValue(AddonEnergyPartBlock.SATISFIED) != satisfied) {
            level.setBlock(worldPosition, state.setValue(AddonEnergyPartBlock.SATISFIED, satisfied), 3);
            if (!context.revalidate()) return;
        }
        if (changed) setChanged();
    }

    @Override
    public boolean satisfied() {
        return !isRemoved() && satisfied;
    }

    private AddonEnergyPartBlock block() {
        return (AddonEnergyPartBlock) getBlockState().getBlock();
    }

    private EnergyInput input() {
        return block().input();
    }

    private boolean inputSide(@Nullable Direction side) {
        if (side == null) return true;
        Direction facing = getBlockState().getValue(AddonEnergyPartBlock.FACING);
        return input().faces().contains(MachineFace.all().get(MachineDirections.relative(facing, side)));
    }

    private boolean acceptsInput(EnergyType type, Direction side) {
        return type == input().type() && inputSide(side);
    }

    @Override
    public Collection<EnergyType> getEnergyTypes(Direction side) {
        return inputSide(side) ? List.of(input().type()) : List.of();
    }

    @Override
    public boolean isEnergyType(EnergyType type, Direction side, boolean emitting) {
        return !emitting && acceptsInput(type, side);
    }

    @Override
    public boolean isEnergyAcceptingFrom(EnergyType type, Direction side, boolean theoretical) {
        return acceptsInput(type, side);
    }

    @Override
    public boolean isEnergyEmittingTo(EnergyType type, Direction side, boolean theoretical) {
        return false;
    }

    @Override
    public long getEnergySizeInputRecommended(EnergyType type, Direction side) {
        return acceptsInput(type, side) ? input().perTick() : 0;
    }

    @Override
    public long getEnergySizeInputMin(EnergyType type, Direction side) {
        return acceptsInput(type, side) ? input().rangeMin() : 0;
    }

    @Override
    public long getEnergySizeInputMax(EnergyType type, Direction side) {
        return acceptsInput(type, side) ? input().rangeMax() : 0;
    }

    @Override
    public long getEnergyDemanded(EnergyType type, Direction side, long size) {
        if (!acceptsInput(type, side) || size == 0 || size == Long.MIN_VALUE) return 0;
        long sizeAbs = Math.abs(size);
        if (sizeAbs < input().rangeMin() || sizeAbs > input().rangeMax()) return 0;
        return BasicMachineEnergy.demanded(energy.stored(), energy.capacity(), size);
    }

    @Override
    public long getEnergyStored(EnergyType type, Direction side) {
        return acceptsInput(type, side) ? energy.stored() : 0;
    }

    @Override
    public long getEnergyCapacity(EnergyType type, Direction side) {
        return acceptsInput(type, side) ? energy.capacity() : 0;
    }

    @Override
    public long getEnergySizeOutputRecommended(EnergyType type, Direction side) {
        return 0;
    }

    @Override
    public synchronized long doEnergyInjection(
            EnergyType type, Direction side, long size, long amount, boolean execute) {
        // A condition part is itself the endpoint, even when bound to a recipe controller.
        return permitsTransfer(execute)
                ? EnergyBlockDefaults.doEnergyInjection(this, type, side, size, amount, execute)
                : 0;
    }

    @Override
    public long doInject(EnergyType type, Direction side, long size, long amount, boolean execute) {
        if (!acceptsInput(type, side)) return 0;
        var decision = PartEnergyRules.admit(
                energy.stored(), energy.capacity(), size, amount, input().rangeMin(), input().rangeMax());
        if (decision.overload()) {
            if (execute) gregtech.engine.energy.MachineOverload.apply(this, Math.abs(size), type);
            return decision.packets();
        }
        if (!execute || decision.packets() <= 0) return decision.packets();
        energy.creditPackets(energy.capacity(), size, decision.packets());
        setChanged();
        return decision.packets();
    }

    @Override
    protected void writeMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.writeMachine(tag, lookup);
        energy.save(tag, "gt.part_input");
        tag.putBoolean("gt.part_satisfied", satisfied);
    }

    @Override
    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.readMachine(tag, lookup);
        energy.load(tag, "gt.part_input");
        satisfied = tag.contains("gt.part_input") && tag.getBoolean("gt.part_satisfied");
        satisfiedStateSynced = false;
    }
}

package gregtech.content.blockentity.machine;

import gregtech.api.energy.EnergyInput;
import gregtech.api.machine.MachineFace;
import gregtech.content.block.machine.AddonEnergyPartBlock;
import gregtech.content.data.GregTechTags;
import gregtech.engine.addon.PartEnergyRules;
import gregtech.engine.machine.BasicMachineEnergy;
import gregtech.engine.machine.MachineDirections;
import java.util.Collection;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** A condition part pays its own per-tick energy cost, independently of the controller's buffer. */
public class AddonEnergyPartBlockEntity extends MultiblockPortBlockEntity {
    private long inputStored;
    private boolean satisfied;
    private boolean satisfiedStateSynced;
    private GregTechTags.Tag inputTag;

    public AddonEnergyPartBlockEntity(BlockPos pos, BlockState state) {
        super(gregtech.content.registry.GTBlockEntities.ADDON_ENERGY_PART.get(), pos, state);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, AddonEnergyPartBlockEntity part) {
        var drained = PartEnergyRules.drain(part.inputStored, part.block().conditionPerTick());
        boolean changed = drained.stored() != part.inputStored || drained.satisfied() != part.satisfied;
        part.inputStored = drained.stored();
        part.satisfied = drained.satisfied();
        if (!changed && part.satisfiedStateSynced) return;
        part.satisfiedStateSynced = true;
        if (state.getValue(AddonEnergyPartBlock.SATISFIED) != part.satisfied)
            level.setBlock(pos, state.setValue(AddonEnergyPartBlock.SATISFIED, part.satisfied), 3);
        if (changed) part.setChanged();
    }

    public boolean satisfied() {
        return satisfied;
    }

    private AddonEnergyPartBlock block() {
        return (AddonEnergyPartBlock) getBlockState().getBlock();
    }

    private EnergyInput input() {
        return block().input();
    }

    private GregTechTags.Tag inputTag() {
        if (inputTag == null) {
            String name = input().type().name();
            inputTag = GregTechTags.Energy.ALL.stream()
                    .filter(candidate -> candidate.getShortName().equalsIgnoreCase(name))
                    .findFirst()
                    .orElseThrow(() -> new IllegalStateException("Unknown energy type: " + name));
        }
        return inputTag;
    }

    private boolean inputSide(@Nullable Direction side) {
        if (side == null) return true;
        Direction facing = getBlockState().getValue(AddonEnergyPartBlock.FACING);
        return input().faces().contains(MachineFace.all().get(MachineDirections.relative(facing, side)));
    }

    private boolean acceptsInput(GregTechTags.Tag type, Direction side) {
        return type != null && type.equals(inputTag()) && inputSide(side);
    }

    @Override
    public Collection<GregTechTags.Tag> getEnergyTypes(Direction side) {
        return inputSide(side) ? List.of(inputTag()) : List.of();
    }

    @Override
    public boolean isEnergyType(GregTechTags.Tag type, Direction side, boolean emitting) {
        return !emitting && acceptsInput(type, side);
    }

    @Override
    public boolean isEnergyAcceptingFrom(GregTechTags.Tag type, Direction side, boolean theoretical) {
        return acceptsInput(type, side);
    }

    @Override
    public boolean isEnergyEmittingTo(GregTechTags.Tag type, Direction side, boolean theoretical) {
        return false;
    }

    @Override
    public long getEnergySizeInputRecommended(GregTechTags.Tag type, Direction side) {
        return acceptsInput(type, side) ? input().perTick() : 0;
    }

    @Override
    public long getEnergySizeInputMin(GregTechTags.Tag type, Direction side) {
        return acceptsInput(type, side) ? input().rangeMin() : 0;
    }

    @Override
    public long getEnergySizeInputMax(GregTechTags.Tag type, Direction side) {
        return acceptsInput(type, side) ? input().rangeMax() : 0;
    }

    @Override
    public long getEnergyDemanded(GregTechTags.Tag type, Direction side, long size) {
        if (!acceptsInput(type, side) || size == 0 || size == Long.MIN_VALUE) return 0;
        long sizeAbs = Math.abs(size);
        if (sizeAbs < input().rangeMin() || sizeAbs > input().rangeMax()) return 0;
        return BasicMachineEnergy.demanded(inputStored, input().capacity(), size);
    }

    @Override
    public long getEnergyStored(GregTechTags.Tag type, Direction side) {
        return acceptsInput(type, side) ? inputStored : 0;
    }

    @Override
    public long getEnergyCapacity(GregTechTags.Tag type, Direction side) {
        return acceptsInput(type, side) ? input().capacity() : 0;
    }

    @Override
    public long getEnergySizeOutputRecommended(GregTechTags.Tag type, Direction side) {
        return 0;
    }

    @Override
    public long doInject(GregTechTags.Tag type, Direction side, long size, long amount, boolean execute) {
        if (!acceptsInput(type, side)) return 0;
        var decision = PartEnergyRules.admit(
                inputStored, input().capacity(), size, amount, input().rangeMin(), input().rangeMax());
        if (decision.overload()) {
            if (execute) gregtech.engine.energy.MachineOverload.apply(this, Math.abs(size), type);
            return decision.packets();
        }
        if (!execute || decision.packets() <= 0) return decision.packets();
        inputStored = BasicMachineEnergy.add(inputStored, input().capacity(), size, decision.packets());
        setChanged();
        return decision.packets();
    }

    @Override
    protected void saveData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.saveData(tag, lookup);
        tag.putLong("gt.part_input", inputStored);
        tag.putBoolean("gt.part_satisfied", satisfied);
    }

    @Override
    protected void loadData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.loadData(tag, lookup);
        inputStored = Math.max(0, Math.min(input().capacity(), tag.getLong("gt.part_input")));
        satisfied = tag.contains("gt.part_input") && tag.getBoolean("gt.part_satisfied");
    }

    /** The block state already syncs whether the energy cost was paid. */
    @Override
    public @Nullable ClientboundBlockEntityDataPacket getUpdatePacket() {
        return null;
    }
}

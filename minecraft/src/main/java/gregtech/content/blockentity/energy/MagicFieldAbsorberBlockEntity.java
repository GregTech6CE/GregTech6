/* GregTech-6 Team / Gregorius Techneticies; LGPL-3.0-or-later.
 * MultiTileEntityMagicFieldAbsorber, adapted to the shared modern energy boundary. */
package gregtech.content.blockentity.energy;

import gregtech.api.energy.EnergyType;
import gregtech.api.platform.machine.MachineControl;
import gregtech.api.platform.machine.PartKey;
import gregtech.content.block.energy.MagicFieldAbsorberBlock;
import gregtech.content.blockentity.WithMachineEnergy;
import gregtech.content.blockentity.machine.MachineBlockEntity;
import gregtech.content.cover.CoverDrops;
import gregtech.content.data.GregTechTags;
import gregtech.content.energy.MagicFieldAbsorberRules;
import gregtech.content.registry.GTBlockEntities;
import gregtech.engine.energy.EnergyTransfer;
import gregtech.engine.machine.*;
import java.util.Collection;
import javax.annotation.Nullable;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.AbstractSkullBlock;
import net.minecraft.world.level.block.state.BlockState;

public final class MagicFieldAbsorberBlockEntity extends MachineBlockEntity
        implements WithMachineEnergy, CoverDrops.Machine, MachineControl.Provider {
    private static final PartKey<MachineControl> CONTROL = new PartKey<>("gt6ce:control", MachineControl.class);
    private final MachineControl control;
    private boolean stopped;
    private boolean check = true;
    private long timer;
    private MagicFieldAbsorberRules.Output output;

    public MagicFieldAbsorberBlockEntity(BlockPos pos, BlockState state) {
        super(GTBlockEntities.MAGIC_FIELD_ABSORBER.get(), pos, state, StateFormat.FLAT);
        control = parts.add(
                CONTROL,
                c -> MachineControls.switchable(c, this::enabled, this::setEnabled, this::active, this::active));
    }

    public Direction outputSide() {
        return getBlockState().getValue(MagicFieldAbsorberBlock.FACING);
    }

    public boolean enabled() {
        return !stopped;
    }

    public boolean active() {
        return enabled() && output != null;
    }

    public MagicFieldAbsorberRules.Output output() {
        return output;
    }

    public void recheck() {
        check = true;
    }

    public void setEnabled(boolean enabled) {
        stopped = !enabled;
        check = true;
        setChanged();
    }

    @Override
    public MachineControl machineControl(Direction side) {
        connect();
        return control;
    }

    @Override
    protected void tickServer(ServerLevel level) {
        timer++;
        if (check || timer % 600 == 5) {
            if (!level.hasChunkAt(worldPosition.above())) return;
            var trophy = level.getBlockState(worldPosition.above()).getBlock();
            output = MagicFieldAbsorberRules.trophy(
                    BuiltInRegistries.BLOCK.getKey(trophy).toString(), trophy instanceof AbstractSkullBlock);
            check = false;
        }
        boolean active = active();
        if (getBlockState().getValue(MagicFieldAbsorberBlock.ACTIVE) != active)
            level.setBlock(worldPosition, getBlockState().setValue(MagicFieldAbsorberBlock.ACTIVE, active), 3);
        if (active)
            EnergyTransfer.emitEnergyToSide(
                    output.type(), outputSide(), output.packetSize(timer), output.packetCount(), this);
    }

    @Override
    public boolean isEnergyType(EnergyType type, Direction side, boolean emitting) {
        return emitting && GregTechTags.Energy.ALL_GT.contains(type);
    }

    @Override
    public Collection<EnergyType> getEnergyTypes(Direction side) {
        return GregTechTags.Energy.ALL_GT;
    }

    @Override
    public boolean isEnergyEmittingTo(EnergyType type, Direction side, boolean theoretical) {
        return (side == null || side == outputSide()) && isEnergyType(type, side, true);
    }

    @Override
    public boolean isEnergyAcceptingFrom(EnergyType type, Direction side, boolean theoretical) {
        return false;
    }

    @Override
    public long getEnergyDemanded(EnergyType type, Direction side, long size) {
        return 0;
    }

    @Override
    public long getEnergyOffered(EnergyType type, Direction side, long size) {
        return 0;
    } // Push only; no duplicate pull generation.

    @Override
    public long getEnergySizeInputRecommended(EnergyType type, Direction side) {
        return 0;
    }

    @Override
    public long getEnergySizeOutputRecommended(EnergyType type, Direction side) {
        return output == null ? 64 : output.amount();
    }

    @Override
    public long getEnergySizeOutputMin(EnergyType type, Direction side) {
        return getEnergySizeOutputRecommended(type, side);
    }

    @Override
    public long getEnergySizeOutputMax(EnergyType type, Direction side) {
        return getEnergySizeOutputRecommended(type, side);
    }

    @Override
    protected void writeMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        tag.putBoolean("gt.stopped", stopped);
    }

    @Override
    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        stopped = tag.getBoolean("gt.stopped");
        check = true;
    }
}

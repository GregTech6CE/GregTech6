package gregtech.content.blockentity.energy;

import gregtech.api.addon.platform.EnergyBlock;
import gregtech.api.energy.EnergyType;
import gregtech.api.platform.machine.MachineControl;
import gregtech.content.block.energy.CreativeEnergyBlock;
import gregtech.content.blockentity.machine.MachineBlockEntity;
import gregtech.content.cover.ComponentCoverStorage;
import gregtech.content.cover.CoverAdmission;
import gregtech.content.cover.MachineCoverSpec;
import gregtech.content.cover.PanelCoverRuntime;
import gregtech.content.registry.GTBlockEntities;
import gregtech.engine.energy.CreativeEnergyData;
import gregtech.engine.energy.CreativeEnergyMath;
import gregtech.engine.energy.CreativeEnergySpec;
import gregtech.engine.energy.EnergyTransfer;
import gregtech.engine.energy.GTEnergyStorage;
import gregtech.engine.inventory.menu.CreativeEnergyMenu;
import gregtech.engine.tool.GTToolHelper;
import java.util.Collection;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Inexhaustible energy producer block entity backing all 9 GT6CE creative energy machines.
 *
 * <p>Emits configured packets every server tick according to each GT6 energy type's native packet
 * semantics (dual voltage/amperage for EU, dual speed/torque for RU, alternating ±KU strokes,
 * bipolar +MU front / -MU back, pure CU front without waste heat, RF/FE push + pull capability,
 * and standard LU/HU/QU emission).</p>
 */
public final class CreativeEnergyBlockEntity extends MachineBlockEntity
        implements EnergyBlock, MachineControl.Provider, MenuProvider {
    private final CreativeEnergySpec spec;
    private final ComponentCoverStorage componentCovers = new ComponentCoverStorage(this);

    private long rate;
    private int packets;
    private boolean enabled = true;
    private int pistonPhase;
    private long lastEmitted;

    public CreativeEnergyBlockEntity(BlockPos pos, BlockState state) {
        super(GTBlockEntities.CREATIVE_ENERGY.get(), pos, state, StateFormat.FLAT);
        this.spec = state.getBlock() instanceof CreativeEnergyBlock block ? block.spec() : CreativeEnergySpec.EU;
        this.rate = spec.defaultRate();
        this.packets = spec.defaultPackets();
        if (spec == CreativeEnergySpec.RF) {
            exposeEnergy(this::feOutputPort);
        }
    }

    public CreativeEnergySpec spec() {
        return spec;
    }

    public long rate() {
        return rate;
    }

    public int packets() {
        return packets;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public long lastEmitted() {
        return lastEmitted;
    }

    public long totalOutput() {
        return spec.dualParam() ? CreativeEnergyMath.safeTotal(rate, packets) : rate;
    }

    /** True when an attached cover (redstone machine controller / shutter stop) owns the enabled state. */
    public boolean isExternallyControlled() {
        if (isCoverStopped()) return true;
        if (!componentCovers.hasCovers()) return false;
        for (Direction side : Direction.values()) {
            var stack = CoverAdmission.activeCover(this, side);
            if (stack.isEmpty()) continue;
            var coverSpec = MachineCoverSpec.of(stack);
            if (coverSpec != null && !coverSpec.detector()) {
                return true;
            }
        }
        return false;
    }

    public CreativeEnergyData.Config config() {
        return new CreativeEnergyData.Config(rate, packets, enabled);
    }

    /** Sparse item payload retaining only non-default creative configuration for canonical stacking. */
    public CompoundTag saveItemData() {
        CompoundTag tag = new CompoundTag();
        CreativeEnergyData.Config cfg = config().clamp(spec);
        if (!cfg.isDefault(spec)) {
            CreativeEnergyData.writeToTag(tag, spec, cfg);
        }
        return tag;
    }

    public void setEnabled(boolean enabled) {
        applyConfig(this.rate, this.packets, enabled);
    }

    public void applyConfig(long newRate, int newPackets, boolean newEnabled) {
        if (!permitsWorldTransfer(true)) return;
        long clampedRate = CreativeEnergyMath.clampRate(spec, newRate);
        int clampedPackets = CreativeEnergyMath.clampPackets(spec, newPackets);
        if (clampedRate == rate && clampedPackets == packets && newEnabled == enabled) return;
        rate = clampedRate;
        packets = clampedPackets;
        enabled = newEnabled;
        setChanged();
        if (canMutate()) {
            syncActiveState(isRunning());
            syncMachineToClient();
        }
    }

    public Direction facing() {
        BlockState state = getBlockState();
        return state.hasProperty(CreativeEnergyBlock.FACING)
                ? state.getValue(CreativeEnergyBlock.FACING)
                : (spec.defaultFacingUp() ? Direction.UP : Direction.NORTH);
    }

    public boolean isRunning() {
        return enabled && !isCoverStopped();
    }

    private boolean isOutputFace(@Nullable Direction side) {
        if (side == null) return true;
        Direction front = facing();
        return spec.isBipolar() ? side.getAxis() == front.getAxis() : side == front;
    }

    @Override
    protected void tickServer(ServerLevel level) {
        componentCovers.tick();
        boolean running = isRunning() && canMutate();
        syncActiveState(running);
        if (!running) {
            lastEmitted = 0L;
            return;
        }
        Direction front = facing();
        long delivered = emitToWorld(front);
        lastEmitted = delivered;
    }

    private long emitToWorld(Direction front) {
        EnergyType type = spec.energyType();
        if (spec.isBipolar()) {
            long posPackets = EnergyTransfer.emitEnergyToSide(type, front, rate, 1L, this);
            if (!canMutate()) return posPackets * rate;
            long negPackets = EnergyTransfer.emitEnergyToSide(type, front.getOpposite(), -rate, 1L, this);
            return (posPackets + negPackets) * rate;
        }
        if (spec.isAlternatingStroke()) {
            pistonPhase = (pistonPhase + 1) & 3;
            long signed = pistonPhase > 1 ? -rate : rate;
            long accepted = EnergyTransfer.emitEnergyToSide(type, front, signed, 1L, this);
            return accepted * rate;
        }
        if (spec.isSizeIrrelevant()) {
            return EnergyTransfer.emitEnergyToSide(type, front, 1L, rate, this);
        }
        long accepted = EnergyTransfer.emitEnergyToSide(type, front, rate, packets, this);
        return accepted * rate;
    }

    private void syncActiveState(boolean active) {
        if (level == null || level.isClientSide) return;
        BlockState state = getBlockState();
        if (state.hasProperty(CreativeEnergyBlock.ACTIVE) && state.getValue(CreativeEnergyBlock.ACTIVE) != active) {
            level.setBlock(worldPosition, state.setValue(CreativeEnergyBlock.ACTIVE, active), Block.UPDATE_CLIENTS);
        }
    }

    // ── FE pull capability for Creative RF Engine ────────────────────────────

    private final GTEnergyStorage feStorage = new CreativeFeStorage();

    private @Nullable GTEnergyStorage feOutputPort(@Nullable Direction side) {
        if (spec != CreativeEnergySpec.RF) return null;
        if (side != null && side != facing()) return null;
        return feStorage;
    }

    private final class CreativeFeStorage implements GTEnergyStorage {
        @Override
        public int receiveEnergy(int maxReceive, boolean simulate) {
            return 0;
        }

        @Override
        public int extractEnergy(int maxExtract, boolean simulate) {
            if (maxExtract <= 0 || !isRunning() || !permitsWorldTransfer(!simulate)) return 0;
            return (int) Math.min(maxExtract, Math.min(Integer.MAX_VALUE, rate));
        }

        @Override
        public int getEnergyStored() {
            return isRunning() ? (int) Math.min(Integer.MAX_VALUE, rate) : 0;
        }

        @Override
        public int getMaxEnergyStored() {
            return (int) Math.min(Integer.MAX_VALUE, spec.maxRate());
        }

        @Override
        public boolean canExtract() {
            return isRunning();
        }

        @Override
        public boolean canReceive() {
            return false;
        }
    }

    // ── EnergyBlock ──────────────────────────────────────────────────────────

    @Override
    public boolean isEnergyType(EnergyType energy, @Nullable Direction side, boolean emitting) {
        return emitting && energy == spec.energyType() && isOutputFace(side);
    }

    @Override
    public Collection<EnergyType> getEnergyTypes(@Nullable Direction side) {
        return isOutputFace(side) ? List.of(spec.energyType()) : List.of();
    }

    @Override
    public boolean isEnergyAcceptingFrom(EnergyType energy, @Nullable Direction side, boolean theoretical) {
        return false;
    }

    @Override
    public boolean isEnergyEmittingTo(EnergyType energy, @Nullable Direction side, boolean theoretical) {
        return energy == spec.energyType() && isOutputFace(side) && (theoretical || isRunning());
    }

    @Override
    public long getEnergyDemanded(EnergyType energy, @Nullable Direction side, long size) {
        return 0L;
    }

    @Override
    public long getEnergyOffered(EnergyType energy, @Nullable Direction side, long size) {
        if (!isEnergyEmittingTo(energy, side, false)) return 0L;
        return spec.isSizeIrrelevant() ? rate : packets;
    }

    @Override
    public long doExtract(EnergyType energy, @Nullable Direction side, long size, long amount, boolean doExtract) {
        if (amount <= 0 || !isEnergyEmittingTo(energy, side, false)) return 0L;
        return Math.min(amount, getEnergyOffered(energy, side, size));
    }

    @Override
    public long getEnergySizeInputRecommended(EnergyType energy, @Nullable Direction side) {
        return 0L;
    }

    @Override
    public long getEnergySizeOutputRecommended(EnergyType energy, @Nullable Direction side) {
        return isEnergyEmittingTo(energy, side, true) ? rate : 0L;
    }

    @Override
    public long getEnergySizeOutputMin(EnergyType energy, @Nullable Direction side) {
        return isEnergyEmittingTo(energy, side, true) ? (spec.isSizeIrrelevant() ? 1L : rate) : 0L;
    }

    @Override
    public long getEnergySizeOutputMax(EnergyType energy, @Nullable Direction side) {
        return isEnergyEmittingTo(energy, side, true) ? rate : 0L;
    }

    // ── MachineControl.Provider ──────────────────────────────────────────────

    @Override
    public @Nullable MachineControl machineControl(Direction side) {
        return new MachineControl() {
            @Override
            public boolean supportsProgress() {
                return false;
            }

            @Override
            public boolean enabled() {
                return enabled;
            }

            @Override
            public boolean setEnabled(boolean value) {
                CreativeEnergyBlockEntity.this.setEnabled(value);
                return enabled;
            }

            @Override
            public boolean running() {
                return isRunning();
            }

            @Override
            public boolean active() {
                return isRunning();
            }

            @Override
            public long progress() {
                return 0L;
            }

            @Override
            public long progressMax() {
                return 0L;
            }
        };
    }

    // ── PanelCoverHost ───────────────────────────────────────────────────────

    @Override
    public ItemStack getCover(Direction side) {
        return componentCovers.get(side);
    }

    @Override
    public boolean attachCover(Direction side, ItemStack stack) {
        return componentCovers.attach(side, stack);
    }

    @Override
    public ItemStack removeCover(Direction side) {
        return componentCovers.remove(side);
    }

    @Override
    public void clearCoversOnRemoval(boolean emitDrops) {
        componentCovers.clear(emitDrops);
    }

    @Override
    public boolean isCoverShuttered(Direction side) {
        return !componentCovers.get(side).isEmpty() && componentCovers.panels().shuttered(side);
    }

    @Override
    public boolean isCoverStopped() {
        return componentCovers.hasCovers() && componentCovers.panels().stopped();
    }

    @Override
    public PanelCoverRuntime panels() {
        return componentCovers.panels();
    }

    @Override
    public boolean consumesTool(ItemStack tool) {
        return GTToolHelper.isMachineWrench(tool) || GTToolHelper.isMagnifyingGlass(tool);
    }

    public void dropComponentCovers() {
        componentCovers.drop();
    }

    // ── MenuProvider ─────────────────────────────────────────────────────────

    @Override
    public Component getDisplayName() {
        return getBlockState().getBlock().getName();
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new CreativeEnergyMenu(id, inventory, this);
    }

    // ── Persistence ──────────────────────────────────────────────────────────

    @Override
    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        componentCovers.load(tag, lookup);
        CreativeEnergyData.Config cfg = CreativeEnergyData.readFromTag(tag, spec);
        rate = cfg.rate();
        packets = cfg.packets();
        enabled = cfg.enabled();
    }

    @Override
    protected void writeMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        componentCovers.save(tag, lookup);
        CreativeEnergyData.writeToTag(tag, spec, config());
    }

    @Override
    protected void writeUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        CreativeEnergyData.writeToTag(tag, spec, config());
        componentCovers.save(tag, lookup);
    }
}

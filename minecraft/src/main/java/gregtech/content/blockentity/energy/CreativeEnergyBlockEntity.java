package gregtech.content.blockentity.energy;

import gregtech.api.energy.EnergyType;
import gregtech.api.platform.machine.MachineControl;
import gregtech.content.block.energy.CreativeEnergyBlock;
import gregtech.content.blockentity.WithMachineEnergy;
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
import gregtech.engine.machine.ControlPanel;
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
 * and standard LU/HU/QU emission). Active pushes, GT pulls, and FE pulls share one per-tick budget
 * keyed by {@code level.getGameTime()} and enforce the same face, shutter, and packet-size rules.</p>
 */
public final class CreativeEnergyBlockEntity extends MachineBlockEntity
        implements WithMachineEnergy, MachineControl.Provider, MenuProvider {
    private final CreativeEnergySpec spec;
    private final ComponentCoverStorage componentCovers = new ComponentCoverStorage(this);
    private final MachineControl control;
    private final @Nullable GTEnergyStorage[] fePorts;

    private long rate;
    private int packets;
    private boolean enabled = true;
    private int pistonPhase;

    // Shared per-tick delivery ledger (units for size-irrelevant types, packets for fixed-packet types).
    private long budgetTick = Long.MIN_VALUE;
    private long spentPrimary;
    private long reservedPrimary;
    private long spentOpposite;
    private long reservedOpposite;

    public CreativeEnergyBlockEntity(BlockPos pos, BlockState state) {
        super(GTBlockEntities.CREATIVE_ENERGY.get(), pos, state, StateFormat.FLAT);
        this.spec = state.getBlock() instanceof CreativeEnergyBlock block ? block.spec() : CreativeEnergySpec.EU;
        this.rate = spec.defaultRate();
        this.packets = spec.defaultPackets();
        this.control =
                ControlPanel.switchable(context, this::isEnabled, this::setEnabled, this::isRunning, this::isRunning);
        if (spec == CreativeEnergySpec.RF) {
            this.fePorts = new GTEnergyStorage[Direction.values().length + 1];
            for (Direction side : Direction.values()) {
                this.fePorts[side.ordinal()] = new CreativeFeStorage(side);
            }
            this.fePorts[Direction.values().length] = new CreativeFeStorage(null);
            exposeEnergy(this::feOutputPort);
        } else {
            this.fePorts = null;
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

    /** Configured nominal per-tick output rating (independent of live enabled/stopped state). */
    public long configuredTotalOutput() {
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

    public void setEnabled(boolean newEnabled) {
        applyState(this.rate, this.packets, newEnabled);
    }

    /** Updates output rate and packet count without altering the live enabled state. */
    public void applyParams(long newRate, int newPackets) {
        applyState(newRate, newPackets, this.enabled);
    }

    public void applyConfig(long newRate, int newPackets, boolean newEnabled) {
        applyState(newRate, newPackets, newEnabled);
    }

    private void applyState(long newRate, int newPackets, boolean newEnabled) {
        if (!permitsWorldTransfer(true)) return;
        long clampedRate = CreativeEnergyMath.clampRate(spec, newRate);
        int clampedPackets = CreativeEnergyMath.clampPackets(spec, newPackets);
        if (clampedRate == rate && clampedPackets == packets && newEnabled == enabled) return;
        synchronized (this) {
            rate = clampedRate;
            packets = clampedPackets;
            enabled = newEnabled;
        }
        setChanged();
        if (canMutate()) {
            syncActiveState(isRunning());
            syncMachineToClient();
        }
    }

    @Override
    public void setBlockState(BlockState state) {
        Direction previousFacing = facing();
        super.setBlockState(state);
        if (facing() != previousFacing) {
            refreshPortAccess();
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

    private boolean canEmitToSide(@Nullable Direction side, boolean theoretical) {
        if (!isOutputFace(side)) return false;
        if (theoretical) return true;
        if (!permitsTransfer(false) || !isRunning()) return false;
        return side == null || !isCoverShuttered(side);
    }

    // ── Shared per-tick budget ───────────────────────────────────────────────

    private long currentTick() {
        return level != null ? level.getGameTime() : Long.MIN_VALUE + 1L;
    }

    private void syncTickBudget() {
        long now = currentTick();
        if (budgetTick == now) return;
        budgetTick = now;
        if (spec.isAlternatingStroke()) {
            pistonPhase = (pistonPhase + 1) & 3;
        }
        spentPrimary = 0L;
        reservedPrimary = 0L;
        spentOpposite = 0L;
        reservedOpposite = 0L;
    }

    private long primaryBudgetCapacity() {
        return spec.isSizeIrrelevant() ? rate : packets;
    }

    private long availablePrimary() {
        return Math.max(0L, primaryBudgetCapacity() - spentPrimary - reservedPrimary);
    }

    private long availableOpposite() {
        return spec.isBipolar() ? Math.max(0L, 1L - spentOpposite - reservedOpposite) : 0L;
    }

    private long currentKuStrokeSize() {
        return pistonPhase > 1 ? -rate : rate;
    }

    @Override
    protected void tickServer(ServerLevel level) {
        componentCovers.tick();
        boolean running = isRunning() && canMutate();
        syncActiveState(running);
        if (!running) {
            return;
        }
        emitToWorld(facing());
    }

    private void emitToWorld(Direction front) {
        EnergyType type = spec.energyType();
        if (spec.isBipolar()) {
            if (canEmitToSide(front, false)) {
                emitPrimary(type, front, rate);
            }
            if (!canMutate()) return;
            Direction back = front.getOpposite();
            if (canEmitToSide(back, false)) {
                emitOpposite(type, back, -rate);
            }
            return;
        }
        if (!canEmitToSide(front, false)) return;
        if (spec.isAlternatingStroke()) {
            long signed;
            synchronized (this) {
                syncTickBudget();
                signed = currentKuStrokeSize();
            }
            emitPrimary(type, front, signed);
            return;
        }
        if (spec.isSizeIrrelevant()) {
            emitPrimary(type, front, 1L);
            return;
        }
        emitPrimary(type, front, rate);
    }

    private void emitPrimary(EnergyType type, Direction side, long packetSize) {
        long toSend;
        synchronized (this) {
            syncTickBudget();
            toSend = availablePrimary();
            if (toSend <= 0L) return;
            reservedPrimary += toSend;
        }
        try {
            EnergyTransfer.emitEnergyToSide(type, side, packetSize, toSend, this, accepted -> {
                synchronized (this) {
                    long settled = Math.max(0L, Math.min(toSend, accepted));
                    spentPrimary += settled;
                }
            });
        } finally {
            synchronized (this) {
                reservedPrimary = Math.max(0L, reservedPrimary - toSend);
            }
        }
    }

    private void emitOpposite(EnergyType type, Direction side, long packetSize) {
        long toSend;
        synchronized (this) {
            syncTickBudget();
            toSend = availableOpposite();
            if (toSend <= 0L) return;
            reservedOpposite += toSend;
        }
        try {
            EnergyTransfer.emitEnergyToSide(type, side, packetSize, toSend, this, accepted -> {
                synchronized (this) {
                    long settled = Math.max(0L, Math.min(toSend, accepted));
                    spentOpposite += settled;
                }
            });
        } finally {
            synchronized (this) {
                reservedOpposite = Math.max(0L, reservedOpposite - toSend);
            }
        }
    }

    private void syncActiveState(boolean active) {
        if (level == null || level.isClientSide) return;
        BlockState state = getBlockState();
        if (state.hasProperty(CreativeEnergyBlock.ACTIVE) && state.getValue(CreativeEnergyBlock.ACTIVE) != active) {
            level.setBlock(worldPosition, state.setValue(CreativeEnergyBlock.ACTIVE, active), Block.UPDATE_CLIENTS);
        }
    }

    // ── FE pull capability for Creative RF Engine ────────────────────────────

    private @Nullable GTEnergyStorage feOutputPort(@Nullable Direction side) {
        if (fePorts == null) return null;
        if (side != null && side != facing()) return null;
        return fePorts[side == null ? Direction.values().length : side.ordinal()];
    }

    private final class CreativeFeStorage implements GTEnergyStorage {
        private final @Nullable Direction side;

        private CreativeFeStorage(@Nullable Direction side) {
            this.side = side;
        }

        private boolean canAccess() {
            return canEmitToSide(side, false);
        }

        @Override
        public int receiveEnergy(int maxReceive, boolean simulate) {
            return 0;
        }

        @Override
        public int extractEnergy(int maxExtract, boolean simulate) {
            if (maxExtract <= 0 || !canAccess() || !permitsWorldTransfer(!simulate)) return 0;
            synchronized (CreativeEnergyBlockEntity.this) {
                syncTickBudget();
                long avail = availablePrimary();
                long taken = Math.min(maxExtract, Math.min(Integer.MAX_VALUE, avail));
                if (!simulate && taken > 0L) {
                    spentPrimary += taken;
                }
                return (int) taken;
            }
        }

        @Override
        public int getEnergyStored() {
            if (!canAccess()) return 0;
            synchronized (CreativeEnergyBlockEntity.this) {
                syncTickBudget();
                return (int) Math.min(Integer.MAX_VALUE, availablePrimary());
            }
        }

        @Override
        public int getMaxEnergyStored() {
            return (int) Math.min(Integer.MAX_VALUE, spec.maxRate());
        }

        @Override
        public boolean canExtract() {
            return canAccess();
        }

        @Override
        public boolean canReceive() {
            return false;
        }
    }

    // ── WithMachineEnergy ────────────────────────────────────────────────────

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
        return energy == spec.energyType() && canEmitToSide(side, theoretical);
    }

    @Override
    public long getEnergyDemanded(EnergyType energy, @Nullable Direction side, long size) {
        return 0L;
    }

    @Override
    public long getEnergyOffered(EnergyType energy, @Nullable Direction side, long size) {
        if (energy != spec.energyType() || size == 0L || size == Long.MIN_VALUE || !canEmitToSide(side, false)) {
            return 0L;
        }
        synchronized (this) {
            syncTickBudget();
            return offeredPacketsLocked(side, size);
        }
    }

    @Override
    public long doExtract(EnergyType energy, @Nullable Direction side, long size, long amount, boolean doExtract) {
        if (amount <= 0L
                || energy != spec.energyType()
                || size == 0L
                || size == Long.MIN_VALUE
                || !canEmitToSide(side, false)
                || (doExtract && !permitsTransfer(true))) {
            return 0L;
        }
        synchronized (this) {
            syncTickBudget();
            return extractPacketsLocked(side, size, amount, doExtract);
        }
    }

    private long offeredPacketsLocked(@Nullable Direction side, long size) {
        if (spec.isSizeIrrelevant()) {
            return size > 0L ? availablePrimary() / size : 0L;
        }
        if (spec.isBipolar()) {
            Direction front = facing();
            if ((side == null || side == front) && size == rate) return availablePrimary();
            if ((side == null || side == front.getOpposite()) && size == -rate) return availableOpposite();
            return 0L;
        }
        if (spec.isAlternatingStroke()) {
            return size == currentKuStrokeSize() ? availablePrimary() : 0L;
        }
        return size == rate ? availablePrimary() : 0L;
    }

    private long extractPacketsLocked(@Nullable Direction side, long size, long amount, boolean execute) {
        if (spec.isSizeIrrelevant()) {
            if (size <= 0L) return 0L;
            long offered = availablePrimary() / size;
            long taken = Math.min(amount, offered);
            if (execute && taken > 0L) {
                spentPrimary += taken * size;
            }
            return taken;
        }
        if (spec.isBipolar()) {
            Direction front = facing();
            if ((side == null || side == front) && size == rate) {
                long taken = Math.min(amount, availablePrimary());
                if (execute && taken > 0L) spentPrimary += taken;
                return taken;
            }
            if ((side == null || side == front.getOpposite()) && size == -rate) {
                long taken = Math.min(amount, availableOpposite());
                if (execute && taken > 0L) spentOpposite += taken;
                return taken;
            }
            return 0L;
        }
        if (spec.isAlternatingStroke()) {
            if (size != currentKuStrokeSize()) return 0L;
            long taken = Math.min(amount, availablePrimary());
            if (execute && taken > 0L) spentPrimary += taken;
            return taken;
        }
        if (size != rate) return 0L;
        long taken = Math.min(amount, availablePrimary());
        if (execute && taken > 0L) spentPrimary += taken;
        return taken;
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
    public MachineControl machineControl(Direction side) {
        connect();
        return control;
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

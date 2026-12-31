package gregtech.engine.machine;

import gregtech.api.addon.platform.EnergyBlock;
import gregtech.api.energy.EnergyType;
import gregtech.content.blockentity.WithMachineEnergy;
import gregtech.content.data.GregTechTags;
import gregtech.content.machine.MachineInputAverage;
import gregtech.engine.energy.EnergyGate;
import gregtech.engine.energy.EnergyTransfer;
import gregtech.engine.energy.FaceConfig;
import gregtech.engine.energy.MachineOverload;
import gregtech.engine.machine.BasicMachineSpec.AuxiliaryEnergy;
import gregtech.engine.machine.BasicMachineSpec.Energy;
import gregtech.engine.machine.runtime.Change;
import gregtech.engine.machine.runtime.PartContext;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

/**
 * A rated per-tick input and an optional persistent startup buffer. The block entity remains the
 * network endpoint: only its raw injection hook delegates here, after the native packet gate.
 */
public final class MachineEnergyPort implements WithMachineEnergy.InputView {
    private static final String NBT_ENERGY = "gt.energy";
    private static final String NBT_AUX_ENERGY = "gt.aux_energy";
    private static final String NBT_STARTUP_ENERGY = "gt.startup_energy";

    /**
     * Job-scoped charge paid directly at a structure port, not from a per-tick buffer.
     * Accept the final whole packet but keep only the outstanding units.
     */
    public static final class StartupCharge {
        private final long maximumPacket;
        private long required;
        private long paid;

        public StartupCharge(long maximumPacket) {
            if (maximumPacket <= 0) throw new IllegalArgumentException("Invalid startup packet limit");
            this.maximumPacket = maximumPacket;
        }

        public void begin(long required, boolean prepaid) {
            restore(required, prepaid ? 0 : required);
        }

        public void restore(long required, long remaining) {
            this.required = Math.max(0, required);
            paid = this.required - Math.max(0, Math.min(this.required, remaining));
        }

        public long paid() {
            return paid;
        }

        public long required() {
            return required;
        }

        public long remaining() {
            return required - paid;
        }

        public boolean ready() {
            return remaining() == 0;
        }

        public long demand(long size) {
            return size > 0 && size <= maximumPacket ? BasicMachineEnergy.demanded(paid, required, size) : 0;
        }

        public long accept(long size, long packets, boolean execute) {
            if (packets <= 0) return 0;
            long accepted = Math.min(packets, demand(size));
            if (execute && accepted > 0) paid = BasicMachineEnergy.add(paid, required, size, accepted);
            return accepted;
        }
    }

    private final BlockEntity owner;
    private final EnergyBlock endpoint;
    private final Supplier<Direction> facing;
    private final BooleanSupplier stopped;
    private final LongSupplier maximum;
    private final LongSupplier recommended;
    private final PartContext context;
    private final Energy primary;
    private final int primaryFaces;
    private final AuxiliaryEnergy auxiliary;
    private final List<EnergyType> types;
    private Direction adjacentFacing;

    private final EnergyBuffer primaryBank;

    @Nullable
    private final EnergyBuffer auxiliaryBank;

    @Nullable
    private EnergyBuffer reservedInput;

    private long startup;
    private boolean boundToLine;
    private final MachineInputAverage inputAverage = new MachineInputAverage();
    private long lastOverloadTick = Long.MIN_VALUE;
    private long lastInsufficientTick = Long.MIN_VALUE;

    public MachineEnergyPort(
            PartContext context,
            Supplier<Direction> facing,
            BooleanSupplier stopped,
            LongSupplier maximum,
            Energy primary,
            int primaryFaces,
            @Nullable AuxiliaryEnergy auxiliary) {
        this(context, facing, stopped, maximum, primary, primaryFaces, auxiliary, primary::inputPerTick);
    }

    public MachineEnergyPort(
            PartContext context,
            Supplier<Direction> facing,
            BooleanSupplier stopped,
            LongSupplier maximum,
            Energy primary,
            int primaryFaces,
            @Nullable AuxiliaryEnergy auxiliary,
            LongSupplier recommended) {
        this.recommended = recommended;
        this.context = context;
        this.owner = context.owner();
        if (!(owner instanceof EnergyBlock energy)) throw new IllegalArgumentException("Expected an EnergyBlock host");
        this.endpoint = energy;
        this.facing = facing;
        this.stopped = stopped;
        this.maximum = maximum;
        this.primary = primary;
        this.primaryFaces = primaryFaces;
        this.auxiliary = auxiliary;
        primaryBank = new EnergyBuffer(context);
        auxiliaryBank = auxiliary == null ? null : new EnergyBuffer(context, auxiliary.capacity());
        types = auxiliary == null || primary.type() == auxiliary.type()
                ? List.of(primary.type())
                : List.of(primary.type(), auxiliary.type());
    }

    /** One job owns both startup debt and per-tick dissipation, including across reloads. */
    void bindRecipeLine(BlockEntity host) {
        if (host != owner) throw new IllegalArgumentException("Energy port belongs to another machine");
        if (boundToLine) throw new IllegalStateException("Each MachineRecipeLine needs its own MachineEnergyPort");
        boundToLine = true;
    }

    public long stored() {
        return primaryBank.stored();
    }

    public void clearStored() {
        primaryBank.restore(0);
    }

    /** Unused primary energy dissipates; neither the auxiliary bank nor the debt expires. */
    public void drain(long ratedMaximum) {
        primaryBank.restore(BasicMachineEnergy.drain(stored(), ratedMaximum));
    }

    public long auxStored() {
        return auxiliaryBank == null ? 0 : auxiliaryBank.stored();
    }

    public long startup() {
        return startup;
    }

    public void setStartup(long value) {
        startup = Math.max(0, value);
    }

    public void clearStartup() {
        startup = 0;
    }

    /** The job cannot advance until its whole startup cost has been paid. */
    public boolean payStartup() {
        if (startup == 0) return true;
        if (auxiliaryBank == null) return false;
        var paid = BasicMachineEnergy.payStartup(auxStored(), startup);
        auxiliaryBank.restore(paid.auxStored());
        startup = paid.startup();
        return startup == 0;
    }

    public List<EnergyType> types() {
        return types;
    }

    public boolean supports(EnergyType type) {
        return type != null && types.contains(type);
    }

    /** Equal energy types are distinguished by face. Legacy unsided calls prefer the auxiliary input. */
    private boolean auxiliary(EnergyType type, @Nullable Direction side) {
        return auxiliary != null
                && auxiliary.type() == type
                && (side == null
                        || FaceConfig.has(auxiliary.faceMask(), MachineDirections.relative(facing.get(), side)));
    }

    public boolean accepts(EnergyType type, @Nullable Direction side, boolean theoretical) {
        if (!supports(type)) return false;
        if (!theoretical) {
            if (owner.isRemoved() || stopped.getAsBoolean() || owner.getLevel() != null && !context.canRead())
                return false;
            if (reservedInput != null && reservedInput == (auxiliary(type, side) ? auxiliaryBank : primaryBank))
                return false;
        }
        return side == null
                || (primary.type() == type
                        && FaceConfig.has(primaryFaces, MachineDirections.relative(facing.get(), side)))
                || auxiliary(type, side);
    }

    public long recommended(EnergyType type, @Nullable Direction side) {
        return recommended(type, side, recommended.getAsLong());
    }

    public long recommended(EnergyType type, @Nullable Direction side, long primaryRating) {
        return auxiliary(type, side) ? auxiliary.inputPerTick() : primaryRating;
    }

    public long minimum(EnergyType type, @Nullable Direction side) {
        if (auxiliary(type, side)) return auxiliary.min();
        return primary.range().min();
    }

    public long maximum(EnergyType type, @Nullable Direction side) {
        if (auxiliary(type, side)) return auxiliary.max();
        return maximum.getAsLong();
    }

    @Override
    public long stored(EnergyType type, @Nullable Direction side) {
        if (auxiliary(type, side)) return auxStored();
        return type == primary.type() ? stored() : 0;
    }

    @Override
    public long capacity(EnergyType type, @Nullable Direction side) {
        if (auxiliary(type, side)) return auxiliary.capacity();
        return type == primary.type() ? maximum.getAsLong() : 0;
    }

    public long demanded(EnergyType type, @Nullable Direction side, long size) {
        if (size == 0 || size == Long.MIN_VALUE || !endpoint.isEnergyAcceptingFrom(type, side, false)) return 0;
        return auxiliary(type, side)
                ? BasicMachineEnergy.demanded(auxStored(), auxiliary.capacity(), size)
                : BasicMachineEnergy.demanded(stored(), maximum.getAsLong(), size);
    }

    private boolean canInject(EnergyType type, @Nullable Direction side, long size, long amount, boolean execute) {
        // Consult the actual endpoint: e.g. a matter fabricator also requires a formed structure.
        // A worldless preview can ask about capacity, but cannot pay a job or trigger an overload.
        return amount > 0
                && size != 0
                && size != Long.MIN_VALUE
                && endpoint.isEnergyAcceptingFrom(type, side, false)
                && (!execute || context.canMutate());
    }

    /** Raw storage hook. The host has already checked its identity before the native packet gate. */
    public long inject(EnergyType type, @Nullable Direction side, long size, long amount, boolean execute) {
        if (!canInject(type, side, size, amount, execute)) return 0;
        return injectPacket(type, size, amount, execute, auxiliary(type, side));
    }

    /** A structure input has its own faces and always addresses the primary bank, not the unsided route. */
    public long injectPrimary(EnergyType type, long size, long amount, boolean execute) {
        if (reservedInput == primaryBank
                || type != primary.type()
                || !canInject(type, null, size, amount, execute)
                || owner.getLevel() != null && !context.revalidate()) return 0;
        long minimum = primary.range().min();
        if (execute && !GregTechTags.Energy.isSizeIrrelevant(type) && Math.abs(size) < minimum)
            lastInsufficientTick = owner.getLevel().getGameTime();
        return EnergyGate.gateInjection(
                type, true, size, minimum, amount, () -> injectPacket(type, size, amount, execute, false));
    }

    private long injectPacket(EnergyType type, long size, long amount, boolean execute, boolean aux) {
        if (reservedInput == (aux ? auxiliaryBank : primaryBank)) return 0;
        long magnitude = Math.abs(size);
        if (aux && magnitude < auxiliary.min()) return 0;
        long limit = aux ? auxiliary.max() : maximum.getAsLong();
        if (magnitude > limit) {
            // GT consumes an oversized packet without crediting the buffer.
            if (execute) {
                Level level = owner.getLevel();
                if (level != null) lastOverloadTick = level.getGameTime();
                MachineOverload.apply(owner, magnitude, type);
                context.revalidate();
            }
            return amount;
        }
        long capacity = aux ? auxiliary.capacity() : limit;
        long accepted = BasicMachineEnergy.accepted(aux ? auxStored() : stored(), capacity, size, amount);
        if (execute && accepted > 0)
            receive(aux, size, accepted, capacity, owner.getLevel().getGameTime());
        return accepted;
    }

    private void receive(boolean aux, long size, long packets, long capacity, long tick) {
        // A stop or suspension during extraction blocks work, not settlement of an already paid packet.
        if (aux) {
            auxiliaryBank.creditPackets(capacity, size, packets);
            if (context.canMutate() && !stopped.getAsBoolean() && context.revalidate()) payStartup();
        } else {
            long before = stored();
            primaryBank.creditPackets(capacity, size, packets);
            inputAverage.record(tick, stored() - before);
        }
        context.changed(Change.SAVE);
    }

    public void adjacentSourcesChanged() {
        adjacentFacing = null;
    }

    /** Callers can supply a structure-specific source layout instead of the six adjacent blocks. */
    public boolean needsSourceRefresh() {
        Direction current = facing.get();
        if (current == adjacentFacing) return false;
        adjacentFacing = current;
        return true;
    }

    public void updateAdjacentSources() {
        Level level = owner.getLevel();
        for (var side : Direction.values()) {
            if (!context.canMutate()) return;
            if (!endpoint.isEnergyAcceptingFrom(primary.type(), side, true)) continue;
            var target = owner.getBlockPos().relative(side);
            if (level.hasChunkAt(target)
                    && AdjacentEnergyControl.update(
                            level.getBlockEntity(target), primary.type(), side.getOpposite(), !stopped.getAsBoolean()))
                context.revalidate();
        }
    }

    /** True admits the next local recipe step: check the host on entry and again after polling neighbours. */
    public boolean supply(Level level, boolean timeEnergy, boolean pollNow) {
        if (reservedInput != null || owner.getLevel() != level || !context.canMutate() || stopped.getAsBoolean())
            return false;
        if (timeEnergy) primaryBank.creditPackets(maximum.getAsLong(), 1, 1);
        if (!pollNow && level.getGameTime() % 12 != 0) return true;
        if (primaryFaces != 0) poll(primaryFaces, primary.type(), primary.inputPerTick(), maximum.getAsLong(), false);
        if (auxiliary != null)
            poll(auxiliary.faceMask(), auxiliary.type(), auxiliary.inputPerTick(), auxiliary.capacity(), true);
        return !stopped.getAsBoolean() && context.canMutate();
    }

    private void poll(int mask, EnergyType type, long size, long capacity, boolean aux) {
        for (int dir = 0; dir < 6; dir++) {
            if (!FaceConfig.has(mask, dir)) continue;
            if (stopped.getAsBoolean() || !context.canMutate()) return;
            int face = dir;
            Direction side = MachineDirections.absolute(facing.get(), face);
            long tick = owner.getLevel().getGameTime();
            try {
                EnergyTransfer.pullFromSide(
                        context,
                        type,
                        side,
                        size,
                        () -> {
                            if (stopped.getAsBoolean() || MachineDirections.absolute(facing.get(), face) != side)
                                return 0;
                            reservedInput = aux ? auxiliaryBank : primaryBank;
                            return BasicMachineEnergy.demanded(reservedInput.stored(), capacity, size);
                        },
                        packets -> receive(aux, size, packets, capacity, tick));
            } finally {
                reservedInput = null;
            }
        }
    }

    public double average(@Nullable Level level) {
        return level == null ? 0 : inputAverage.average(level.getGameTime());
    }

    public void recordInsufficient(EnergyType type, @Nullable Direction side) {
        if (!auxiliary(type, side) && context.canMutate())
            lastInsufficientTick = owner.getLevel().getGameTime();
    }

    public boolean overloaded(@Nullable Level level) {
        return recent(level, lastOverloadTick);
    }

    public boolean insufficient(@Nullable Level level) {
        return recent(level, lastInsufficientTick);
    }

    private static boolean recent(@Nullable Level level, long tick) {
        if (level == null || tick == Long.MIN_VALUE) return false;
        long elapsed = level.getGameTime() - tick;
        return elapsed >= 0 && elapsed < MachineInputAverage.WINDOW;
    }

    public void save(CompoundTag tag) {
        primaryBank.save(tag, NBT_ENERGY);
        if (auxiliaryBank != null) {
            auxiliaryBank.save(tag, NBT_AUX_ENERGY);
            tag.putLong(NBT_STARTUP_ENERGY, startup);
        }
    }

    public void load(CompoundTag tag) {
        primaryBank.load(tag, NBT_ENERGY);
        if (auxiliaryBank != null) auxiliaryBank.load(tag, NBT_AUX_ENERGY);
        startup = Math.max(0, tag.getLong(NBT_STARTUP_ENERGY));
        adjacentSourcesChanged();
    }

    /** Clamp legacy balances after loading the job. */
    public void sanitize(boolean hasJob) {
        primaryBank.restore(Math.min(stored(), maximum.getAsLong()));
        if (auxiliary == null || !hasJob) clearStartup();
    }
}

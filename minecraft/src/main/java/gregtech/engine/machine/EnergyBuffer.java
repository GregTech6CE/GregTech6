package gregtech.engine.machine;

import gregtech.engine.energy.EnergyConversionMeter;
import gregtech.engine.energy.EnergyPackets;
import gregtech.engine.machine.runtime.Change;
import gregtech.engine.machine.runtime.PartContext;
import java.util.Objects;
import java.util.function.LongConsumer;
import java.util.function.LongUnaryOperator;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;

/**
 * One balance per physical store. Only a hard limit caps storage; refill targets, recipe
 * budgets and boiler hazard thresholds must not truncate a fuel charge or incoming heat.
 */
public final class EnergyBuffer implements EnergyView.Output, EnergyView.Refill {
    @FunctionalInterface
    public interface Outlet {
        /** Confirm each delivery synchronously, in packets, before calling any further foreign code. */
        void send(long signedSize, long packets, LongConsumer receipt);
    }

    @FunctionalInterface
    public interface Delivery {
        /** Debit input units as they are delivered or dissipated, not after the last callback. */
        void send(long reserved, LongConsumer debit);
    }

    private record Output(long packet, int amperes, long target, Outlet outlet, EnergyConversionMeter meter) {}

    private final PartContext context;
    private final long limit;

    @Nullable
    private final Output output;

    private long stored;
    private long reserved;

    public EnergyBuffer(PartContext context) {
        this(context, Long.MAX_VALUE);
    }

    public EnergyBuffer(PartContext context, long capacity) {
        this(context, capacity, null);
    }

    private EnergyBuffer(PartContext context, long capacity, @Nullable Output output) {
        if (capacity < 0) throw new IllegalArgumentException("Negative energy capacity");
        this.context = Objects.requireNonNull(context);
        this.limit = capacity;
        this.output = output;
    }

    public static EnergyBuffer generator(
            PartContext context, long packet, int amperes, int reservePackets, Outlet outlet) {
        if (packet == 0 || packet == Long.MIN_VALUE || amperes <= 0 || reservePackets <= 0)
            throw new IllegalArgumentException("Invalid generator packet or count");
        long target = Math.multiplyExact(Math.abs(packet), reservePackets);
        return new EnergyBuffer(
                context,
                Long.MAX_VALUE,
                new Output(packet, amperes, target, Objects.requireNonNull(outlet), new EnergyConversionMeter()));
    }

    @Override
    public long stored() {
        return stored;
    }

    @Override
    public long capacity() {
        return output == null ? limit : Math.max(output.target, stored);
    }

    public long available() {
        return stored - reserved;
    }

    public boolean sending() {
        return reserved != 0;
    }

    /** A read or a device's own conversion replaces the value without publishing a partial state. */
    public void restore(long amount) {
        if (sending()) throw new IllegalStateException("Cannot replace energy during emission");
        stored = Math.max(0, Math.min(amount, limit));
    }

    /** Local conversion only. The host publishes the complete operation, not each intermediate delta. */
    public void add(long amount) {
        stored += clamp(amount);
    }

    private long clamp(long amount) {
        return amount < 0 ? Math.max(-available(), amount) : Math.min(amount, limit - stored);
    }

    public void load(CompoundTag tag, String key) {
        restore(tag.getLong(key));
    }

    public void save(CompoundTag tag, String key) {
        tag.putLong(key, stored);
    }

    /** Signed deltas, including cooling. Only unreserved units may leave during an outlet callback. */
    public long insert(long amount, boolean simulate) {
        if (amount == 0 || amount == Long.MIN_VALUE) return 0;
        if (simulate) {
            if (!context.canRead()
                    && (context.owner().getLevel() != null || context.owner().isRemoved())) return 0;
        } else if (!context.canMutate() || !context.revalidate()) return 0;
        long accepted = clamp(amount);
        if (!simulate && accepted != 0) {
            stored += accepted;
            context.changed(Change.SAVE);
        }
        return accepted;
    }

    public long extract(long amount, boolean simulate) {
        return amount == Long.MIN_VALUE ? 0 : -insert(-amount, simulate);
    }

    /** Packet sign can encode rotation. Only complete packets fit under a physical limit. */
    public long roomFor(long size) {
        return roomFor(size, limit);
    }

    /** A retuned converter may lower its intake rating without deleting previously accepted energy. */
    public long roomFor(long size, long rating) {
        long space = Math.min(limit, Math.max(0, rating)) - stored;
        return EnergyPackets.fitting(Long.MAX_VALUE, space, Math.abs(size));
    }

    public long receive(long size, long packets, boolean execute) {
        long count = Math.min(packets, roomFor(size));
        if (count <= 0) return 0;
        long cost = Math.abs(size);
        return insert(cost * count, !execute) / cost;
    }

    /** A metered job may consume the final whole packet but keep only the units still owed. */
    public void creditPackets(long budget, long size, long accepted) {
        restore(BasicMachineEnergy.add(stored, budget, size, accepted));
    }

    @Override
    public long needed() {
        return capacity() - stored;
    }

    @Override
    public boolean canGenerate(long energy) {
        return !sending() && needed() > 0 && energy > 0 && energy <= limit - stored;
    }

    @Override
    public boolean generate(long energy) {
        return canGenerate(energy) && insert(energy, false) == energy;
    }

    @Override
    public long packetSize() {
        return output == null ? 0 : Math.abs(output.packet);
    }

    public boolean hasPacket() {
        return output != null && stored >= packetSize();
    }

    public EnergyConversionMeter meter() {
        if (output == null) throw new IllegalStateException("No fixed packet output");
        return output.meter;
    }

    /** Push once at the rated amperage. A receiver cannot spend the same offer through another view. */
    public long emit(long tick) {
        if (!hasPacket()) return 0;
        return dispatchPackets(packetSize(), output.packet, output.amperes, tick, output.meter, output.outlet);
    }

    /** Reserve input cost, which may differ from the output voltage. Each receipt counts packets. */
    public long dispatchPackets(
            long packetCost, long size, long maximum, long tick, EnergyConversionMeter meter, Outlet outlet) {
        if (packetCost <= 0 || maximum <= 0) return 0;
        long offered = Math.min(maximum, available() / packetCost);
        try (var payment = reserve(offered * packetCost)) {
            if (payment == null) return 0;
            outlet.send(size, offered, packets -> {
                long accepted = Math.min(packets, (reserved - payment.cost) / packetCost);
                if (accepted <= 0) return;
                payment.debit(accepted * packetCost);
                meter.output(tick, size, accepted);
            });
            return payment.cost / packetCost;
        }
    }

    /**
     * Keep the pre-delivery reading observable, but reserve the offer against nested transfers.
     * The outlet returns the cost in units, not packets. A detached owner still owes that cost.
     */
    public long dispatch(long limit, LongUnaryOperator outlet) {
        return dispatch(limit, outlet, LongUnaryOperator.identity());
    }

    public long dispatch(long limit, Delivery outlet) {
        try (var payment = reserve(limit)) {
            if (payment == null) return 0;
            outlet.send(reserved, payment::debit);
            return payment.cost;
        }
    }

    /** A converter can receive a different output quantity than it owes in input units. */
    public long dispatch(long limit, LongUnaryOperator outlet, LongUnaryOperator inputCost) {
        try (var payment = reserve(limit)) {
            if (payment == null) return 0;
            long receipt = outlet.applyAsLong(reserved);
            payment.debit(inputCost.applyAsLong(receipt));
            return receipt;
        }
    }

    @Nullable
    private Payment reserve(long limit) {
        if (sending() || limit <= 0 || stored == 0 || !context.canMutate() || !context.revalidate()) return null;
        reserved = Math.min(stored, limit);
        return new Payment();
    }

    /** Settle confirmed transfers on every exit, without masking an earlier receiver failure. */
    private final class Payment implements AutoCloseable {
        private long cost;

        void debit(long amount) {
            if (amount < 0 || amount > reserved - cost)
                throw new IllegalStateException("Invalid energy cost: " + amount);
            cost += amount;
        }

        @Override
        public void close() {
            stored -= cost;
            reserved = 0;
            if (context.revalidate() && cost > 0) context.changed(Change.SAVE);
        }
    }
}

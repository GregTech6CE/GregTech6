package gregtech.engine.machine;

import gregtech.api.platform.machine.Change;
import gregtech.api.platform.machine.PartContext;
import gregtech.api.platform.machine.StateReader;
import gregtech.api.platform.machine.StateWriter;
import gregtech.api.platform.machine.StoredPart;
import gregtech.engine.energy.EnergyConversionMeter;
import java.util.Objects;

/** Fixed-size GT packet output. Only a receiver's actual receipt spends the buffer. */
public final class GeneratedEnergy implements StoredPart {
    @FunctionalInterface
    public interface Outlet {
        /** Routes through the real emitting block entity and returns a packet count, not energy. */
        long send(long signedSize, long packets);
    }

    private final PartContext context;
    private final long packet, cost, refillTarget;
    private final int amperes;
    private final Outlet outlet;
    private final EnergyConversionMeter meter = new EnergyConversionMeter();
    private long stored;
    private boolean sending;

    public GeneratedEnergy(PartContext context, long packet, int amperes, int reservePackets, Outlet outlet) {
        if (packet == 0 || packet == Long.MIN_VALUE || amperes <= 0 || reservePackets <= 0)
            throw new IllegalArgumentException("Invalid generator packet or count");
        this.context = Objects.requireNonNull(context);
        this.packet = packet;
        this.cost = Math.abs(packet);
        this.refillTarget = Math.multiplyExact(cost, reservePackets);
        this.amperes = amperes;
        this.outlet = Objects.requireNonNull(outlet);
    }

    public EnergyConversionMeter meter() {
        return meter;
    }

    public long stored() {
        return stored;
    }

    public boolean hasPacket() {
        return stored >= cost;
    }

    public long capacity() {
        return Math.max(refillTarget, stored);
    }

    public long needed() {
        return Math.max(0, refillTarget - stored);
    }

    /** The refill target is a threshold, not a hard cap. Never truncate a whole fuel charge. */
    public boolean generate(long energy) {
        if (sending || needed() == 0 || energy <= 0 || energy > Long.MAX_VALUE - stored || !context.canMutate())
            return false;
        stored += energy;
        context.changed(Change.SAVE);
        return true;
    }

    /** One push, at most the rated amperage. The host selects when to push. */
    public long emit(long tick) {
        if (sending || !hasPacket() || !context.canMutate()) return 0;
        long offered = Math.min(amperes, stored / cost);
        sending = true;
        try {
            long accepted = Math.min(offered, outlet.send(packet, offered));
            if (accepted <= 0) return 0;
            // The receiver may have already detached us. Settle its receipt locally even then.
            stored -= cost * accepted;
            meter.output(tick, packet, accepted);
            context.changed(Change.SAVE);
            return accepted;
        } finally {
            sending = false;
        }
    }

    /** Hosts with an existing flat save format map their energy field here instead of saving twice. */
    public void restore(long energy) {
        if (sending) throw new IllegalStateException("Cannot replace energy during emission");
        stored = Math.max(0, energy);
    }

    @Override
    public void save(StateWriter out) {
        out.putLong("energy", stored);
    }

    @Override
    public void load(StateReader in) {
        restore(in.boundedLong("energy", 0, Long.MAX_VALUE, 0));
    }
}

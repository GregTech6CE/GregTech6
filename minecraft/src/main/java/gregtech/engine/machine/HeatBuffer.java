package gregtech.engine.machine;

import gregtech.engine.machine.runtime.Change;
import gregtech.engine.machine.runtime.PartContext;

/**
 * Nonnegative HU with signed transfers. A boiler's rated limit triggers a hazard in its own
 * step, not an admission cap. Only the numeric bound limits positive transfers here.
 */
public final class HeatBuffer {
    private final PartContext context;
    private long stored;

    public HeatBuffer(PartContext context) {
        this.context = context;
    }

    public long stored() {
        return stored;
    }

    public void restore(long amount) {
        stored = Math.max(0, amount);
    }

    public long insert(long signedHU, boolean simulate) {
        if (signedHU == 0 || signedHU == Long.MIN_VALUE) return 0;
        if (simulate) {
            if (!context.canRead()
                    && (context.owner().getLevel() != null || context.owner().isRemoved())) return 0;
        } else if (!context.canMutate() || !context.revalidate()) return 0;
        long accepted = signedHU < 0 ? Math.max(-stored, signedHU) : Math.min(signedHU, Long.MAX_VALUE - stored);
        if (!simulate && accepted != 0) {
            stored += accepted;
            context.changed(Change.SAVE);
        }
        return accepted;
    }

    public long extract(long signedHU, boolean simulate) {
        return signedHU == Long.MIN_VALUE ? 0 : -insert(-signedHU, simulate);
    }
}

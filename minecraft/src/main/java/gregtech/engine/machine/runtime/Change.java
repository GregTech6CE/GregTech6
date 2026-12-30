package gregtech.engine.machine.runtime;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** Independent host notifications. Only {@link #INVENTORY} implies another flag. */
public enum Change {
    /** Mark persistent state dirty without notifying neighbours. */
    SAVE,
    /** Inventory and comparator update; also includes {@link #SAVE}. */
    INVENTORY,
    /** Update clients tracking the block. */
    TRACKING;

    final int bit = 1 << ordinal();

    // Three flags, eight immutable snapshots shared across all hosts and reentrant flushes.
    private static final List<Set<Change>> BATCHES = batches();

    static Set<Change> batch(int mask) {
        return BATCHES.get(mask);
    }

    private static List<Set<Change>> batches() {
        var flags = values();
        var batches = new ArrayList<Set<Change>>(1 << flags.length);
        for (int mask = 0; mask < 1 << flags.length; mask++) {
            var batch = EnumSet.noneOf(Change.class);
            for (var flag : flags) if ((mask & flag.bit) != 0) batch.add(flag);
            batches.add(Set.copyOf(batch));
        }
        return List.copyOf(batches);
    }
}

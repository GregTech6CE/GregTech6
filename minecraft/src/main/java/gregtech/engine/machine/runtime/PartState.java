package gregtech.engine.machine.runtime;

import com.mojang.logging.LogUtils;
import gregtech.api.platform.machine.MachineStates;
import gregtech.api.platform.machine.StateReader;
import gregtech.api.platform.machine.StateWriter;
import gregtech.api.platform.machine.StoredPart;
import gregtech.api.platform.machine.TrackedPart;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import org.slf4j.Logger;

/** World state and client projections deliberately have disjoint roots and readers. */
final class PartState {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String ROOT = "gt.machine";
    private static final String TRACKING = "gt.tracking";
    private static final int VERSION = 1;

    private final PartTable table;
    private final Map<String, StoredPart> stored;
    private final Map<String, TrackedPart> tracked;

    @Nullable
    private final StoredPart body;

    @Nullable
    private StateReader rejected;

    private boolean initialized;

    PartState(PartTable table, @Nullable StoredPart body) {
        this.table = table;
        this.body = body;
        stored = table.roles(StoredPart.class);
        tracked = table.roles(TrackedPart.class);
    }

    boolean quarantined() {
        return rejected != null;
    }

    void save(StateWriter out) {
        if (rejected != null) {
            out.copyFrom(ROOT, rejected);
            return;
        }
        StateWriter machine = out.child(ROOT);
        machine.putInt("version", VERSION);
        StateWriter parts = machine.child("parts");
        stored.forEach((id, part) -> {
            StateWriter entry = parts.child(id);
            entry.putInt("version", VERSION);
            part.save(entry.child("data"));
        });
        if (body != null) body.save(machine.child("body"));
    }

    void acceptDefaults() {
        initialized = true;
    }

    boolean load(StateReader in) {
        // Only re-reads need a snapshot. A failed first load must not replace unknown data with defaults.
        StateReader previous = null;
        if (initialized && !quarantined()) {
            CompoundTag snapshot = new CompoundTag();
            save(MachineStates.writer(snapshot));
            previous = MachineStates.reader(snapshot);
        }
        try {
            if (quarantined() && !in.contains(ROOT))
                throw new IllegalArgumentException("Recovery requires an explicit machine snapshot");
            decode(in);
            initialized = true;
            rejected = null;
            return true;
        } catch (RuntimeException failure) {
            if (previous != null) {
                try {
                    decode(previous);
                    LOGGER.error("Rejected machine reload for {}; restored previous state", table.host(), failure);
                    return false;
                } catch (RuntimeException rollback) {
                    if (failure != rollback) failure.addSuppressed(rollback);
                }
            }
            if (rejected == null) {
                CompoundTag raw = new CompoundTag();
                MachineStates.writer(raw).copyFrom(ROOT, previous == null ? in : previous);
                rejected = MachineStates.reader(raw);
            }
            LOGGER.error("Quarantined unreadable machine state for {}", table.host(), failure);
            return false;
        }
    }

    private void decode(StateReader in) {
        StateReader machine = in.child(ROOT);
        if (in.contains(ROOT)) {
            checkVersion(ROOT, machine);
            if (!machine.contains("parts")) throw new IllegalArgumentException("Missing machine parts");
        }
        StateReader parts = machine.child("parts");
        StateReader fields = machine.child("body");
        if (body == null && !fields.keys().isEmpty()) throw new IllegalArgumentException("Unexpected machine body");
        for (String id : parts.keys()) {
            if (!stored.containsKey(id)) throw new IllegalArgumentException("Unknown stored part " + id);
            StateReader entry = parts.child(id);
            checkVersion(id, entry);
            if (!entry.contains("data")) throw new IllegalArgumentException("Missing data for " + id);
            entry.child("data");
        }
        stored.forEach((id, part) -> {
            try {
                part.load(parts.child(id).child("data"));
            } catch (RuntimeException failure) {
                throw new IllegalArgumentException("Could not load " + id, failure);
            }
        });
        if (body != null) body.load(fields);
    }

    private static void checkVersion(String id, StateReader in) {
        int version = in.getInt("version", -1);
        if (version != VERSION) throw new IllegalArgumentException("Unsupported version " + version + " for " + id);
    }

    void writeTracking(StateWriter out) {
        if (quarantined() || tracked.isEmpty()) return;
        StateWriter updates = out.child(TRACKING);
        tracked.forEach((id, part) -> part.writeTracking(updates.child(id)));
    }

    void readTracking(StateReader in) {
        if (quarantined() || !in.contains(TRACKING)) return;
        StateReader updates = in.child(TRACKING);
        tracked.forEach((id, part) -> {
            if (updates.contains(id)) part.readTracking(updates.child(id));
        });
    }
}

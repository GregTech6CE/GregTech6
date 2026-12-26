package gregtech.engine.machine.runtime;

import com.mojang.logging.LogUtils;
import gregtech.api.platform.machine.MachineStates;
import gregtech.api.platform.machine.StateReader;
import gregtech.api.platform.machine.StateWriter;
import gregtech.api.platform.machine.StoredPart;
import gregtech.api.platform.machine.TrackedPart;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import org.slf4j.Logger;

/** World state and client projections deliberately have disjoint roots and readers. */
final class PartState {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String ROOT = "gt.machine";
    private static final String TRACKING = "gt.tracking";
    private static final int VERSION = 1;
    private static final Set<String> ROOT_FIELDS = Set.of("version", "parts", "body", "bodyVersion");
    private static final Set<String> ENTRY_FIELDS = Set.of("version", "data");

    private final PartTable table;
    private final Map<String, Section> stored = new LinkedHashMap<>();
    private final Map<String, TrackedPart> tracked;

    @Nullable
    private final Section body;

    @Nullable
    private StateReader rejected;

    private boolean initialized;

    PartState(PartTable table, @Nullable StoredPart body) {
        this.table = table;
        table.roles(StoredPart.class).forEach((id, part) -> stored.put(id, section(id, part)));
        this.body = body == null ? null : section("body", body);
        tracked = table.roles(TrackedPart.class);
    }

    private Section section(String id, StoredPart part) {
        int version = part.storageVersion();
        if (version < 1) throw new IllegalStateException(table.host() + ": invalid version " + version + " for " + id);
        return new Section(id, part, version);
    }

    private record Section(String id, StoredPart part, int version) {
        Restore prepare(StateReader data, int source) {
            if (source < 1 || source > version)
                throw new IllegalArgumentException("Unsupported version " + source + " for " + id);
            for (int step = source; step < version; step++) {
                var next = new CompoundTag();
                try {
                    part.migrate(step, data, MachineStates.writer(next, data.lookup()));
                } catch (RuntimeException failure) {
                    throw new IllegalArgumentException("Could not migrate " + id + " from version " + step, failure);
                }
                data = MachineStates.reader(next, data.lookup());
            }
            return new Restore(this, data);
        }
    }

    private record Restore(Section section, StateReader data) {
        void apply() {
            try {
                section.part.load(data);
            } catch (RuntimeException failure) {
                throw new IllegalArgumentException("Could not load " + section.id, failure);
            }
        }
    }

    boolean quarantined() {
        return rejected != null;
    }

    void save(StateWriter out) {
        // Never replace a complete tree with half a snapshot if a later writer fails.
        out.copyFrom(ROOT, rejected == null ? snapshot(out.lookup()) : rejected);
    }

    private StateReader snapshot(@Nullable HolderLookup.Provider lookup) {
        var tag = new CompoundTag();
        StateWriter machine = MachineStates.writer(tag, lookup).child(ROOT);
        machine.putInt("version", VERSION);
        StateWriter parts = machine.child("parts");
        stored.forEach((id, section) -> {
            StateWriter entry = parts.child(id);
            entry.putInt("version", section.version);
            section.part.save(entry.child("data"));
        });
        if (body != null) {
            if (body.version != 1) machine.putInt("bodyVersion", body.version);
            body.part.save(machine.child("body"));
        }
        return MachineStates.reader(tag, lookup);
    }

    void acceptDefaults() {
        initialized = true;
    }

    boolean load(StateReader in) {
        // A miswired update packet is not a new machine with missing optional fields.
        if (!in.contains(ROOT) && in.contains(TRACKING))
            throw new IllegalArgumentException("Use readTracking for a machine tracking update");
        // Schema and migration failures cannot have mutated any part. Do not run load callbacks
        // (even for rollback) until every section has passed this stage.
        List<Restore> plan;
        try {
            if (quarantined() && !in.contains(ROOT))
                throw new IllegalArgumentException("Recovery requires an explicit machine snapshot");
            plan = prepare(in);
        } catch (RuntimeException failure) {
            if (initialized && !quarantined()) {
                LOGGER.error("Rejected machine reload for {}; state unchanged", table.host(), failure);
                return false;
            }
            return quarantine(in, failure);
        }

        StateReader previous = initialized && !quarantined() ? snapshot(in.lookup()) : null;
        try {
            plan.forEach(Restore::apply);
            initialized = true;
            rejected = null;
            return true;
        } catch (RuntimeException failure) {
            if (previous != null) {
                try {
                    prepare(previous).forEach(Restore::apply);
                    LOGGER.error("Rejected machine reload for {}; restored previous state", table.host(), failure);
                    return false;
                } catch (RuntimeException rollback) {
                    failure.addSuppressed(rollback);
                }
            }
            return quarantine(previous == null ? in : previous, failure);
        }
    }

    private boolean quarantine(StateReader source, RuntimeException failure) {
        if (rejected == null) {
            CompoundTag raw = new CompoundTag();
            MachineStates.writer(raw).copyFrom(ROOT, source);
            rejected = MachineStates.reader(raw);
        }
        LOGGER.error("Quarantined unreadable machine state for {}", table.host(), failure);
        return false;
    }

    private List<Restore> prepare(StateReader in) {
        StateReader machine = in.child(ROOT);
        if (in.contains(ROOT)) {
            int version = machine.getInt("version", -1);
            if (version != VERSION) throw new IllegalArgumentException("Unsupported machine version " + version);
            if (!machine.contains("parts") || !ROOT_FIELDS.containsAll(machine.keys()))
                throw new IllegalArgumentException("Invalid machine fields: " + machine.keys());
        }
        StateReader parts = machine.child("parts");
        StateReader fields = machine.child("body");
        if (body == null && !fields.keys().isEmpty()) throw new IllegalArgumentException("Unexpected machine body");
        if (machine.contains("bodyVersion") && (body == null || !machine.contains("body")))
            throw new IllegalArgumentException("Unexpected machine body version");
        for (String id : parts.keys()) {
            if (!stored.containsKey(id)) throw new IllegalArgumentException("Unknown stored part " + id);
        }
        var plan = new ArrayList<Restore>(stored.size() + 1);
        stored.forEach((id, section) -> {
            StateReader entry = parts.child(id);
            if (parts.contains(id) && !ENTRY_FIELDS.equals(entry.keys()))
                throw new IllegalArgumentException("Invalid fields for " + id + ": " + entry.keys());
            plan.add(section.prepare(entry.child("data"), entry.getInt("version", section.version)));
        });
        if (body != null) {
            int source = machine.contains("body") ? machine.getInt("bodyVersion", 1) : body.version;
            plan.add(body.prepare(fields, source));
        }
        return plan;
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

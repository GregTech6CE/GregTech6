package gregtech.engine.machine.runtime;

import gregtech.api.platform.machine.Change;
import gregtech.api.platform.machine.DetachReason;
import gregtech.api.platform.machine.MachineEffects;
import gregtech.api.platform.machine.MachineMigration;
import gregtech.api.platform.machine.MachineParts;
import gregtech.api.platform.machine.MachineRuntime;
import gregtech.api.platform.machine.PartContext;
import gregtech.api.platform.machine.PortKey;
import gregtech.api.platform.machine.ServerStep;
import gregtech.api.platform.machine.StateReader;
import gregtech.api.platform.machine.StateWriter;
import gregtech.api.platform.machine.StoredPart;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Per-entity runtime. Only the host chooses which parts run, and in what order. */
public final class DefaultMachineRuntime implements MachineRuntime {
    private enum Phase {
        ASSEMBLY,
        DETACHED,
        ACTIVE,
        REMOVED
    }

    private final BlockEntity owner;
    private final MachineEffects effects;
    private final Context context = new Context();
    private final PartTable parts = new PartTable(context);
    private final EnumSet<Change> pending = EnumSet.noneOf(Change.class);
    private Phase phase = Phase.ASSEMBLY;

    @Nullable
    private PartState state;

    @Nullable
    private Level attached;

    private boolean initialized;
    private boolean batching, flushing, notifying, stateIo;

    public DefaultMachineRuntime(BlockEntity owner, MachineEffects effects) {
        this.owner = Objects.requireNonNull(owner, "owner");
        this.effects = Objects.requireNonNull(effects, "effects");
    }

    @Override
    public MachineParts parts() {
        return parts;
    }

    @Override
    public PartContext context() {
        return context;
    }

    @Override
    public void seal() {
        seal(List.of());
    }

    @Override
    public void seal(List<MachineMigration> migrations) {
        if (phase != Phase.ASSEMBLY) return;
        var sections = parts.seal();
        StoredPart body = owner instanceof StoredPart stored ? stored : null;
        if (body != null || !sections.isEmpty() || !migrations.isEmpty())
            state = new PartState(parts, sections, body, migrations);
        phase = Phase.DETACHED;
    }

    // An SDK host without sections may still explicitly read or write an empty, versioned root.
    private PartState storage() {
        if (state == null) state = new PartState(parts, Map.of(), null, List.of());
        return state;
    }

    private void requireSealed() {
        if (phase == Phase.ASSEMBLY) throw new IllegalStateException(parts.host() + " is not sealed");
    }

    private void requireAttachedThread() {
        if (attached instanceof ServerLevel server && !server.getServer().isSameThread())
            throw new IllegalStateException(parts.host() + " requires the server thread");
    }

    private boolean current(@Nullable Level level) {
        if (level instanceof ServerLevel server && !server.getServer().isSameThread()) return false;
        if (level == null || owner.getLevel() != level || owner.isRemoved()) return false;
        var pos = owner.getBlockPos();
        return level.hasChunkAt(pos) && level.getBlockEntity(pos) == owner;
    }

    private boolean live() {
        return phase == Phase.ACTIVE && !stateIo && current(attached);
    }

    private boolean busy() {
        return batching || flushing || notifying || stateIo;
    }

    @Override
    public void attach() {
        requireSealed();
        if (phase != Phase.DETACHED || busy() || isQuarantined()) return;
        Level level = owner.getLevel();
        if (!current(level)) return;

        attached = level;
        phase = Phase.ACTIVE;
        try {
            notifyPorts(false);
            if (phase == Phase.ACTIVE) {
                if (current(level)) initialized = true;
                else detach(DetachReason.UNLOAD);
            }
        } catch (RuntimeException | Error failure) {
            withdrawAfterFailure(failure);
            throw failure;
        }
    }

    private void withdrawAfterFailure(Throwable failure) {
        try {
            detach(DetachReason.UNLOAD);
        } catch (RuntimeException | Error cleanup) {
            if (failure != cleanup) failure.addSuppressed(cleanup);
        }
    }

    @Override
    public void detach(DetachReason reason) {
        requireSealed();
        requireAttachedThread();
        Objects.requireNonNull(reason, "reason");
        if (phase == Phase.REMOVED) return;
        // Native invalidation can synchronously query, unload or permanently remove this host.
        boolean wasActive = phase == Phase.ACTIVE;
        phase = reason == DetachReason.REMOVE ? Phase.REMOVED : Phase.DETACHED;
        attached = null;
        pending.clear();
        if (wasActive) notifyPorts(false);
    }

    @Override
    @Nullable
    public <A> A port(PortKey<A> key, @Nullable Direction face) {
        return parts.port(key, face);
    }

    @Override
    public void serverTick(ServerLevel level, ServerStep step) {
        if (busy()) throw new IllegalStateException(parts.host() + " reentrant server tick");
        if (attached != level || !live()) return;
        runBatch(level, step);
    }

    private void runBatch(ServerLevel level, ServerStep step) {
        batching = true;
        Throwable failure = null;
        try {
            step.run(level);
        } catch (RuntimeException | Error cause) {
            failure = cause;
            throw cause;
        } finally {
            batching = false;
            try {
                flush(false);
            } catch (RuntimeException | Error notification) {
                if (failure == null) throw notification;
                if (failure != notification) failure.addSuppressed(notification);
            }
        }
    }

    private void notifyPorts(boolean reloaded) {
        // Native listeners may query the new routes, change them again or unload the host.
        boolean outer = notifying;
        notifying = true;
        try {
            effects.invalidatePorts();
            if (reloaded && context.canMutate()) effects.afterReload();
        } finally {
            notifying = outer;
        }
    }

    private void flush(boolean justValidated) {
        if (pending.isEmpty()) return;
        flushing = true;
        try {
            // Only an immediate change is already checked. Each listener can replace the host.
            while (!pending.isEmpty() && (justValidated || context.canMutate())) {
                justValidated = false;
                Set<Change> batch = Set.copyOf(pending);
                pending.clear();
                effects.flushChanges(batch);
            }
        } finally {
            pending.clear();
            flushing = false;
        }
    }

    private final class Context implements PartContext {
        @Override
        public BlockEntity owner() {
            return owner;
        }

        @Override
        public boolean canRead() {
            return live();
        }

        @Override
        public boolean canMutate() {
            return attached instanceof ServerLevel && live();
        }

        @Override
        public void batch(Runnable action) {
            if (!(attached instanceof ServerLevel level) || !live()) return;
            if (batching || flushing) action.run();
            else runBatch(level, ignored -> action.run());
        }

        @Override
        public void changed(Change change) {
            if (pending.contains(change) || !canMutate()) return;
            pending.add(change);
            if (change == Change.INVENTORY) pending.add(Change.SAVE);
            if (!batching && !flushing) flush(true);
        }

        @Override
        public void invalidatePorts() {
            if (canMutate()) notifyPorts(false);
        }
    }

    @Override
    public boolean isQuarantined() {
        return state != null && state.quarantined();
    }

    private void beginStateIo() {
        requireSealed();
        requireAttachedThread();
        if (stateIo) throw new IllegalStateException(parts.host() + " reentrant state I/O");
        stateIo = true;
    }

    private void beginLoad() {
        if (busy() || (phase != Phase.DETACHED && !live()))
            throw new IllegalStateException(parts.host() + " cannot load during " + phase);
        beginStateIo();
    }

    /** Legacy codecs retain their flat keys but close the same held views as SDK loads. */
    public void loadFlat(Runnable read) {
        beginLoad();
        try {
            read.run();
        } finally {
            stateIo = false;
        }
        publishLoad(false);
    }

    public boolean inStateIo() {
        return stateIo;
    }

    @Override
    public void save(StateWriter out) {
        beginStateIo();
        try {
            storage().save(out);
        } finally {
            stateIo = false;
        }
    }

    @Override
    public void load(StateReader in) {
        loadWithResult(in);
    }

    @Override
    public LoadResult loadWithResult(StateReader in) {
        beginLoad();
        boolean applied;
        try {
            applied = storage().load(in, initialized);
            if (applied) initialized = true;
        } finally {
            stateIo = false;
        }
        if (isQuarantined()) {
            detach(DetachReason.UNLOAD);
            return LoadResult.QUARANTINED;
        }
        if (!applied) return LoadResult.REJECTED;
        publishLoad(true);
        return LoadResult.APPLIED;
    }

    private void publishLoad(boolean components) {
        // The state is already visible to synchronous listeners. Revoking access is safe; rollback is not.
        try {
            if (components ? live() : context.canMutate()) notifyPorts(components);
        } catch (RuntimeException | Error failure) {
            withdrawAfterFailure(failure);
            if (failure instanceof RuntimeException cause) throw new ReloadNotificationException(cause);
            throw failure;
        }
    }

    @Override
    public void writeTracking(StateWriter out) {
        beginStateIo();
        try {
            storage().writeTracking(out);
        } finally {
            stateIo = false;
        }
    }

    @Override
    public void readTracking(StateReader in) {
        beginStateIo();
        try {
            if (attached instanceof ServerLevel || owner.getLevel() instanceof ServerLevel)
                throw new IllegalStateException("Cannot apply tracking on server");
            if (phase != Phase.REMOVED && state != null) state.readTracking(in);
        } finally {
            stateIo = false;
        }
    }
}

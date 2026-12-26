package gregtech.engine.machine.runtime;

import gregtech.api.platform.machine.Change;
import gregtech.api.platform.machine.DetachReason;
import gregtech.api.platform.machine.LinkedPart;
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
        ATTACHING,
        ACTIVE,
        DETACHING,
        REMOVED
    }

    private final BlockEntity owner;
    private final MachineEffects effects;
    private final Context context = new Context();
    private final PartTable parts = new PartTable(context);
    private final EnumSet<Change> pending = EnumSet.noneOf(Change.class);
    private Phase phase = Phase.ASSEMBLY;
    private List<Map.Entry<String, LinkedPart>> links;
    private PartState state;

    @Nullable
    private Level attached;

    @Nullable
    private DetachReason closing;

    private int linked;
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
        parts.seal();
        links = List.copyOf(parts.roles(LinkedPart.class).entrySet());
        state = new PartState(parts, owner instanceof StoredPart body ? body : null, migrations);
        phase = Phase.DETACHED;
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
        if (phase != Phase.DETACHED || busy() || state.quarantined()) return;
        Level level = owner.getLevel();
        if (!current(level)) return;

        phase = Phase.ATTACHING;
        attached = level;
        try {
            while (linked < links.size()) {
                var entry = links.get(linked);
                try {
                    entry.getValue().attach();
                } catch (RuntimeException failure) {
                    throw new IllegalStateException(parts.host() + " attaching " + entry.getKey(), failure);
                }
                linked++;
                if (closing != null || !current(level)) {
                    close();
                    return;
                }
            }
            phase = Phase.ACTIVE;
            notifyPorts(false);
            if (phase == Phase.ACTIVE) {
                if (current(level)) state.acceptDefaults();
                else close();
            }
        } catch (RuntimeException | Error failure) {
            if (phase == Phase.ATTACHING || phase == Phase.ACTIVE) {
                try {
                    close();
                } catch (RuntimeException | Error cleanup) {
                    if (failure != cleanup) failure.addSuppressed(cleanup);
                }
            }
            throw failure;
        }
    }

    @Override
    public void detach(DetachReason reason) {
        requireSealed();
        requireAttachedThread();
        Objects.requireNonNull(reason, "reason");
        if (phase == Phase.REMOVED) return;
        if (phase == Phase.DETACHED) {
            if (reason == DetachReason.REMOVE) phase = Phase.REMOVED;
            return;
        }
        // A link may cause removal synchronously. Finish that callback before unwinding the stack.
        if (closing != DetachReason.REMOVE) closing = reason;
        if (phase == Phase.ACTIVE) close();
    }

    private void close() {
        boolean wasActive = phase == Phase.ACTIVE;
        phase = Phase.DETACHING;
        if (closing == null) closing = DetachReason.UNLOAD;
        attached = null;
        pending.clear();
        Throwable failure = null;
        try {
            if (wasActive) {
                try {
                    effects.invalidatePorts();
                } catch (RuntimeException | Error invalidation) {
                    failure = invalidation;
                }
            }
            while (linked > 0) {
                var entry = links.get(--linked);
                try {
                    entry.getValue().detach(closing);
                } catch (RuntimeException | Error cause) {
                    var error = new IllegalStateException(parts.host() + " detaching " + entry.getKey(), cause);
                    if (failure == null) failure = error;
                    else failure.addSuppressed(error);
                }
            }
        } finally {
            phase = closing == DetachReason.REMOVE ? Phase.REMOVED : Phase.DETACHED;
            closing = null;
        }
        if (failure instanceof Error error) throw error;
        if (failure instanceof RuntimeException exception) throw exception;
    }

    @Override
    @Nullable
    public <A> A port(PortKey<A> key, @Nullable Direction face) {
        A view = parts.port(key, face, live());
        return view != null && live() ? view : null;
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
                flush();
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

    private void flush() {
        if (pending.isEmpty()) return;
        flushing = true;
        try {
            while (!pending.isEmpty() && context.canMutate()) {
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
            if (!canMutate()) return;
            pending.add(change);
            if (change == Change.INVENTORY) pending.add(Change.SAVE);
            if (!batching && !flushing) flush();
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

    @Override
    public void save(StateWriter out) {
        beginStateIo();
        try {
            state.save(out);
        } finally {
            stateIo = false;
        }
    }

    @Override
    public void load(StateReader in) {
        if (busy() || (phase != Phase.DETACHED && !live()))
            throw new IllegalStateException(parts.host() + " cannot load during " + phase);
        boolean applied;
        beginStateIo();
        try {
            applied = state.load(in);
        } finally {
            stateIo = false;
        }
        if (state.quarantined()) detach(DetachReason.UNLOAD);
        else if (applied && live()) notifyPorts(true);
    }

    @Override
    public void writeTracking(StateWriter out) {
        beginStateIo();
        try {
            state.writeTracking(out);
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
            if (phase != Phase.REMOVED) state.readTracking(in);
        } finally {
            stateIo = false;
        }
    }
}

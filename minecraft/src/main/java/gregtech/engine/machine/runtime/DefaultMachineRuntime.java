package gregtech.engine.machine.runtime;

import gregtech.api.platform.machine.Change;
import gregtech.api.platform.machine.DetachReason;
import gregtech.api.platform.machine.LinkedPart;
import gregtech.api.platform.machine.MachineEffects;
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
    private boolean ticking, flushing, restoring;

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
        if (phase != Phase.ASSEMBLY) return;
        parts.seal();
        links = List.copyOf(parts.roles(LinkedPart.class).entrySet());
        state = new PartState(parts, owner instanceof StoredPart body ? body : null);
        phase = Phase.DETACHED;
    }

    private void requireSealed() {
        if (phase == Phase.ASSEMBLY) throw new IllegalStateException(parts.host() + " is not sealed");
    }

    private boolean current(@Nullable Level level) {
        if (level == null || owner.getLevel() != level || owner.isRemoved()) return false;
        if (level instanceof ServerLevel server && !server.getServer().isSameThread()) return false;
        var pos = owner.getBlockPos();
        return level.hasChunkAt(pos) && level.getBlockEntity(pos) == owner;
    }

    private boolean live() {
        return phase == Phase.ACTIVE && !restoring && current(attached);
    }

    @Override
    public void attach() {
        requireSealed();
        if (phase != Phase.DETACHED || restoring || state.quarantined()) return;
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
            state.acceptDefaults();
            phase = Phase.ACTIVE;
            effects.invalidatePorts();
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
        if (ticking || flushing) throw new IllegalStateException(parts.host() + " reentrant server tick");
        if (attached != level || !live()) return;
        ticking = true;
        Throwable failure = null;
        try {
            step.run(level);
        } catch (RuntimeException | Error cause) {
            failure = cause;
            throw cause;
        } finally {
            ticking = false;
            try {
                flush();
            } catch (RuntimeException | Error notification) {
                if (failure == null) throw notification;
                if (failure != notification) failure.addSuppressed(notification);
            }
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
        public boolean canMutate() {
            return attached instanceof ServerLevel && live();
        }

        @Override
        public void changed(Change change) {
            if (!canMutate()) return;
            pending.add(change);
            if (change == Change.INVENTORY) pending.add(Change.SAVE);
            if (!ticking && !flushing) flush();
        }

        @Override
        public void invalidatePorts() {
            if (canMutate()) effects.invalidatePorts();
        }
    }

    @Override
    public boolean isQuarantined() {
        return state != null && state.quarantined();
    }

    @Override
    public void save(StateWriter out) {
        requireSealed();
        if (restoring) throw new IllegalStateException(parts.host() + " save during restoration");
        state.save(out);
    }

    @Override
    public void load(StateReader in) {
        requireSealed();
        if (restoring || ticking || flushing || (phase != Phase.DETACHED && phase != Phase.ACTIVE))
            throw new IllegalStateException(parts.host() + " cannot load during " + phase);
        boolean applied;
        restoring = true;
        try {
            applied = state.load(in);
        } finally {
            restoring = false;
        }
        if (state.quarantined()) detach(DetachReason.UNLOAD);
        else if (applied && live()) effects.invalidatePorts();
    }

    @Override
    public void writeTracking(StateWriter out) {
        requireSealed();
        if (!restoring) state.writeTracking(out);
    }

    @Override
    public void readTracking(StateReader in) {
        requireSealed();
        if (owner.getLevel() instanceof ServerLevel) throw new IllegalStateException("Cannot apply tracking on server");
        if (!restoring && phase != Phase.REMOVED) state.readTracking(in);
    }
}

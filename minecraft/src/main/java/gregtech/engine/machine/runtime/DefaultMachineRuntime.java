package gregtech.engine.machine.runtime;

import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Per-entity runtime. Only the host chooses which parts run, and in what order. */
public final class DefaultMachineRuntime {
    private enum Phase {
        ASSEMBLY,
        DETACHED,
        ACTIVE,
        REMOVED
    }

    private final BlockEntity owner;
    private final MachineEffects effects;
    private final Context context = new Context();
    private final EnumSet<Change> pending = EnumSet.noneOf(Change.class);
    private Phase phase = Phase.ASSEMBLY;

    @Nullable
    private Level attached;

    private boolean batching, flushing, notifying, stateIo;

    public DefaultMachineRuntime(BlockEntity owner, MachineEffects effects) {
        this.owner = Objects.requireNonNull(owner, "owner");
        this.effects = Objects.requireNonNull(effects, "effects");
    }

    public PartContext context() {
        return context;
    }

    public void seal() {
        if (phase == Phase.ASSEMBLY) phase = Phase.DETACHED;
    }

    public <A> SidedPort<A> bindPort(@Nullable SidedPort<A> previous, SidedPort<A> route) {
        if (phase != Phase.ASSEMBLY || previous != null)
            throw new IllegalStateException(host() + " cannot override a bound or sealed port");
        return Objects.requireNonNull(route);
    }

    private String host() {
        return owner.getClass().getName() + " at " + owner.getBlockPos();
    }

    private void requireSealed() {
        if (phase == Phase.ASSEMBLY) throw new IllegalStateException(host() + " is not sealed");
    }

    private void requireAttachedThread() {
        if (attached instanceof ServerLevel server && !server.getServer().isSameThread())
            throw new IllegalStateException(host() + " requires the server thread");
    }

    private boolean accessible(@Nullable Level level) {
        return level != null
                && owner.getLevel() == level
                && !owner.isRemoved()
                && (!(level instanceof ServerLevel server) || server.getServer().isSameThread());
    }

    private boolean live() {
        return phase == Phase.ACTIVE && !stateIo && accessible(attached);
    }

    private boolean present(Level level) {
        var pos = owner.getBlockPos();
        return level.hasChunkAt(pos) && level.getBlockEntity(pos) == owner;
    }

    /** An identity mismatch revokes previously issued handles, not just this operation. */
    private boolean revalidate() {
        if (!live()) return false;
        var pos = owner.getBlockPos();
        if (!attached.hasChunkAt(pos)) detach(DetachReason.UNLOAD);
        else if (attached.getBlockEntity(pos) != owner) detach(DetachReason.REMOVE);
        return live();
    }

    public boolean busy() {
        return batching || flushing || notifying || stateIo;
    }

    public void attach() {
        requireSealed();
        if (phase != Phase.DETACHED || busy()) return;
        Level level = owner.getLevel();
        if (!accessible(level) || !present(level)) return;

        attached = level;
        phase = Phase.ACTIVE;
        try {
            notifyPorts();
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

    public void detach(DetachReason reason) {
        requireSealed();
        requireAttachedThread();
        Objects.requireNonNull(reason, "reason");
        if (phase == Phase.REMOVED) return;
        // Native invalidation can synchronously query, unload or permanently remove this host.
        var previous = attached;
        phase = reason == DetachReason.REMOVE ? Phase.REMOVED : Phase.DETACHED;
        attached = null;
        pending.clear();
        if (previous == null) return;
        try {
            if (previous instanceof ServerLevel server) effects.detached(server);
        } finally {
            notifyPorts();
        }
    }

    @Nullable
    public <A> A port(@Nullable SidedPort<A> route, @Nullable Direction face) {
        if (route == null || !live()) return null;
        A view = route.view(face);
        // A provider may call out to the world and lose its host.
        return view != null && live() ? view : null;
    }

    /** A retained reference (including world-end work) must still name this exact block entity. */
    public void serverTick(ServerLevel level, ServerStep step) {
        if (busy()) throw new IllegalStateException(host() + " reentrant server tick");
        if (attached == level && revalidate()) runBatch(level, step);
    }

    /** The native chunk ticker already dispatches the live instance. Do not look it up again. */
    public void nativeTick(ServerLevel level, ServerStep step) {
        if (busy()) throw new IllegalStateException(host() + " reentrant server tick");
        if (attached == level && live()) runBatch(level, step);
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
                // A batch can span foreign calls. Never publish a deferred change for a replacement.
                if (!pending.isEmpty() && revalidate()) flush();
            } catch (RuntimeException | Error notification) {
                if (failure == null) throw notification;
                if (failure != notification) failure.addSuppressed(notification);
            }
        }
    }

    private void notifyPorts() {
        // Native listeners may query the new routes, change them again or unload the host.
        boolean outer = notifying;
        notifying = true;
        try {
            effects.invalidatePorts();
            if (phase == Phase.ACTIVE) revalidate();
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
                if (!revalidate()) break;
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
        public boolean revalidate() {
            return DefaultMachineRuntime.this.revalidate();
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
            if (!batching && !flushing) flush();
        }

        @Override
        public void invalidatePorts() {
            if (canMutate()) notifyPorts();
        }
    }

    /** Do not expose a partially restored machine to cached handlers or reentrant callbacks. */
    public void loadFlat(Runnable read) {
        requireSealed();
        requireAttachedThread();
        if (owner.isRemoved() || busy() || (phase != Phase.DETACHED && !revalidate()))
            throw new IllegalStateException(host() + " cannot load during " + phase);
        stateIo = true;
        try {
            read.run();
        } finally {
            stateIo = false;
        }
        // The new routes are already visible to listeners. Withdraw access if publication fails.
        try {
            if (context.canMutate()) notifyPorts();
        } catch (RuntimeException | Error failure) {
            withdrawAfterFailure(failure);
            throw failure;
        }
    }

    public boolean removed() {
        return phase == Phase.REMOVED;
    }

    public boolean inStateIo() {
        return stateIo;
    }
}

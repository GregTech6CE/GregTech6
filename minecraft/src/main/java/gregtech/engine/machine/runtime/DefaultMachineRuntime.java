package gregtech.engine.machine.runtime;

import java.util.Objects;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Per-entity runtime. Only the host chooses which parts run, and in what order. */
public abstract class DefaultMachineRuntime {
    private enum Phase {
        ASSEMBLY,
        DETACHED,
        ACTIVE,
        INCOMPLETE,
        REMOVED
    }

    private final BlockEntity owner;
    private final Context context = new Context();
    private int pending;
    private Phase phase = Phase.ASSEMBLY;

    @Nullable
    private Level attached;

    private boolean batching, flushing, notifying, stateIo;

    protected DefaultMachineRuntime(BlockEntity owner) {
        this.owner = Objects.requireNonNull(owner, "owner");
    }

    /** SAVE alone must only mark dirty locally. Inventory and tracking callbacks may re-enter the entity. */
    protected abstract void flushChanges(Set<Change> changes);

    protected abstract void invalidatePorts();

    protected void detached(ServerLevel level) {}

    public final PartContext context() {
        return context;
    }

    public final void seal() {
        if (phase == Phase.ASSEMBLY) phase = Phase.DETACHED;
    }

    public final <A> SidedPort<A> bindPort(@Nullable SidedPort<A> previous, SidedPort<A> route) {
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
        return phase == Phase.ACTIVE && !stateIo && currentAttachment();
    }

    private boolean currentAttachment() {
        var level = attached;
        if (!accessible(level)) return false;
        var pos = owner.getBlockPos();
        if (!level.hasChunkAt(pos)) suspend();
        else if (level.getBlockEntity(pos) != owner) retire();
        return attached == level && accessible(level);
    }

    public final boolean busy() {
        return batching || flushing || notifying || stateIo;
    }

    public final void attach() {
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
            // Keep a failed read bound to its owner so a complete retry can verify and restore it.
            if (phase == Phase.INCOMPLETE) notifyPorts();
            else suspend();
        } catch (RuntimeException | Error cleanup) {
            if (failure != cleanup) failure.addSuppressed(cleanup);
        }
    }

    /** A generic loader removal is reversible and never implies a contents drop. */
    public final void suspend() {
        detach(phase == Phase.INCOMPLETE ? Phase.INCOMPLETE : Phase.DETACHED);
    }

    /** Only block replacement or a failed identity check can permanently retire a host. */
    public final void retire() {
        detach(Phase.REMOVED);
    }

    private void detach(Phase next) {
        requireSealed();
        requireAttachedThread();
        if (phase == Phase.REMOVED) return;
        // Native invalidation can synchronously query, unload or permanently remove this host.
        var previous = attached;
        phase = next;
        attached = null;
        pending = 0;
        if (previous == null) return;
        try {
            if (previous instanceof ServerLevel server) detached(server);
        } finally {
            notifyPorts();
        }
    }

    @Nullable
    public final <A> A port(@Nullable SidedPort<A> route, @Nullable Direction face) {
        if (route == null || !live()) return null;
        A view = route.view(face);
        // A provider may call out to the world and lose its host.
        return view != null && live() ? view : null;
    }

    /** A retained reference (including world-end work) must still name this exact block entity. */
    public final void serverTick(ServerLevel level, ServerStep step) {
        if (busy()) throw new IllegalStateException(host() + " reentrant server tick");
        if (attached == level && revalidate()) runBatch(level, step);
    }

    /** The native chunk ticker already dispatches the live instance. Do not look it up again. */
    public final void nativeTick(ServerLevel level, ServerStep step) {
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
                flush();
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
            invalidatePorts();
            if (phase == Phase.ACTIVE) revalidate();
        } finally {
            notifying = outer;
        }
    }

    private void flush() {
        if (pending == 0) return;
        flushing = true;
        try {
            // A retained handle can outlive its owner even outside a batch. Each preflight
            // also checks the preceding callback when that callback queued more changes.
            while (pending != 0 && revalidate()) {
                boolean publishes = pending != Change.SAVE.bit;
                Set<Change> batch = Change.batch(pending);
                pending = 0;
                flushChanges(batch);
                if (publishes && pending == 0) revalidate();
            }
        } finally {
            pending = 0;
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
        public boolean removed() {
            return DefaultMachineRuntime.this.removed();
        }

        @Override
        public void batch(Runnable action) {
            if (!(attached instanceof ServerLevel level) || !live()) return;
            if (batching || flushing) action.run();
            else runBatch(level, ignored -> action.run());
        }

        @Override
        public void changed(Change change) {
            if ((pending & change.bit) != 0 || !canMutate()) return;
            pending |= change.bit;
            if (change == Change.INVENTORY) pending |= Change.SAVE.bit;
            if (!batching && !flushing) flush();
        }

        @Override
        public void invalidatePorts() {
            if (canMutate()) notifyPorts();
        }
    }

    /** Do not expose a partially restored machine to cached handlers or reentrant callbacks. */
    public final void loadFlat(Runnable read) {
        requireSealed();
        requireAttachedThread();
        if (owner.isRemoved() || busy() || phase == Phase.REMOVED || (attached != null && !currentAttachment()))
            throw new IllegalStateException(host() + " cannot load during " + phase);
        stateIo = true;
        try {
            read.run();
            if (phase == Phase.INCOMPLETE) phase = attached == null ? Phase.DETACHED : Phase.ACTIVE;
        } catch (RuntimeException | Error failure) {
            if (phase != Phase.REMOVED) {
                phase = Phase.INCOMPLETE;
                if (attached != null) withdrawAfterFailure(failure);
            }
            throw failure;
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

    public final boolean removed() {
        return phase == Phase.REMOVED;
    }

    public final boolean inStateIo() {
        // Worldless previews bypass attachment checks but must not see a partially decoded entity.
        return stateIo || phase == Phase.INCOMPLETE;
    }
}

package gregtech.api.platform.machine;

import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import org.jspecify.annotations.Nullable;

/**
 * Embedded runtime for one block entity. Drive it from the host's native callbacks on the owning
 * thread. The runtime is not a ticker, a block entity factory or a network transport.
 */
public interface MachineRuntime {
    /** Private declarations for optional state sections and exposed ports. */
    MachineParts parts();

    /** Host access to the same mutation checks and notifications used by parts. */
    PartContext context();

    /**
     * Freeze topology and storage versions after construction, before state I/O or world attachment.
     * Uses root version 1. Discard the instance if validation fails. Repeated calls after success are harmless.
     */
    void seal();

    /**
     * Seals with the complete root migration history in ascending order starting at version 1.
     * Each step advances the root version by one; an empty list is equivalent to {@link #seal()}.
     * A stored ID must resolve to exactly one installed {@link StoredPart}. Old and new names
     * cannot coexist in one snapshot. Missing sections still use their load defaults.
     * The first successful seal fixes the history; later calls do not replace it.
     *
     * @throws IllegalStateException if the history has gaps, conflicts or unresolved destinations
     * @throws UnsupportedOperationException if the runtime does not support root migrations
     */
    default void seal(List<MachineMigration> migrations) {
        if (!migrations.isEmpty()) throw new UnsupportedOperationException("Root migrations are not supported");
        seal();
    }

    /**
     * Attach once the host is the current loaded entity, after the initial load if one exists.
     * Attaching a new host accepts its defaults. Repeated or inapplicable notifications are
     * ignored. The host owns any world subscriptions and their cleanup.
     */
    void attach();

    /** Close access before invalidating ports. Repeated notifications are harmless; removal is permanent. */
    void detach(DetachReason reason);

    /**
     * Runs the host's step once if live on this server thread and level. Re-entry throws
     * {@link IllegalStateException}. Pending notifications are finalized even on exceptional exit.
     */
    void serverTick(ServerLevel level, ServerStep step);

    /**
     * Returns null for a missing, denied or inactive port. Conflicting types throw
     * {@link IllegalStateException}. A null face is an explicit unsided request.
     */
    <A> @Nullable A port(PortKey<A> key, @Nullable Direction face);

    /**
     * Writes only {@code gt.machine}, even when unloaded. An owner implementing {@link StoredPart}
     * receives a separate body section, after all installed parts.
     */
    void save(StateWriter out);

    /** Outcome of reading a complete local snapshot, independent of whether the host is attached. */
    enum LoadResult {
        /** The requested state was committed, including defaults for omitted sections. */
        APPLIED,
        /** Invalid input was rejected and the previous valid state was retained or restored. */
        REJECTED,
        /** No usable state could be restored. See {@link MachineRuntime#isQuarantined()}. */
        QUARANTINED
    }

    /**
     * The new snapshot was committed, but publishing it failed. Access is closed, not rolled back:
     * listeners may already have observed the new state. Repair the listener, reattach a still-current
     * host and refresh derived observers. Neither the load nor the callback is retried automatically.
     */
    final class ReloadNotificationException extends IllegalStateException {
        /** Wraps the failed notification, retaining any suppressed cleanup failures on its cause. */
        public ReloadNotificationException(RuntimeException cause) {
            super("Machine state was applied but reload notification failed", cause);
        }
    }

    /**
     * Restores a full local snapshot, never a tracking update. Resolves the root version and part IDs
     * before migrating individual sections. Migrates all sections before applying any;
     * missing sections receive defaults. Successful live server reloads call {@link MachineEffects#afterReload()}.
     * Invalid input is logged; an existing valid snapshot is restored when possible, otherwise the
     * original data is preserved in quarantine. Reattach after correcting a quarantined load.
     * State I/O must not be re-entered. Never load in a server step, batch or notification callback.
     * Use {@link #loadWithResult} to distinguish successful application from a recovered rejection.
     * @throws IllegalArgumentException for a tracking-only update passed to this entry point
     * @throws ReloadNotificationException if a runtime exception interrupts publication after commit
     */
    void load(StateReader in);

    /**
     * Reads a snapshot with the same requirements and exceptions as {@link #load}, reporting its outcome.
     * @return the result of this load, not a cached result of any previous load
     * @throws UnsupportedOperationException if the implementation cannot distinguish rejection from success;
     *         in that case the snapshot is not read
     */
    default LoadResult loadWithResult(StateReader in) {
        throw new UnsupportedOperationException("Machine load results are not supported");
    }

    /** True when state could not be restored. Do not run, drop or export contents in this state. */
    boolean isQuarantined();

    /** Writes {@code gt.tracking} even when empty. Only explicitly tracked part views are included. */
    void writeTracking(StateWriter out);

    /** Applies present tracking sections on the receiving side only; omitted parts stay untouched. */
    void readTracking(StateReader in);
}
